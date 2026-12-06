package aquaticexpansion.entity.fish;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShortfinMakoSharkGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK)
    public static void makoUsesThreeDeepOceansAndSevenPrey(GameTestHelper test) {
        var type = ModEntityTypes.SHORTFIN_MAKO_SHARK.get();
        var shark = type.create(test.getLevel());
        test.assertTrue(type.getCategory() == MobCategory.WATER_CREATURE && shark.getMaxHealth() == 30
                && shark.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.8
                && !Bucketable.class.isInstance(shark), "Incorrect category, attributes or bucket support");
        var level = test.getLevel();
        var expected = Set.of(Biomes.DEEP_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN, Biomes.DEEP_COLD_OCEAN);
        for (var biome : level.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
            var entries = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            if (expected.contains(biome.key()) || biome.is(PelagicBiomes.PELAGIC_OCEAN)) {

                test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == 1
                        && entries.get(0).minCount == 1 && entries.get(0).maxCount == 1,
                        "Wrong mako spawn entry in " + biome.key().location());
            } else {
                test.assertTrue(entries.isEmpty(), "Unexpected mako spawn in " + biome.key().location());
            }
        }
        var preyTag = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, ShortfinMakoShark.ID + "_prey"));
        var prey = BuiltInRegistries.ENTITY_TYPE.getTag(preyTag).orElseThrow().stream()
                .map(Holder::value).collect(Collectors.toSet());
        test.assertTrue(prey.equals(Set.of(EntityType.COD, EntityType.SALMON, ModEntityTypes.MACKEREL.get(),
                ModEntityTypes.SKIPJACK_TUNA.get(), ModEntityTypes.BARRACUDA.get(), ModEntityTypes.CUTTLEFISH.get(),
                ModEntityTypes.SAILFISH.get())), "Incorrect mako prey");

        var previous = level.getDifficulty();
        try {
            int damage = 5;
            for (var difficulty : List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD)) {
                level.getServer().setDifficulty(difficulty, true);
                var victim = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                test.assertTrue(shark.doHurtTarget(victim) && victim.getHealth() == 20 - damage,
                        "Incorrect mako bite on " + difficulty);
                damage += 2;
            }
        } finally {
            level.getServer().setDifficulty(previous, true);
        }
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 270)
    public static void makoHuntsFishButRetaliatesOnlyAfterInjury(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(24, 7, 7))) {
            test.setBlock(pos, Blocks.WATER);
        }
        var level = test.getLevel();
        var shark = test.spawn(ModEntityTypes.SHORTFIN_MAKO_SHARK.get(), 4.5F, 4, 4.5F);
        shark.setNoAi(true);
        shark.setNoGravity(true);
        var cod = test.spawnWithNoFreeWill(EntityType.COD, 9.5F, 4, 4.5F);
        cod.setPersistenceRequired();
        cod.setNoGravity(true);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Goal retaliation = goal(shark, 0);
        Goal hunt = goal(shark, 2);
        test.runAtTickTime(2, () -> {
            test.assertTrue(!retaliation.canUse() && !hunt.canUse(), "Unprovoked mako should not start attacking");
        });
        test.runAtTickTime(242, () -> {
            var previous = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                cod.setPos(shark.position().add(5, 0, 0));
                player.setPos(shark.position().add(-1.4, 0, 0));
                player.baseTick();
                shark.getRandom().setSeed(4096);
                test.assertTrue(hunt.canUse() && !retaliation.canUse(), "A nearby player should not enter the hunt");
                hunt.start();
                test.assertTrue(shark.getTarget() == cod && !shark.getNavigation().isDone(),
                        "Mako should navigate toward its eligible prey");
                test.assertTrue(shark.hurt(level.damageSources().playerAttack(player), 1) && retaliation.canUse(),
                        "An underwater player who attacked should qualify for retaliation");
                hunt.stop();
                retaliation.start();
                retaliation.tick();
                test.assertTrue(shark.getTarget() == player && player.getHealth() == 13,
                        "Retaliation should share the normal bite");
                player.setPos(shark.position().add(-33, 0, 0));
                test.assertTrue(!retaliation.canContinueToUse(), "Mako must abandon a distant attacker");
                retaliation.stop();
                test.assertTrue(shark.getTarget() == null && shark.motion() == ShortfinMakoShark.Motion.SWIM,
                        "Mako should return to cruising once retaliation stops");
            } finally {
                level.getServer().setDifficulty(previous, true);
                player.discard();
                shark.discard();
                cod.discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = TANK)
    public static void makoBreachesOnlyWithClearWaterAndReturns(GameTestHelper test) {
        var level = test.getLevel();
        // The dedicated GameTest world can have terrain or an ocean above the template.
        int sea = level.getMaxBuildHeight() - 16;
        var min = test.absolutePos(new BlockPos(1, 0, 1)).atY(sea - 9);
        var max = test.absolutePos(new BlockPos(22, 0, 7)).atY(sea - 1);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        var shark = ModEntityTypes.SHORTFIN_MAKO_SHARK.get().create(level);
        Vec3 start = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(4, 0, 4)).atY(sea - 2)).add(0, 0.5, 0);
        shark.moveTo(start.x, start.y, start.z, -90, 0);
        shark.baseTick();
        test.assertTrue(shark.isInWater(), "Launch fixture must be submerged at " + start);
        test.assertTrue(shark.findBreachSurface() != null, "An open, deep launch and landing corridor should be valid");
        BlockPos obstacle = BlockPos.containing(start.add(3, 2.5, 0));
        level.setBlock(obstacle, Blocks.STONE.defaultBlockState(), 2);
        test.assertTrue(shark.findBreachSurface() == null, "An overhead obstacle should block the leap");
        level.setBlock(obstacle, Blocks.AIR.defaultBlockState(), 2);
        BlockPos shallow = BlockPos.containing(start.add(2, -5, 0));
        level.setBlock(shallow, Blocks.STONE.defaultBlockState(), 2);
        test.assertTrue(shark.findBreachSurface() == null, "A shallow water column should block the leap");
        level.setBlock(shallow, Blocks.WATER.defaultBlockState(), 2);

        Goal breach = goal(shark, 1);
        shark.getRandom().setSeed(4096);
        test.assertTrue(breach.canUse(), "Mako should start a valid leap on a successful random roll");
        breach.start();
        test.assertTrue(shark.motion() == ShortfinMakoShark.Motion.BREACH, "Breach should set the synchronized motion");
        double highest = start.y;
        for (int tick = 0; tick < ShortfinMakoShark.BREACH_TICKS; tick++) {
            shark.travel(Vec3.ZERO);
            shark.baseTick();
            highest = Math.max(highest, shark.getY());
        }
        test.assertTrue(highest > sea + 1 && shark.isInWater() && shark.getX() > start.x + 6,
                "Mako should clear the surface, move forward and return to water");
        breach.stop();
        test.assertTrue(shark.motion() == ShortfinMakoShark.Motion.SWIM && !breach.canUse(),
                "Landing should restore swimming and enforce a cooldown");
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void makoUsesExistingSharkDropsAndLooting(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.SHORTFIN_MAKO_SHARK.get();
        var shark = type.create(level);
        var killer = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var loot = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable());
        for (int looting : new int[] {0, 3}) {
            var sword = Items.IRON_SWORD.getDefaultInstance();
            if (looting > 0) {
                sword.enchant(TestSupport.enchantment(level, Enchantments.LOOTING), looting);
            }
            killer.setItemSlot(EquipmentSlot.MAINHAND, sword);
            var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, shark)
                    .withParameter(LootContextParams.ORIGIN, shark.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(killer))
                    .withParameter(LootContextParams.ATTACKING_ENTITY, killer)
                    .create(LootContextParamSets.ENTITY);
            int mostSteak = 0;
            int mostTeeth = 0;
            for (long seed = 1; seed <= 128; seed++) {
                int steak = 0;
                int teeth = 0;
                for (var stack : loot.getRandomItems(params, seed)) {
                    if (stack.isEmpty()) {
                        continue;
                    }
                    if (stack.is(ModItems.RAW_SHARK_STEAK.get())) {
                        steak += stack.getCount();
                    } else {
                        test.assertTrue(stack.is(ModItems.SHARK_TOOTH.get()), "Unexpected mako drop " + stack);
                        teeth += stack.getCount();
                    }
                }
                test.assertTrue(steak <= 2 + looting && teeth <= 2 + looting, "Mako drops exceeded their ranges");
                mostSteak = Math.max(mostSteak, steak);
                mostTeeth = Math.max(mostTeeth, teeth);
            }
            test.assertTrue(mostSteak == 2 + looting && mostTeeth == 2 + looting,
                    "Both existing shark items should reach their configured maximum");
        }
        test.succeed();
    }

    private static Goal goal(ShortfinMakoShark shark, int priority) {
        return shark.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == priority)
                .findFirst().orElseThrow().getGoal();
    }
}
