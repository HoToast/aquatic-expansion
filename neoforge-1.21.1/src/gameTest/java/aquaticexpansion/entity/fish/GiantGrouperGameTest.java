package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;

import aquaticexpansion.gametest.TestSupport;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.ItemStack;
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
public final class GiantGrouperGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK, batch = "giant_grouper_data")
    public static void profileSpawnTableAndExplicitDiet(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.GIANT_GROUPER.get();
        var fish = type.create(level);
        test.assertTrue(fish.getMaxHealth() == 30 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.30
                        && !Bucketable.class.isInstance(fish) && type.getCategory() == MobCategory.WATER_AMBIENT,
                "Incorrect giant grouper profile");
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : biomes.holders().toList()) {
            var spawns = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            int weight = biome.is(PelagicBiomes.MIDNIGHT_ZONE) ? 3
                    : biome.is(Biomes.DEEP_LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_OCEAN) ? 1 : 0;
            test.assertTrue(weight == 0 ? spawns.isEmpty() : spawns.size() == 1
                            && spawns.get(0).getWeight().asInt() == weight
                            && spawns.get(0).minCount == 1 && spawns.get(0).maxCount == 1,
                    "Incorrect spawn entry in " + biome.key().location());
        }
        var diet = TagKey.create(Registries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "giant_grouper_prey"));
        var actual = level.registryAccess().registryOrThrow(Registries.ENTITY_TYPE).getTag(diet).orElseThrow().stream()
                .map(holder -> holder.value()).collect(Collectors.toSet());
        test.assertTrue(actual.equals(Set.of(EntityType.COD, EntityType.SALMON, EntityType.TROPICAL_FISH,
                        ModEntityTypes.MACKEREL.get(), ModEntityTypes.FLASHLIGHT_FISH.get(), ModEntityTypes.CUTTLEFISH.get(),
                        ModEntityTypes.MARINE_ANGELFISH.get(), ModEntityTypes.GROUPER.get(),
                        ModEntityTypes.SKIPJACK_TUNA.get(), ModEntityTypes.ANGLERFISH.get(),
                        ModEntityTypes.SEA_BREAM.get(),
                        ModEntityTypes.SWIMMING_CRAB.get(), ModEntityTypes.BROWN_CRAB.get(), ModEntityTypes.PARROTFISH.get())),
                "Wrong prey list: " + actual);
        var egg = ModItems.GIANT_GROUPER_SPAWN_EGG.get();
        test.assertTrue(egg.getType(egg.getDefaultInstance()) == type && egg.getColor(0) == 0x514C43 && egg.getColor(1) == 0x9BA48B,
                "Incorrect giant grouper spawn egg");
        BlockPos pos = fill(test, -21);
        var chunk = level.getChunkAt(pos);
        var original = level.getBiome(pos);
        try {
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE),
                    level.getChunkSource().randomState().sampler());
            test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, RandomSource.create(4096)),
                    "Negative Y midnight placement failed");
            BlockPos maximum = fill(test, 52);
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> biomes.getHolderOrThrow(Biomes.DEEP_LUKEWARM_OCEAN),
                    level.getChunkSource().randomState().sampler());
            for (var reason : List.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION)) {
                test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, reason, maximum, RandomSource.create(0))
                                && !SpawnPlacements.checkSpawnRules(type, level, reason, maximum.above(), RandomSource.create(0)),
                        "Giant grouper must spawn at Y=52 but not at Y=53 for " + reason);
                test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, reason, maximum, RandomSource.create(4096)),
                        "Deep lukewarm ocean should also pass for the seed that failed the old roll");
            }
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> biomes.getHolderOrThrow(Biomes.DEEP_OCEAN),
                    level.getChunkSource().randomState().sampler());
            test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, maximum, RandomSource.create(4096))
                            && !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL,
                                    maximum.above(), RandomSource.create(4096)),
                    "Deep ocean should use the same Y=52 natural spawn ceiling");
            for (var reason : List.of(MobSpawnType.SPAWN_EGG, MobSpawnType.COMMAND)) {
                test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, reason, maximum.above(), RandomSource.create(4096)),
                        "Natural height limit leaked into " + reason);
            }
        } finally {
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> original,
                    level.getChunkSource().randomState().sampler());
        }
        test.succeed();
    }

    @GameTest(template = TANK, batch = "giant_grouper_suction", timeoutTicks = 65)
    public static void pullsTropicalFishBeforeAnIndependentBite(GameTestHelper test) {
        var start = Vec3.atBottomCenterOf(fill(test, 22));
        var prey = spawn(test, EntityType.TROPICAL_FISH, start.add(3.25, 0.25, 0));
        prey.goalSelector.removeAllGoals(goal -> true);
        prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
        prey.setHealth(20);
        var grouper = spawn(test, ModEntityTypes.GIANT_GROUPER.get(), start);
        var level = test.getLevel();
        var original = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(grouper.motion() == GiantGrouper.Motion.SUCTION,
                        "Never began suction: hunter=" + grouper.position() + " prey=" + prey.position()
                                + " wet=" + grouper.isInWater() + "/" + prey.isInWater() + " motion=" + grouper.motion()))
                .thenIdle(12)
                .thenExecute(() -> test.assertTrue(grouper.motion() == GiantGrouper.Motion.SUCTION
                                && prey.getX() < start.x + 2.95 && prey.getHealth() == 20,
                        "Open-mouth suction did not pull tropical fish without damage: offset="
                                + prey.position().subtract(start) + " velocity=" + prey.getDeltaMovement()
                                + " motion=" + grouper.motion() + " hp=" + prey.getHealth()))
                .thenIdle(16)
                .thenExecute(() -> {
                    try {
                        test.assertTrue(prey.getHealth() == 14, "Suction did not lead to one six-point bite: hp="
                                + prey.getHealth() + " prey=" + prey.position() + " hunter=" + grouper.position());
                    } finally {
                        grouper.discard();
                        prey.discard();
                        level.getServer().setDifficulty(original, true);
                    }
                }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "giant_grouper_anglerfish", timeoutTicks = 55)
    public static void huntsAnAnglerfishWithoutBeingProvoked(GameTestHelper test) {
        var start = Vec3.atBottomCenterOf(fill(test, -21));
        var level = test.getLevel();
        var original = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var prey = spawn(test, ModEntityTypes.ANGLERFISH.get(), start.add(1.55, 0, 0));
        prey.setNoAi(true);
        float health = prey.getHealth();
        var grouper = spawn(test, ModEntityTypes.GIANT_GROUPER.get(), start);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(grouper.getTarget() == prey
                                && grouper.motion() == GiantGrouper.Motion.BITE,
                        "The giant grouper did not acquire the anglerfish for an unprovoked bite"))
                .thenIdle(7)
                .thenExecute(() -> {
                    try {
                        test.assertTrue(prey.getHealth() == Math.max(0, health - 6),
                                "The anglerfish did not take the normal bite damage");
                    } finally {
                        prey.discard();
                        grouper.discard();
                        level.getServer().setDifficulty(original, true);
                    }
                }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "giant_grouper_retaliation", timeoutTicks = 105)
    public static void retaliatesWithOneBiteAtEachDifficulty(GameTestHelper test) {
        var start = Vec3.atBottomCenterOf(fill(test, 22));
        var original = test.getLevel().getDifficulty();
        var difficulties = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
        for (int index = 0; index < difficulties.size(); index++) {
            int stage = index;
            test.runAtTickTime(1 + stage * 29, () -> {
                test.getLevel().getServer().setDifficulty(difficulties.get(stage), true);
                var grouper = spawn(test, ModEntityTypes.GIANT_GROUPER.get(), start);
                grouper.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                var attacker = spawn(test, EntityType.DOLPHIN, start.add(1.55, 0, 0));
                attacker.setNoAi(true);
                test.runAfterDelay(7, () -> {
                    test.assertTrue(grouper.getTarget() == null, "The grouper hunted a non-prey dolphin");
                    test.assertTrue(grouper.hurt(test.getLevel().damageSources().mobAttack(attacker), 1),
                            "Retaliation fixture was invulnerable");
                });
                test.runAfterDelay(11, () -> test.assertTrue(grouper.motion() == GiantGrouper.Motion.BITE,
                        "Retaliation failed to start an independent bite"));
                test.runAfterDelay(20, () -> {
                    try {
                        test.assertTrue(attacker.getHealth() == 6 - stage * 2,
                                "Incorrect single bite damage at " + difficulties.get(stage) + ": " + attacker.getHealth());
                    } finally {
                        grouper.discard();
                        attacker.discard();
                        test.getLevel().getServer().setDifficulty(original, true);
                    }
                    if (stage == 2) {
                        test.succeed();
                    }
                });
            });
        }
    }

    @GameTest(template = TANK, batch = "giant_grouper_miss", timeoutTicks = 70)
    public static void escapedPreyTakesNoDamageAfterSuction(GameTestHelper test) {
        var start = Vec3.atBottomCenterOf(fill(test, 22));
        var original = test.getLevel().getDifficulty();
        test.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        var prey = spawn(test, EntityType.COD, start.add(3.4, 0.25, 0));
        prey.setNoAi(true);
        var grouper = spawn(test, ModEntityTypes.GIANT_GROUPER.get(), start);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(grouper.motion() == GiantGrouper.Motion.SUCTION,
                        "Expected suction before prey escaped"))
                .thenExecute(() -> move(prey, start.add(7, 0, 2)))
                .thenIdle(22)
                .thenExecute(() -> {
                    try {
                        test.assertTrue(prey.getHealth() == prey.getMaxHealth() && grouper.getTarget() == null
                                        && grouper.motion() != GiantGrouper.Motion.BITE
                                        && grouper.motion() != GiantGrouper.Motion.SUCTION,
                                "An escaped fish was damaged or the attack did not end");
                    } finally {
                        grouper.discard();
                        prey.discard();
                        test.getLevel().getServer().setDifficulty(original, true);
                    }
                }).thenSucceed();
    }

    @GameTest(template = "sea_platinum_test", batch = "giant_grouper_data")
    public static void strandsWithoutHoppingAndStillTakesAirDamage(GameTestHelper test) {
        var center = fill(test, 22).above(7);
        for (var block : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, -1, 2))) {
            test.getLevel().setBlock(block, Blocks.STONE.defaultBlockState(), 2);
        }
        for (var block : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 3, 2))) {
            test.getLevel().setBlock(block, Blocks.AIR.defaultBlockState(), 2);
        }
        var start = Vec3.atBottomCenterOf(center);
        var grouper = spawn(test, ModEntityTypes.GIANT_GROUPER.get(), start);
        grouper.setAirSupply(-18);
        for (int tick = 5; tick <= 25; tick++) {
            test.runAtTickTime(tick, () -> test.assertTrue(grouper.isStranded() && grouper.onGround()
                            && grouper.position().distanceToSqr(start) < 1.0E-6,
                    "Stranded grouper at " + grouper.position() + ", ground=" + grouper.onGround()
                            + ", stranded=" + grouper.isStranded() + ", wet=" + grouper.isInWaterOrBubble()));
        }
        test.runAtTickTime(26, () -> {
            test.assertTrue(grouper.getHealth() < grouper.getMaxHealth(), "The stranded grouper stopped taking air damage");
            grouper.discard();
            test.succeed();
        });
    }

    @GameTest(template = "sea_platinum_test", batch = "giant_grouper_data")
    public static void fishMawProbabilityAndQuantityAreIndependent(GameTestHelper test) {
        var level = test.getLevel();
        var fish = ModEntityTypes.GIANT_GROUPER.get().create(level);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var rawFillet = ModItems.RAW_GROUPER_FILLET.get();
        var fishMaw = ModItems.FISH_MAW.get();
        test.assertTrue(!fishMaw.getDefaultInstance().has(DataComponents.FOOD), "Fish maw became edible");
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player)
                .create(LootContextParamSets.ENTITY);
        var table = level.getServer().reloadableRegistries().getLootTable(fish.getType().getDefaultLootTable());
        for (int looting = 0; looting < 4; looting++) {
            var sword = new ItemStack(Items.IRON_SWORD);
            if (looting > 0) sword.enchant(TestSupport.enchantment(level, Enchantments.LOOTING), looting);
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            int maws = 0;
            int fewestFillets = Integer.MAX_VALUE;
            int mostFillets = 0;
            int samples = 2400;
            for (int i = 1; i <= samples; i++) {
                var items = table.getRandomItems(params, 7919L * i);
                int fillets = items.stream().filter(stack -> stack.is(rawFillet)).mapToInt(ItemStack::getCount).sum();
                int mawCount = items.stream().filter(stack -> stack.is(fishMaw)).mapToInt(ItemStack::getCount).sum();
                test.assertTrue(mawCount <= 1, "Too many fish maws in one drop");
                fewestFillets = Math.min(fewestFillets, fillets);
                mostFillets = Math.max(mostFillets, fillets);
                maws += mawCount;
            }
            test.assertTrue(fewestFillets == 4 && mostFillets == 7 + looting,
                    "Incorrect fillet range for Looting " + looting + ": " + fewestFillets + " to " + mostFillets);
            test.assertTrue(Math.abs((double) maws / samples - (0.5 + 0.1 * looting)) < 0.045,
                    "Fish maw probabilities did not follow Looting: level " + looting + ", drops " + maws);
        }
        test.succeed();
    }

    private static BlockPos fill(GameTestHelper test, int y) {
        var base = test.getLevel().getChunkAt(test.absolutePos(BlockPos.ZERO)).getPos().getMiddleBlockPosition(y);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-5, -2, -5), base.offset(8, 4, 5))) {
            test.getLevel().setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        return base;
    }

    private static <T extends LivingEntity> T spawn(GameTestHelper test, EntityType<T> type, Vec3 at) {
        T fish = type.create(test.getLevel());
        move(fish, at);
        if (fish instanceof net.minecraft.world.entity.Mob mob) {
            mob.setPersistenceRequired();
        }
        test.getLevel().addFreshEntity(fish);
        return fish;
    }

    private static void move(Entity entity, Vec3 at) {
        entity.setDeltaMovement(Vec3.ZERO);
        entity.moveTo(at.x, at.y, at.z, -90, 0);
    }
}
