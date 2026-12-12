package aquaticexpansion.entity.fish;

import aquaticexpansion.gametest.TestSupport;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SleeperSharkGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK, batch = "sleeper_registry")
    public static void midnightHasOneEntryAndPlacementFitsTheShark(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.SLEEPER_SHARK.get();
        var fish = type.create(level);
        test.assertTrue(fish.getMaxHealth() == 40 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.30
                        && !Bucketable.class.isInstance(fish) && type.getCategory() == MobCategory.WATER_AMBIENT
                        && SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER,
                "Wrong sleeper profile");
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : biomes.holders().toList()) {
            var spawns = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            test.assertTrue(biome.is(PelagicBiomes.MIDNIGHT_ZONE) ? spawns.size() == 1
                            && spawns.get(0).getWeight().asInt() == 1 && spawns.get(0).minCount == 1
                            && spawns.get(0).maxCount == 1 : spawns.isEmpty(),
                    "Wrong sleeper spawn entry in " + biome.key().location());
        }
        var tag = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, SleeperShark.ID + "_prey"));
        var diet = BuiltInRegistries.ENTITY_TYPE.getTag(tag).orElseThrow().stream()
                .map(Holder::value).collect(Collectors.toSet());
        test.assertTrue(diet.equals(Set.of(ModEntityTypes.COELACANTH.get(), ModEntityTypes.ANGLERFISH.get())),
                "Incorrect sleeper prey list");

        var site = pool(test, -22, 3);
        var chunk = level.getChunkAt(site);
        var previous = level.getBiome(site);
        var sampler = level.getChunkSource().randomState().sampler();
        try {
            var midnight = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
            chunk.fillBiomesFromNoise((x, y, z, noise) -> midnight, sampler);
            test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                    "Open water at Y=-22 must be valid");
            level.setBlock(site.east(), Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                    "The spawning collision box accepted a wall to its side");
            level.setBlock(site.east(), Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(site.north().above(), Blocks.AIR.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                    "The spawning collision box was partly above water");
            level.setBlock(site.north().above(), Blocks.WATER.defaultBlockState(), 2);
            for (var key : List.of(PelagicBiomes.PELAGIC_OCEAN, Biomes.DEEP_COLD_OCEAN, Biomes.RIVER)) {
                var other = biomes.getHolderOrThrow(key);
                chunk.fillBiomesFromNoise((x, y, z, noise) -> other, sampler);
                test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, site, level.random),
                        "Unexpected sleeper natural placement in " + key.location());
            }
        } finally {
            chunk.fillBiomesFromNoise((x, y, z, noise) -> previous, sampler);
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "sleeper_registry")
    public static void eggUsesDeliveredColorsAndWorksOnLand(GameTestHelper test) {
        var level = test.getLevel();
        BlockPos local = new BlockPos(2, 2, 2);
        test.setBlock(local.below(), Blocks.STONE);
        var cell = test.absolutePos(local);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SleeperEggTest"));
        var egg = ModItems.SLEEPER_SHARK_SPAWN_EGG.get();
        test.assertTrue(egg.getType(egg.getDefaultInstance()) == ModEntityTypes.SLEEPER_SHARK.get() && egg.getColor(0) == 0x404A4B
                        && egg.getColor(1) == 0xA5AEAA, "Wrong sleeper egg colors or type");
        player.setItemInHand(InteractionHand.MAIN_HAND, egg.getDefaultInstance());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(cell), Direction.UP, cell.below(), false);
        test.assertTrue(egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Sleeper egg failed away from natural spawn conditions");
        var sharks = level.getEntitiesOfClass(SleeperShark.class, new AABB(cell).inflate(0.7));
        test.assertTrue(sharks.size() == 1, "Expected one sleeper from the egg");
        var shark = sharks.get(0);
        shark.setPersistenceRequired();
        test.runAtTickTime(4, () -> {
            var pos = shark.position();
            test.runAfterDelay(18, () -> {
                test.assertTrue(shark.isStranded() && shark.onGround() && shark.position().distanceToSqr(pos) < 1.0E-6,
                        "The stranded shark did not use the shared shark ground behavior; stranded=" + shark.isStranded()
                        + " ground=" + shark.onGround() + " removal=" + shark.getRemovalReason() + " drift=" + shark.position().distanceToSqr(pos));
                shark.discard();
                test.succeed();
            });
        });
    }

    @GameTest(template = TANK, batch = "sleeper_ignores_flashlight", timeoutTicks = 90)
    public static void doesNotHuntFlashlightFish(GameTestHelper test) {
        var center = Vec3.atBottomCenterOf(pool(test, 126, 8));
        var fish = spawn(test, ModEntityTypes.FLASHLIGHT_FISH.get(), center.add(3.5, 0, 0));
        fish.setNoAi(true);
        var shark = spawn(test, ModEntityTypes.SLEEPER_SHARK.get(), center);
        shark.goalSelector.removeAllGoals(goal -> goal instanceof RandomSwimmingGoal);
        float health = fish.getHealth();
        test.onEachTick(() -> test.assertTrue(shark.getTarget() == null && fish.getHealth() == health,
                "The sleeper shark hunted a flashlight fish"));
        test.runAtTickTime(60, () -> {
            test.assertTrue(shark.isInWater() && fish.isInWater() && shark.distanceTo(fish) < 5,
                    "The flashlight fish was not available for prey selection");
            shark.discard();
            fish.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "sleeper_hunts_coelacanth", timeoutTicks = 125)
    public static void activelyCatchesCoelacanth(GameTestHelper test) {
        checkPredation(test, ModEntityTypes.COELACANTH.get());
    }

    @GameTest(template = TANK, batch = "sleeper_hunts_anglerfish", timeoutTicks = 125)
    public static void activelyCatchesAnglerfish(GameTestHelper test) {
        checkPredation(test, ModEntityTypes.ANGLERFISH.get());
    }

    private static void checkPredation(GameTestHelper test, EntityType<? extends Mob> preyType) {
        var level = test.getLevel();
        var previous = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        Vec3 center = Vec3.atBottomCenterOf(pool(test, 126, 8));
        var prey = spawn(test, preyType, center.add(4.5, 0, 0));
        prey.setNoAi(true);
        var shark = spawn(test, ModEntityTypes.SLEEPER_SHARK.get(), center);
        float expected = Math.max(0, prey.getHealth() - 7);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(shark.getTarget() == prey
                        && shark.motion() == SleeperShark.Motion.PREDATE && shark.getMoveControl().hasWanted()
                        && shark.getMoveControl().getSpeedModifier() == 2.0, "Expected a ×2 pursuit of " + preyType))
                .thenWaitUntil(() -> test.assertTrue(prey.getHealth() == expected,
                        "Unexpected bite damage to " + preyType + ": " + prey.getHealth()))
                .thenExecute(() -> {
                    shark.discard();
                    prey.discard();
                    level.getServer().setDifficulty(previous, true);
                }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "sleeper_retaliation", timeoutTicks = 220)
    public static void retaliatesAgainstPlayersWithExactDifficultyAndCooldown(GameTestHelper test) {
        var level = test.getLevel();
        var previous = level.getDifficulty();
        var center = Vec3.atBottomCenterOf(pool(test, 126, 7));
        var difficulties = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
        for (int i = 0; i < difficulties.size(); i++) {
            int phase = i;
            test.runAtTickTime(1 + phase * 66, () -> {
                level.getServer().setDifficulty(difficulties.get(phase), true);
                var shark = spawn(test, ModEntityTypes.SLEEPER_SHARK.get(), center);
                shark.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                player.setPos(center.add(1.65, 0, 0));
                player.baseTick();
                long[] firstHit = {-1};
                int damage = 6 + phase;
                test.startSequence().thenIdle(3).thenExecute(() -> {
                    test.assertTrue(player.getHealth() == 20 && shark.getTarget() == null,
                            "An undisturbed player must remain neutral");
                    test.assertTrue(shark.hurt(level.damageSources().playerAttack(player), 1), "Player provocation failed");
                }).thenWaitUntil(() -> {
                    float elapsed = shark.biteAnimationTicks(shark.tickCount);
                    test.assertTrue(shark.getTarget() == player && elapsed >= 0 && elapsed < 6 && player.getHealth() == 20,
                            "The shark never wound up a bite against its attacker");
                }).thenWaitUntil(() -> {
                    test.assertTrue(player.getHealth() == 20 - damage && shark.biteAnimationTicks(shark.tickCount) >= 6,
                            "Wrong first bite on " + difficulties.get(phase) + ": " + player.getHealth());
                    firstHit[0] = level.getGameTime();
                }).thenIdle(20).thenExecute(() -> {
                    // The untracked mock player never ticks its vanilla damage immunity.
                    player.invulnerableTime = 0;
                }).thenIdle(19).thenExecute(() -> {
                    test.assertTrue(player.getHealth() == 20 - damage, "Second bite landed early");
                }).thenWaitUntil(() -> {
                    test.assertTrue(player.getHealth() == 20 - 2 * damage && level.getGameTime() - firstHit[0] >= 40,
                            "Second bite did not honor the 40-tick cooldown: health=" + player.getHealth()
                                    + " elapsed=" + (level.getGameTime() - firstHit[0]));
                }).thenExecute(() -> player.setPos(center.add(32, 0, 0)))
                        .thenWaitUntil(() -> test.assertTrue(shark.getTarget() == null && shark.motion() == SleeperShark.Motion.SWIM,
                                "A distant attacker must be forgotten"))
                        .thenExecute(() -> {
                            shark.discard();
                            if (phase == 2) {
                                level.getServer().setDifficulty(previous, true);
                                test.succeed();
                            }
                        });
            });
        }
    }

    @GameTest(template = TANK, batch = "sleeper_boundaries", timeoutTicks = 120)
    public static void dropsPursuitAtTheUpperLayerAndIgnoresBlockedPrey(GameTestHelper test) {
        var level = test.getLevel();
        var cell = pool(test, -3, 6);
        var center = Vec3.atBottomCenterOf(cell);
        var chunk = level.getChunkAt(cell);
        var oldBiome = level.getBiome(cell);
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var midnight = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        var upper = biomes.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        var sampler = level.getChunkSource().randomState().sampler();
        chunk.fillBiomesFromNoise((x, y, z, noise) -> y < 0 ? midnight : upper, sampler);
        var shark = spawn(test, ModEntityTypes.SLEEPER_SHARK.get(), center);
        shark.goalSelector.removeAllGoals(goal -> goal instanceof RandomSwimmingGoal);
        var prey = spawn(test, ModEntityTypes.COELACANTH.get(), center.add(3.5, 0, 0));
        prey.setNoAi(true);
        float health = prey.getHealth();
        test.startSequence().thenWaitUntil(() -> test.assertTrue(shark.getTarget() == prey,
                        "The shark never acquired the reachable midnight prey"))
                .thenExecute(() -> prey.setPos(prey.getX(), 1, prey.getZ()))
                .thenWaitUntil(() -> test.assertTrue(shark.getTarget() == null && shark.motion() == SleeperShark.Motion.SWIM
                                && shark.getY() < 0 && prey.getHealth() == health,
                        "The shark followed the prey out of Midnight Zone"))
                .thenExecute(() -> {
                    prey.setPos(center.add(3.3, 0, 0));
                    for (var wall : BlockPos.betweenClosed(cell.offset(2, -2, -3), cell.offset(2, 3, 3))) {
                        level.setBlock(wall, Blocks.STONE.defaultBlockState(), 2);
                    }
                }).thenIdle(45).thenExecute(() -> {
                    test.assertTrue(shark.getTarget() == null && prey.getHealth() == health,
                            "Full wall did not block the shark's target and bite");
                    chunk.fillBiomesFromNoise((x, y, z, noise) -> oldBiome, sampler);
                    shark.discard();
                    prey.discard();
                }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "sleeper_switch", timeoutTicks = 120)
    public static void playerProvocationTakesPriorityOverPredation(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 center = Vec3.atBottomCenterOf(pool(test, 126, 10));
        var cod = spawn(test, EntityType.COD, center.add(1.5, 0, 2));
        cod.setNoAi(true);
        var shark = spawn(test, ModEntityTypes.SLEEPER_SHARK.get(), center);
        var prey = spawn(test, ModEntityTypes.COELACANTH.get(), center.add(5, 0, 0));
        prey.setNoAi(true);
        float health = prey.getHealth();
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(center.add(8, 0, 0));
        player.baseTick();
        test.startSequence().thenWaitUntil(() -> test.assertTrue(shark.getTarget() == prey
                        && shark.getMoveControl().hasWanted() && shark.getMoveControl().getSpeedModifier() == 2.0,
                "The shark should pass the cod and pursue the coelacanth"))
                .thenExecute(() -> test.assertTrue(shark.hurt(level.damageSources().playerAttack(player), 1),
                        "Player attack did not provoke the shark"))
                .thenWaitUntil(() -> test.assertTrue(shark.getTarget() == player && shark.getMoveControl().hasWanted()
                                && shark.getMoveControl().getSpeedModifier() == 1.90 && prey.getHealth() == health,
                        "Player retaliation must take over using its own pursuit speed"))
                .thenExecute(() -> {
                    shark.discard();
                    cod.discard();
                    prey.discard();
                }).thenSucceed();
    }

    @GameTest(template = "sea_platinum_test", batch = "sleeper_loot")
    public static void lootUsesBothIndependentVanillaStyleSharkPools(GameTestHelper test) {
        var level = test.getLevel();
        var fish = ModEntityTypes.SLEEPER_SHARK.get().create(level);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var loot = level.getServer().reloadableRegistries().getLootTable(fish.getType().getDefaultLootTable());
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player).create(LootContextParamSets.ENTITY);
        for (int looting = 0; looting <= 3; looting++) {
            var sword = Items.IRON_SWORD.getDefaultInstance();
            if (looting > 0) sword.enchant(TestSupport.enchantment(level, Enchantments.LOOTING), looting);
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            int maxSteak = 0;
            int maxTeeth = 0;
            boolean independent = false;
            for (long seed = 1; seed <= 384; seed++) {
                var items = loot.getRandomItems(params, seed * 7919);
                int steak = items.stream().filter(item -> item.is(ModItems.RAW_SHARK_STEAK.get())).mapToInt(item -> item.getCount()).sum();
                int teeth = items.stream().filter(item -> item.is(ModItems.SHARK_TOOTH.get())).mapToInt(item -> item.getCount()).sum();
                test.assertTrue(items.size() == 2 && steak >= 2 && teeth >= 2 && steak <= 4 + looting && teeth <= 4 + looting,
                        "Wrong item types or drop amounts");
                independent |= steak != teeth;
                maxSteak = Math.max(maxSteak, steak);
                maxTeeth = Math.max(maxTeeth, teeth);
            }
            test.assertTrue(independent && maxSteak == 4 + looting && maxTeeth == 4 + looting,
                    "Sleeper Looting failed to preserve independent shark pools");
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

    private static <T extends Mob> T spawn(GameTestHelper test, EntityType<T> type, Vec3 at) {
        T fish = type.create(test.getLevel());
        fish.moveTo(at.x, at.y, at.z, -90, 0);
        fish.setPersistenceRequired();
        test.getLevel().addFreshEntity(fish);
        return fish;
    }
}
