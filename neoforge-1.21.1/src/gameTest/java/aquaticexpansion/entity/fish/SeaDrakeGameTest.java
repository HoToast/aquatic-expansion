package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaDrakeGameTest {
    private static final String WATERWAY = "predator_waterway";

    @GameTest(template = WATERWAY, batch = "sea_drake_spawn")
    public static void registersInFiveBiomesAndSpawnsAsASingleMonster(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.SEA_DRAKE.get();
        var drake = type.create(level);
        test.assertTrue(type.getCategory() == MobCategory.MONSTER && drake.getMaxHealth() == 50
                && drake.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.4
                && !Bucketable.class.isInstance(drake) && drake.getMaxSpawnClusterSize() == 1
                && SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER
                && ModItems.SEA_DRAKE_SPAWN_EGG.get().getType(ModItems.SEA_DRAKE_SPAWN_EGG.get().getDefaultInstance()) == type, "Incorrect Sea Drake registry profile");
        var deep = Set.of(Biomes.DEEP_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN, Biomes.DEEP_COLD_OCEAN, Biomes.DEEP_FROZEN_OCEAN);
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : biomes.holders().toList()) {
            for (var category : MobCategory.values()) {
                var entries = biome.value().getMobSettings().getMobs(category).unwrap().stream()
                        .filter(entry -> entry.type == type).toList();
                int weight = biome.is(PelagicBiomes.MIDNIGHT_ZONE) ? 3 : deep.contains(biome.key()) ? 1 : 0;
                if (category == MobCategory.MONSTER && weight > 0) {
                    test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == weight
                            && entries.get(0).minCount == 1 && entries.get(0).maxCount == 1,
                            "Wrong Sea Drake spawn settings in " + biome.key().location());
                } else {
                    test.assertTrue(entries.isEmpty(), "Sea Drake entry in unexpected category or biome");
                }
            }
        }

        var site = pool(test, -22, 6);
        var chunk = level.getChunkAt(site);
        var original = level.getBiome(site);
        var sampler = level.getChunkSource().randomState().sampler();
        var midnight = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        var difficulty = level.getDifficulty();
        var spawned = new ArrayList<SeaDrake>();
        var observer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "DrakeSpawnTest"));
        observer.moveTo(Vec3.atBottomCenterOf(site.east(36)));
        level.players().add(observer);
        try {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            chunk.fillBiomesFromNoise((x, y, z, noise) -> midnight, sampler);
            test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                    "A Sea Drake should fit in deep open water");
            level.setBlock(site.east(), Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                    "The Sea Drake accepted an obstructed flank");
            level.setBlock(site.east(), Blocks.WATER.defaultBlockState(), 2);
            level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                    "The Sea Drake accepted Peaceful difficulty");
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            for (int attempt = 0; attempt < 120 && spawned.isEmpty(); attempt++) {
                NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, chunk, site,
                        (candidate, pos, targetChunk) -> candidate == type && level.getBiome(pos).is(midnight.key()),
                        (mob, targetChunk) -> spawned.add((SeaDrake) mob));
            }
            test.assertTrue(spawned.size() == 1 && spawned.get(0).isAddedToLevel(),
                    "NaturalSpawner did not create a single Sea Drake at Y=-22");
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site.west(3), level.random),
                    "A second Sea Drake was allowed in the first one's spawn area");
        } finally {
            spawned.forEach(SeaDrake::discard);
            level.players().remove(observer);
            level.getServer().setDifficulty(difficulty, true);
            chunk.fillBiomesFromNoise((x, y, z, noise) -> original, sampler);
        }
        test.succeed();
    }

    @GameTest(template = WATERWAY, batch = "sea_drake_easy", timeoutTicks = 140)
    public static void bitesForFiveOnEasy(GameTestHelper test) {
        attackDiver(test, Difficulty.EASY, 5);
    }

    @GameTest(template = WATERWAY, batch = "sea_drake_normal", timeoutTicks = 140)
    public static void bitesForSevenOnNormal(GameTestHelper test) {
        attackDiver(test, Difficulty.NORMAL, 7);
    }

    @GameTest(template = WATERWAY, batch = "sea_drake_hard", timeoutTicks = 140)
    public static void bitesForNineOnHard(GameTestHelper test) {
        attackDiver(test, Difficulty.HARD, 9);
    }

    private static void attackDiver(GameTestHelper test, Difficulty difficulty, int damage) {
        var level = test.getLevel();
        var previous = level.getDifficulty();
        level.getServer().setDifficulty(difficulty, true);
        Vec3 start = Vec3.atBottomCenterOf(pool(test, 126, 9));
        var drake = spawnDrake(test, start);
        var diver = spawnDiver(test, start.add(5, 1, 0));
        float fullHealth = diver.getHealth();
        test.startSequence().thenWaitUntil(() -> test.assertTrue(drake.getTarget() == diver
                        && drake.getMoveControl().getSpeedModifier() == 1.8 && drake.getMoveControl().hasWanted(),
                        "Sea Drake did not acquire a submerged player and chase at ×1.8"))
                .thenWaitUntil(() -> test.assertTrue(drake.attack() == SeaDrake.Attack.BITE && diver.getHealth() == fullHealth,
                        "No bite windup at full health: attack=" + drake.attack() + ", health=" + diver.getHealth()
                                + ", distance=" + drake.distanceTo(diver)))
                .thenWaitUntil(() -> test.assertTrue(diver.getHealth() == fullHealth - damage
                                && Math.abs(drake.attackTicks(drake.tickCount) - SeaDrake.BITE_HIT_TICK) <= 1,
                        "Wrong attack damage or contact frame on " + difficulty + ": " + diver.getHealth()))
                .thenIdle(9).thenExecute(() -> {
                    test.assertTrue(diver.getHealth() == fullHealth - damage, "Unexpected player health after one bite: " + diver.getHealth());
                    drake.discard();
                    diver.discard();
                    level.getServer().setDifficulty(previous, true);
                }).thenSucceed();
    }

    @GameTest(template = WATERWAY, batch = "sea_drake_bite_miss", timeoutTicks = 100)
    public static void biteCanMissAMovingPlayer(GameTestHelper test) {
        var start = Vec3.atBottomCenterOf(pool(test, 126, 9));
        var drake = spawnDrake(test, start);
        var diver = spawnDiver(test, start.add(2.2, 0, 0));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(drake.attack() == SeaDrake.Attack.BITE,
                        "Sea Drake did not start the bite"))
                .thenExecute(() -> diver.setPos(start.add(7, 0, 0)))
                .thenIdle(SeaDrake.BITE_DURATION_TICKS).thenExecute(() -> {
                    test.assertTrue(diver.getHealth() == diver.getMaxHealth(), "Bite landed after the diver escaped the mouth");
                    drake.discard();
                    diver.discard();
                }).thenSucceed();
    }

    @GameTest(template = WATERWAY, batch = "sea_drake_tail", timeoutTicks = 100)
    public static void tailSweepsTwoTargetsWithoutHittingTheFrontOrOtherFish(GameTestHelper test) {
        var level = test.getLevel();
        var difficulty = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        Vec3 start = Vec3.atBottomCenterOf(pool(test, 126, 9));
        var drake = spawnDrake(test, start);
        Vec3 pivot = start.add(0, SeaDrake.BODY_PIVOT, 0);
        Vec3 leftPoint = SeaDrakeTailSweep.strikingSegments(pivot, -90, 0, 7)[3];
        Vec3 rightPoint = SeaDrakeTailSweep.strikingSegments(pivot, -90, 0, 12)[3];
        var left = spawnDiver(test, leftPoint.add(0, -0.85, 0));
        var right = spawnDiver(test, rightPoint.add(0, -0.85, 0));
        var front = spawnDiver(test, start.add(3.9, 0, 0));
        var cod = EntityType.COD.create(level);
        cod.moveTo(start.x - 2.8, start.y, start.z, 0, 0);
        cod.setNoAi(true);
        level.addFreshEntity(cod);
        double[] bestKnockback = {0.0};
        test.onEachTick(() -> bestKnockback[0] = Math.max(bestKnockback[0],
                Math.max(left.getDeltaMovement().horizontalDistance(), right.getDeltaMovement().horizontalDistance())));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(drake.attack() == SeaDrake.Attack.TAIL,
                        "Sea Drake never selected its tail attack against players behind it"))
                .thenIdle(SeaDrakeTailSweep.DURATION_TICKS).thenExecute(() -> {
                    test.assertTrue(left.getHealth() == 14 && right.getHealth() == 14 && bestKnockback[0] > 0.55,
                            "The tail did not sweep both divers once with knockback: " + left.getHealth() + "/"
                                    + right.getHealth() + ", knockback=" + bestKnockback[0]);
                    test.assertTrue(front.getHealth() == 20 && cod.getHealth() == cod.getMaxHealth()
                            && drake.attack() != SeaDrake.Attack.BITE,
                            "The tail hit the drake's front, a non-opponent, or overlapped a bite");
                    drake.discard();
                    left.discard();
                    right.discard();
                    front.discard();
                    cod.discard();
                    level.getServer().setDifficulty(difficulty, true);
                }).thenSucceed();
    }

    @GameTest(template = "sea_platinum_test", batch = "sea_drake_loot")
    public static void lootAlwaysDropsBothMaterialsWithIndependentLooting(GameTestHelper test) {
        var level = test.getLevel();
        var drake = ModEntityTypes.SEA_DRAKE.get().create(level);
        var killer = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var loot = level.getServer().reloadableRegistries().getLootTable(drake.getType().getDefaultLootTable());
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, drake)
                .withParameter(LootContextParams.ORIGIN, drake.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(killer))
                .withParameter(LootContextParams.ATTACKING_ENTITY, killer).create(LootContextParamSets.ENTITY);
        for (int looting = 0; looting <= 3; looting++) {
            var sword = Items.IRON_SWORD.getDefaultInstance();
            if (looting > 0) {
                sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOOTING), looting);
            }
            killer.setItemInHand(InteractionHand.MAIN_HAND, sword);
            int mostFangs = 0, mostHide = 0;
            boolean distinctRolls = false;
            for (int i = 1; i <= 384; i++) {
                var drops = loot.getRandomItems(params, 7919L * i);
                int fangs = drops.stream().filter(stack -> stack.is(ModItems.DRAGON_FANG.get())).mapToInt(stack -> stack.getCount()).sum();
                int hide = drops.stream().filter(stack -> stack.is(ModItems.SEA_DRAKE_HIDE.get())).mapToInt(stack -> stack.getCount()).sum();
                test.assertTrue(drops.size() == 2 && fangs >= 2 && hide >= 2 && fangs <= 5 + looting && hide <= 5 + looting,
                        "Invalid Sea Drake loot at Looting " + looting);
                mostFangs = Math.max(mostFangs, fangs);
                mostHide = Math.max(mostHide, hide);
                distinctRolls |= fangs != hide;
            }
            test.assertTrue(distinctRolls && mostFangs == 5 + looting && mostHide == 5 + looting,
                    "Expected independent, additive looting bonuses");
        }
        test.succeed();
    }

    private static BlockPos pool(GameTestHelper test, int y, int radius) {
        var level = test.getLevel();
        var center = level.getChunkAt(test.absolutePos(BlockPos.ZERO)).getPos().getMiddleBlockPosition(y);
        for (var pos : BlockPos.betweenClosed(center.offset(-radius, -3, -radius), center.offset(radius, 5, radius))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        return center;
    }

    private static SeaDrake spawnDrake(GameTestHelper test, Vec3 at) {
        var drake = ModEntityTypes.SEA_DRAKE.get().create(test.getLevel());
        drake.moveTo(at.x, at.y, at.z, -90, 0);
        drake.goalSelector.removeAllGoals(goal -> goal instanceof RandomStrollGoal);
        drake.setPersistenceRequired();
        test.assertTrue(test.getLevel().addFreshEntity(drake), "Could not stage Sea Drake");
        return drake;
    }

    private static Player spawnDiver(GameTestHelper test, Vec3 at) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(at.x, at.y, at.z, 0, 0);
        player.setNoGravity(true);
        player.getFoodData().setFoodLevel(10);
        player.baseTick();
        test.assertTrue(test.getLevel().addFreshEntity(player), "Could not stage submerged player");
        return player;
    }
}
