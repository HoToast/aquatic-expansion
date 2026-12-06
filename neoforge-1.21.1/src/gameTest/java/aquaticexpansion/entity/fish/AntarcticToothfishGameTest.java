package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;

import aquaticexpansion.gametest.TestSupport;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AntarcticToothfishGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK)
    public static void toothfishRegistersWithDeepWaterPlacementAndOnlyItsFourPrey(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.ANTARCTIC_TOOTHFISH.get();
        var fish = type.create(level);
        var egg = ModItems.ANTARCTIC_TOOTHFISH_SPAWN_EGG.get();
        test.assertTrue(type.getCategory() == MobCategory.WATER_AMBIENT && fish.getMaxHealth() == 20
                        && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.40
                        && !Bucketable.class.isInstance(fish), "Incorrect toothfish category, attributes or bucket support");
        test.assertTrue(egg.getType(egg.getDefaultInstance()) == type && egg.getColor(0) == 0x414644 && egg.getColor(1) == 0xB7B2A4,
                "Incorrect spawn egg species or colors");
        var floor = test.absolutePos(new BlockPos(8, 3, 4));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stack = egg.getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false);
        test.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                        && stack.isEmpty(), "The spawn egg should spawn and consume one item");
        var spawned = level.getEntitiesOfClass(AntarcticToothfish.class, new AABB(floor.above()));
        test.assertTrue(spawned.size() == 1, "The spawn egg should produce exactly one toothfish");
        spawned.forEach(AntarcticToothfish::discard);
        var preyTag = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, "antarctic_toothfish_prey"));
        var prey = BuiltInRegistries.ENTITY_TYPE.getTag(preyTag).orElseThrow().stream()
                .map(Holder::value).collect(Collectors.toSet());
        test.assertTrue(prey.equals(Set.of(EntityType.COD, EntityType.SALMON,
                ModEntityTypes.MACKEREL.get(), ModEntityTypes.HAIRTAIL.get())), "Unexpected toothfish prey");

        var pos = test.absolutePos(new BlockPos(5, 3, 4)).atY(level.getSeaLevel() - 10);
        for (int dy = -4; dy <= 7; dy++) {
            level.setBlockAndUpdate(pos.above(dy), Blocks.WATER.defaultBlockState());
        }
        test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                "A midwater position in a deep column should be valid without a seabed");
        test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos.above(5), level.random),
                "The sea-level-minus-five boundary should accept a deep connected column");
        test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL,
                pos.above(6), level.random), "Water above the depth cutoff should not pass the spawn rule");
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                "A blocked overhead cell should fail the water rule");
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void toothfishRetaliatesOnlyAfterAnAttackAndEnforcesBiteCooldown(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(12, 7, 7))) {
            test.setBlock(pos, Blocks.WATER);
        }
        var level = test.getLevel();
        var fish = test.spawn(ModEntityTypes.ANTARCTIC_TOOTHFISH.get(), 4.5F, 4, 4.5F);
        fish.setNoAi(true);
        fish.setNoGravity(true);
        var attacker = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        attacker.setPos(fish.getX() + 1.4, fish.getY(), fish.getZ());
        attacker.baseTick();
        Goal retaliation = fish.goalSelector.getAvailableGoals().stream()
                .filter(goal -> goal.getPriority() == 0).findFirst().orElseThrow().getGoal();
        test.runAtTickTime(5, () -> {
            test.assertTrue(fish.isInWater() && attacker.isInWater() && !retaliation.canUse(),
                    "An unprovoked toothfish must leave the player alone");
            var previous = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                test.assertTrue(fish.hurt(level.damageSources().playerAttack(attacker), 1)
                        && retaliation.canUse(), "Toothfish did not select its underwater attacker");
                retaliation.start();
                test.assertTrue(fish.getTarget() == attacker && fish.motion() == AntarcticToothfish.Motion.PREDATE,
                        "Retaliation should set the chase target and animation state");
                retaliation.tick();
                test.assertTrue(attacker.getHealth() == 16, "Normal bite must deal four damage");
            } finally {
                level.getServer().setDifficulty(previous, true);
            }
        });
        test.runAtTickTime(34, () ->
                test.assertTrue(!fish.tryBite(attacker), "A bite was allowed before 30 ticks elapsed"));
        test.runAtTickTime(35, () -> {
            attacker.invulnerableTime = 0;
            test.assertTrue(fish.tryBite(attacker), "A bite should be allowed at 30 ticks");
            attacker.setPos(fish.getX() + 25, fish.getY(), fish.getZ());
            test.assertTrue(!retaliation.canContinueToUse(), "An attacker beyond 24 blocks must be released");
            retaliation.stop();
            test.assertTrue(fish.getTarget() == null && fish.motion() == AntarcticToothfish.Motion.SWIM,
                    "Toothfish should resume swimming after retaliation");
            fish.discard();
            attacker.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 1750)
    public static void toothfishWaitsSixtySecondsAfterKillingPreyButStillRetaliates(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(12, 7, 7))) {
            test.setBlock(pos, Blocks.WATER);
        }
        var level = test.getLevel();
        var fish = test.spawn(ModEntityTypes.ANTARCTIC_TOOTHFISH.get(), 4.5F, 4, 4.5F);
        fish.setNoAi(true);
        fish.setNoGravity(true);
        var escaped = test.spawn(EntityType.COD, 6, 4, 4.5F);
        escaped.setNoAi(true);
        escaped.setNoGravity(true);
        var prey = test.spawn(EntityType.COD, 4.5F, 4, 6);
        prey.setNoAi(true);
        prey.setNoGravity(true);
        var nextPrey = EntityType.COD.create(level);
        nextPrey.setNoAi(true);
        nextPrey.setNoGravity(true);
        nextPrey.setPersistenceRequired();
        Goal hunt = fish.goalSelector.getAvailableGoals().stream()
                .filter(goal -> goal.getPriority() == 1).findFirst().orElseThrow().getGoal();
        Goal retaliation = fish.goalSelector.getAvailableGoals().stream()
                .filter(goal -> goal.getPriority() == 0).findFirst().orElseThrow().getGoal();

        test.runAtTickTime(2, () ->
                test.assertTrue(!hunt.canUse(), "The first search should use the existing randomized delay"));
        test.runAtTickTime(32, () -> {
            test.assertTrue(hunt.canUse(), "Toothfish should find nearby prey");
            hunt.start();
            fish.getTarget().discard();
            test.assertTrue(!hunt.canContinueToUse(), "Toothfish should stop pursuing lost prey");
            hunt.stop();
            test.assertTrue(!hunt.canUse(), "Toothfish should not immediately search again after losing prey");
        });
        test.runAtTickTime(532, () -> {
            test.assertTrue(hunt.canUse(), "A lost target should use the existing retry delay");
            hunt.start();
            var selectedPrey = fish.getTarget();
            hunt.tick();
            test.assertTrue(selectedPrey.isDeadOrDying() && !hunt.canContinueToUse(),
                    "A successful killing bite should end the hunt");
        });
        test.runAtTickTime(533, () -> {
            hunt.stop();
            test.assertTrue(fish.getTarget() == null && fish.motion() == AntarcticToothfish.Motion.SWIM,
                    "After a kill, the toothfish should release its target and resume swimming");
            nextPrey.moveTo(fish.getX(), fish.getY(), fish.getZ() - 1.5);
            level.addFreshEntity(nextPrey);
        });
        test.runAtTickTime(580, () -> {
            var attacker = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            attacker.setPos(fish.getX() - 1.4, fish.getY(), fish.getZ());
            attacker.baseTick();
            var previous = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                test.assertTrue(!hunt.canUse() && fish.hurt(level.damageSources().playerAttack(attacker), 1)
                        && retaliation.canUse(), "The hunt cooldown must not block retaliation");
                retaliation.start();
                retaliation.tick();
                test.assertTrue(attacker.getHealth() == 16, "Retaliation should still deal its normal damage");
                retaliation.stop();
            } finally {
                level.getServer().setDifficulty(previous, true);
                attacker.discard();
            }
        });
        test.runAtTickTime(1731, () ->
                test.assertTrue(!hunt.canUse(), "The hunt must remain blocked through the 1199th tick after a kill"));
        test.runAtTickTime(1732, () -> {
            test.assertTrue(hunt.canUse(), "The hunt should be available exactly 1200 ticks after the kill");
            hunt.start();
            test.assertTrue(fish.getTarget() == nextPrey, "Toothfish should be able to acquire a new target");
            hunt.stop();
            fish.discard();
            escaped.discard();
            prey.discard();
            nextPrey.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK)
    public static void toothfishDifficultyCookingAndLoot(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.ANTARCTIC_TOOTHFISH.get();
        var raw = ModItems.TOOTHFISH_FILLET.get();
        var cooked = ModItems.COOKED_TOOTHFISH_FILLET.get();
        checkFood(test, raw, 3, 0.1F);
        checkFood(test, cooked, 8, 0.8F);
        for (String method : List.of("smelting", "smoking", "campfire")) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                    "cooked_toothfish_fillet_from_" + method);
            var recipe = level.getRecipeManager().byKey(id).orElse(null);
            test.assertTrue(recipe.value() instanceof AbstractCookingRecipe cooking
                    && cooking.getIngredients().get(0).test(new ItemStack(raw))
                    && cooking.getResultItem(level.registryAccess()).is(cooked), "Invalid cooking recipe: " + id);
        }
        var previous = level.getDifficulty();
        try {
            var fish = type.create(level);
            int damage = 3;
            for (Difficulty difficulty : List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD)) {
                level.getServer().setDifficulty(difficulty, true);
                var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                test.assertTrue(fish.doHurtTarget(player) && player.getHealth() == 20 - damage,
                        "Incorrect bite damage at " + difficulty);
                damage++;
            }
        } finally {
            level.getServer().setDifficulty(previous, true);
        }

        var pos = test.absolutePos(new BlockPos(4, 4, 4));
        var killer = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        killer.setPos(pos.getX(), pos.getY(), pos.getZ());
        for (int looting = 0; looting <= 3; looting++) {
            var sword = new ItemStack(Items.IRON_SWORD);
            if (looting > 0) {
                sword.enchant(TestSupport.enchantment(level, Enchantments.LOOTING), looting);
            }
            killer.setItemInHand(InteractionHand.MAIN_HAND, sword);
            var fish = type.create(level);
            fish.moveTo(Vec3.atBottomCenterOf(pos));
            fish.igniteForSeconds(5);
            level.addFreshEntity(fish);
            try {
                test.assertTrue(fish.hurt(level.damageSources().playerAttack(killer), 40), "Lethal hit failed");
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.0));
                try {
                    int count = drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum();
                    test.assertTrue(drops.stream().allMatch(drop -> drop.getItem().is(raw))
                                    && count >= 2 && count <= 3 + looting,
                            "Unexpected drop from burning toothfish at Looting " + looting);
                } finally {
                    drops.forEach(ItemEntity::discard);
                }
            } finally {
                fish.discard();
            }
        }
        test.succeed();
    }

    private static void checkFood(GameTestHelper test, Item item, int nutrition, float saturation) {
        var properties = new ItemStack(item).get(DataComponents.FOOD);
        test.assertTrue(properties != null && properties.nutrition() == nutrition
                && properties.saturation() == 2 * nutrition * saturation, "Incorrect food values: " + item);
    }
}
