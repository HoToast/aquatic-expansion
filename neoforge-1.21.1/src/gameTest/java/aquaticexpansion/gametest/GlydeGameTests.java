package aquaticexpansion.gametest;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.entity.monster.Glyde;
import aquaticexpansion.entity.projectile.GlydeJellyfish;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GlydeGameTests {
    private static final String ROOM = "predator_waterway";
    private static final String BATCH = "glyde";

    @GameTest(template = ROOM, batch = BATCH)
    public static void glydeUsesMonsterPoolAndOnlySpawnsAtEligibleWaterSurface(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.GLYDE.get();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        test.assertTrue(type.getCategory() == MobCategory.MONSTER, "Expected the vanilla monster cap");
        for (var biome : registry.holders().toList()) {
            int weight = biome.is(Biomes.WARM_OCEAN) ? 2
                    : biome.is(Biomes.LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_LUKEWARM_OCEAN) ? 1 : 0;
            var entries = biome.value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            if (weight == 0) {
                test.assertTrue(entries.isEmpty(), "Unexpected Glyde in " + biome.key().location());
            } else {
                test.assertTrue(entries.size() == 1, "Missing or duplicate Glyde pool entry");
                var entry = entries.get(0);
                test.assertTrue(entry.getWeight().asInt() == weight && entry.minCount == 1 && entry.maxCount == 1,
                        "Incorrect weight or group size in " + biome.key().location());
            }
        }
        BlockPos rel = new BlockPos(4, 2, 4);
        BlockPos surface = test.absolutePos(rel);
        // BiomeManager can read a neighboring quart cell when sampling a block position.
        BlockPos biomeMin = surface.offset(-8, 0, -8).atY(Math.max(level.getMinBuildHeight(), surface.getY() - 8));
        BlockPos biomeMax = surface.offset(8, 0, 8).atY(Math.min(level.getMaxBuildHeight() - 1, surface.getY() + 8));
        var original = level.getBiome(surface).unwrapKey().orElseThrow().location().toString();
        var server = level.getServer();
        Difficulty difficulty = level.getDifficulty();
        try {
            server.setDifficulty(Difficulty.NORMAL, true);
            fillBiome(test, biomeMin, biomeMax, "minecraft:warm_ocean");
            test.assertTrue(level.getBiome(surface).is(Biomes.WARM_OCEAN),
                    "Test water is outside the warm-ocean fixture at " + surface + ": " + level.getBiome(surface).unwrapKey());
            for (var pos : BlockPos.betweenClosed(rel.offset(-1, 0, -1), rel.offset(1, 4, 1))) {
                test.setBlock(pos, pos.getY() == rel.getY() ? Blocks.WATER : Blocks.AIR);
            }
            test.setBlock(rel.below(), Blocks.WATER);
            test.assertTrue(canSpawnNaturally(test, surface), "Warm ocean surface rejected");
            test.assertTrue(!canSpawnNaturally(test, surface.below()), "Submerged spawn accepted");
            test.assertTrue(!canSpawnNaturally(test, surface.above()), "Dry spawn accepted");
            var mob = type.create(level);
            test.assertTrue(mob != null && mob.getMaxSpawnClusterSize() == 1 && mob.getMaxHealth() == 30.0F,
                    "Expected a single 30-HP Glyde");
            mob.moveTo(surface.getX() + .5D, surface.getY(), surface.getZ() + .5D, 0.0F, 0.0F);
            test.assertTrue(EventHooks.checkSpawnPosition(mob, level, MobSpawnType.NATURAL),
                    "Water was incorrectly treated as spawn obstruction");
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(surface), MobSpawnType.NATURAL, null);
            double waterline = surface.getY() + level.getFluidState(surface).getHeight(level, surface);
            test.assertTrue(Math.abs(mob.getY() + Glyde.WATERLINE_HEIGHT - waterline) < 0.001D,
                    "Natural spawn did not start at the authored waterline");
            fillBiome(test, biomeMin, biomeMax, "minecraft:lukewarm_ocean");
            test.assertTrue(canSpawnNaturally(test, surface), "Lukewarm ocean surface rejected");
            fillBiome(test, biomeMin, biomeMax, "minecraft:deep_lukewarm_ocean");
            test.assertTrue(canSpawnNaturally(test, surface), "Deep lukewarm ocean surface rejected");
            server.setDifficulty(Difficulty.PEACEFUL, true);
            test.assertTrue(!canSpawnNaturally(test, surface), "Peaceful spawned a Glyde");
            server.setDifficulty(Difficulty.NORMAL, true);
            fillBiome(test, biomeMin, biomeMax, "minecraft:plains");
            test.assertTrue(!canSpawnNaturally(test, surface), "An unlisted biome spawned a Glyde");
        } finally {
            fillBiome(test, biomeMin, biomeMax, original);
            server.setDifficulty(difficulty, true);
        }
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 90)
    public static void naturalSpawnerAddsGlydeInDaylightAndAtNight(GameTestHelper test) {
        var level = test.getLevel();
        var chunk = level.getChunk(42, 37);
        var chunkPos = chunk.getPos();
        var center = chunkPos.getMiddleBlockPosition(175);
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, chunkPos, 2, center);
        BlockPos min = center.offset(-8, -2, -8);
        BlockPos max = center.offset(7, 0, 7);
        fillBiome(test, min, max, "minecraft:warm_ocean");
        for (var pos : BlockPos.betweenClosed(min, max)) {
            level.setBlock(pos, (pos.getY() == min.getY() ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
        }
        test.runAfterDelay(35, () -> {
            var observer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "GlydeSpawnTest"));
            observer.setPos(center.getX() + 42.0D, center.getY(), center.getZ());
            long previousTime = level.getDayTime();
            level.players().add(observer);
            try {
                for (long time : new long[]{6000, 18000}) {
                    level.setDayTime(time);
                    level.updateSkyBrightness();
                    test.assertTrue(level.isDay() == (time == 6000)
                                    && level.getBrightness(LightLayer.SKY, center) >= 12,
                            "Expected an open sea surface at the scheduled time");
                    if (time == 6000) {
                        var zombie = EntityType.ZOMBIE.create(level);
                        zombie.setPos(Vec3.atBottomCenterOf(center));
                        test.assertTrue(!zombie.checkSpawnRules(level, MobSpawnType.NATURAL),
                                "The ordinary monster daylight veto was bypassed");
                    }
                    var type = ModEntityTypes.GLYDE.get();
                    int[] spawned = {0};
                    for (int i = 0; i < 10_000 && spawned[0] == 0; i++) {
                        NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, chunk, center,
                                (candidate, pos, unused) -> candidate == type && chunkPos.equals(new ChunkPos(pos)),
                                (mob, unused) -> {
                                    test.assertTrue(mob.getType() == type && mob.isAddedToLevel(),
                                            "NaturalSpawner did not insert the Glyde");
                                    BlockPos water = BlockPos.containing(mob.getX(), center.getY(), mob.getZ());
                                    double surface = water.getY() + level.getFluidState(water).getHeight(level, water);
                                    test.assertTrue(Math.abs(mob.getY() + Glyde.WATERLINE_HEIGHT - surface) < 0.001D,
                                            "NaturalSpawner inserted a Glyde away from the waterline");
                                    spawned[0]++;
                                    mob.discard();
                                });
                    }
                    test.assertTrue(spawned[0] == 1, "Expected one naturally spawned Glyde at time " + time);
                }
            } finally {
                level.players().remove(observer);
                level.setDayTime(previousTime);
                level.updateSkyBrightness();
            }
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 190)
    public static void glydeAttacksAcrossShoreOnFixedCadence(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 2, 2, 7, 2, 7)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var glyde = test.spawn(ModEntityTypes.GLYDE.get(), 4.5F, 2.05F, 4.5F);
        var target = test.spawn(EntityType.IRON_GOLEM, 12.5F, 2.11F, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        var observer = new LaunchObserver(glyde);
        NeoForge.EVENT_BUS.register(observer);
        test.assertTrue(!glyde.beginThrow(glyde.position().add(16.01D, 0.0D, 0.0D)),
                "Throw accepted a point beyond 16 blocks");
        glyde.setTarget(target);
        test.onEachTick(() -> {
            test.assertTrue(glyde.getX() < test.absoluteVec(new Vec3(8.0D, 0.0D, 0.0D)).x,
                    "Glyde climbed onto the beach while pursuing the target");
        });
        test.runAfterDelay(143, () -> {
            NeoForge.EVENT_BUS.unregister(observer);
            test.assertTrue(observer.ticks.size() == 2 && observer.ticks.get(1) - observer.ticks.get(0) == 96,
                    "Expected two releases precisely 96 ticks apart, got " + observer.ticks);
            test.assertTrue(observer.authoredRelease, "A projectile did not release from the authored hand at throw tick 3");
            test.assertTrue(target.getHealth() < target.getMaxHealth(), "The shore target was not hit");
            var saved = glyde.saveWithoutId(new CompoundTag());
            var loaded = ModEntityTypes.GLYDE.get().create(test.getLevel());
            test.assertTrue(loaded != null, "Reloaded Glyde missing");
            loaded.load(saved);
            test.assertTrue(!loaded.beginThrow(target.getBoundingBox().getCenter()), "Reload bypassed the cooldown");
            observer.shots.forEach(GlydeJellyfish::discard);
            target.discard();
            glyde.discard();
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 75)
    public static void displacedGlydeRecoversButCannotAttackBelowTheSurface(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 1, 7, 5, 7)) {
            boolean poolBoundary = pos.getY() == 1 || pos.getX() == 1 || pos.getX() == 7
                    || pos.getZ() == 1 || pos.getZ() == 7;
            test.setBlock(pos, poolBoundary ? Blocks.STONE : Blocks.WATER);
        }
        for (var pos : BlockPos.betweenClosed(2, 6, 2, 6, 9, 6)) {
            test.setBlock(pos, Blocks.AIR);
        }
        var glyde = test.spawn(ModEntityTypes.GLYDE.get(), 4.5F, 2.05F, 4.5F);
        var target = test.absoluteVec(new Vec3(10.5D, 5.0D, 4.5D));
        test.assertTrue(!glyde.beginThrow(target), "Wind-up started while knocked beneath the surface");
        BlockPos water = test.absolutePos(new BlockPos(4, 5, 4));
        double surface = water.getY() + test.getLevel().getFluidState(water).getHeight(test.getLevel(), water);
        test.runAfterDelay(43, () -> {
            test.assertTrue(Math.abs(glyde.getY() + Glyde.WATERLINE_HEIGHT - surface) < 0.15D,
                    "Glyde failed to recover to the surface. Feet " + glyde.getY() + ", waterline " + surface);
            glyde.discard();
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void projectileDamagesAndParalyzesTwoDifferentTargetsThenEnds(GameTestHelper test) {
        var server = test.getLevel().getServer();
        Difficulty original = test.getLevel().getDifficulty();
        var owner = test.spawn(ModEntityTypes.GLYDE.get(), 1.5F, 15.0F, 1.5F);
        try {
            Difficulty[] difficulties = {Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD};
            for (int i = 0; i < difficulties.length; i++) {
                server.setDifficulty(difficulties[i], true);
                int damage = 4 + i;
                int duration = i == 2 ? 300 : 160;
                Vec3 origin = test.absoluteVec(new Vec3(4.0D, 16.0D, 4.0D + i * 3.0D));
                var first = test.spawn(EntityType.PIG, 4, 15, 4);
                first.setPos(origin.add(2.0D, -0.45D, 0.0D));
                var projectile = fire(test, owner, origin, new Vec3(1.0D, 0.0D, 0.0D));
                tickUntil(projectile, 5, () -> projectile.bounceTicks(0.0F) >= 0.0F);
                verifyDamage(test, first, damage, duration);
                test.assertTrue(!projectile.isRemoved(), "First hit destroyed the projectile");
                Vec3 rebound = projectile.getDeltaMovement();
                Vec3 contact = projectile.position();
                double pitch = Math.toDegrees(Math.atan2(rebound.y, rebound.horizontalDistance()));
                test.assertTrue(pitch >= 15.0D && pitch <= 45.0D && Math.abs(rebound.length() - .8D) < .0001D,
                        "Invalid rebound elevation or speed");
                var saved = projectile.saveWithoutId(new CompoundTag());
                projectile.discard();
                var loaded = ModEntityTypes.GLYDE_JELLYFISH.get().create(test.getLevel());
                test.assertTrue(loaded != null, "Reloaded projectile missing");
                loaded.load(saved);
                test.getLevel().addFreshEntity(loaded);
                loaded.setPos(origin);
                loaded.setDeltaMovement(3.0D, 0.0D, 0.0D);
                loaded.tick();
                test.assertTrue(!loaded.isRemoved() && first.getHealth() == first.getMaxHealth() - damage,
                        "Repeated hit on the saved first UUID");
                var second = test.spawn(EntityType.PIG, 5, 15, 5);
                second.setPos(contact.add(rebound.normalize().scale(1.8D)).subtract(0.0D, .45D, 0.0D));
                loaded.setPos(contact);
                loaded.setDeltaMovement(rebound);
                tickUntil(loaded, 6, loaded::isRemoved);
                verifyDamage(test, second, damage, duration);
                test.assertTrue(loaded.isRemoved(), "Second hit allowed a third flight");
                var drops = test.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        first.getBoundingBox().inflate(5.0D));
                test.assertTrue(drops.stream().noneMatch(drop -> drop.getItem().is(ModItems.BOUNCING_JELLYFISH.get())),
                        "A collision improperly spawned bouncing jellyfish loot");
                first.discard();
                second.discard();
            }
            test.assertTrue(owner.getHealth() == 30.0F, "Owner was injured by its projectile");
        } finally {
            server.setDifficulty(original, true);
            owner.discard();
        }
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void jellyfishCrossesWaterStopsAtSolidAndExpiresAfterThreeHundredTicks(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(3, 2, 4, 7, 3, 4)) {
            test.setBlock(pos, Blocks.WATER);
        }
        test.setBlock(new BlockPos(8, 2, 4), Blocks.GLASS);
        var origin = test.absoluteVec(new Vec3(3.5D, 2.5D, 4.5D));
        var projectile = fire(test, null, origin, new Vec3(1.0D, 0.0D, 0.0D));
        projectile.setNoGravity(true);
        for (int i = 0; i < 3; i++) {
            projectile.tick();
            test.assertTrue(!projectile.isRemoved(), "Liquid incorrectly counted as a solid collision");
        }
        tickUntil(projectile, 6, projectile::isRemoved);
        test.assertTrue(projectile.isRemoved() && projectile.bounceTicks(0.0F) < 0.0F,
                "Glass should destroy without a bounce");
        Vec3 clear = test.absoluteVec(new Vec3(4.5D, 18.0D, 4.5D));
        var old = fire(test, null, clear, Vec3.ZERO);
        CompoundTag saved = old.saveWithoutId(new CompoundTag());
        old.discard();
        saved.putInt("Age", 298);
        saved.putLong("BounceStart", test.getLevel().getGameTime());
        saved.putUUID("FirstHit", java.util.UUID.randomUUID());
        var reloaded = ModEntityTypes.GLYDE_JELLYFISH.get().create(test.getLevel());
        test.assertTrue(reloaded != null, "Missing reloaded rebound projectile");
        reloaded.load(saved);
        reloaded.setNoGravity(true);
        test.getLevel().addFreshEntity(reloaded);
        reloaded.tick();
        test.assertTrue(!reloaded.isRemoved(), "Expired before tick 300");
        reloaded.tick();
        test.assertTrue(reloaded.isRemoved(), "Rebound did not count its original age");
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void glydeLootUsesRegisteredItemAndNormalLooting(GameTestHelper test) {
        var level = test.getLevel();
        var glyde = ModEntityTypes.GLYDE.get().create(level);
        test.assertTrue(glyde != null, "Could not construct Glyde loot context");
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var sword = new ItemStack(Items.IRON_SWORD);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        var damage = level.damageSources().playerAttack(player);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, glyde)
                .withParameter(LootContextParams.ORIGIN, glyde.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, damage)
                .withParameter(LootContextParams.ATTACKING_ENTITY, player)
                .withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, player)
                .create(LootContextParamSets.ENTITY);
        var table = level.getServer().reloadableRegistries().getLootTable(glyde.getType().getDefaultLootTable());
        int[] base = new int[96];
        var seen = new java.util.HashSet<Integer>();
        for (int i = 0; i < base.length; i++) {
            base[i] = countLoot(test, table.getRandomItems(params, i + 1L));
            seen.add(base[i]);
        }
        test.assertTrue(seen.equals(java.util.Set.of(0, 1, 2)), "Expected base counts 0, 1, and 2");
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(level, Enchantments.LOOTING), 3);
        int max = 0;
        for (int i = 0; i < base.length; i++) {
            int count = countLoot(test, table.getRandomItems(params, i + 1L));
            test.assertTrue(count >= base[i] && count <= 5, "Incorrect vanilla Looting bonus");
            max = Math.max(max, count);
        }
        test.assertTrue(max > 2, "Looting never increased the yield");
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 100)
    public static void legacyGlydeLoadsHealthAndDiesAtTickEighty(GameTestHelper test) {
        var glyde = test.spawn(ModEntityTypes.GLYDE.get(), 3.5F, 2.7F, 4.5F);
        glyde.setNoAi(true);
        glyde.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0D);
        glyde.setHealth(20.0F);
        CompoundTag old = glyde.saveWithoutId(new CompoundTag());
        old.remove("NextAttack");
        old.putInt("DeathAttackTick", 27);
        glyde.load(old);
        test.assertTrue(glyde.getMaxHealth() == 30.0F && glyde.getHealth() == 30.0F
                && glyde.attackTicks(0.0F) < 0.0F, "Legacy save did not load into the new defaults");
        CompoundTag implicitHealth = old.copy();
        implicitHealth.remove("Attributes");
        glyde.load(implicitHealth);
        test.assertTrue(glyde.getMaxHealth() == 30.0F && glyde.getHealth() == 30.0F,
                "Legacy full health with default attributes was not migrated");
        implicitHealth.putFloat("Health", 12.0F);
        glyde.load(implicitHealth);
        test.assertTrue(glyde.getMaxHealth() == 30.0F && glyde.getHealth() == 12.0F,
                "Migration changed the health of a wounded Glyde");
        test.assertTrue(glyde.hurt(test.getLevel().damageSources().generic(), 100.0F) && glyde.isDeadOrDying(),
                "Expected lethal damage to start the death sequence");
        test.succeedWhen(() -> {
            test.assertTrue(glyde.isRemoved(), "Waiting for normal death completion");
            test.assertTrue(glyde.deathTime == 80, "Expected removal at death tick 80, got " + glyde.deathTime);
        });
    }

    private static void fillBiome(GameTestHelper test, BlockPos a, BlockPos b, String id) {
        var server = test.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(test.getLevel())
                .withSuppressedOutput(), "fillbiome " + a.toShortString().replace(",", "") + " "
                        + b.toShortString().replace(",", "") + " " + id);
    }

    private static GlydeJellyfish fire(GameTestHelper test, Glyde owner, Vec3 origin, Vec3 direction) {
        var shot = ModEntityTypes.GLYDE_JELLYFISH.get().create(test.getLevel());
        test.assertTrue(shot != null, "Expected a jellyfish instance");
        shot.setOwner(owner);
        shot.setPos(origin);
        shot.shoot(direction.x, direction.y, direction.z, GlydeJellyfish.LAUNCH_SPEED, 0.0F);
        test.getLevel().addFreshEntity(shot);
        return shot;
    }

    private static void tickUntil(GlydeJellyfish shot, int ticks, java.util.function.BooleanSupplier done) {
        for (int i = 0; i < ticks && !shot.isRemoved() && !done.getAsBoolean(); i++) {
            shot.tick();
        }
    }

    private static void verifyDamage(GameTestHelper test, net.minecraft.world.entity.LivingEntity target, int damage,
                                     int duration) {
        var effect = target.getEffect(ModEffects.PARALYSIS);
        test.assertTrue(target.getHealth() == target.getMaxHealth() - damage, "Unexpected difficulty damage");
        test.assertTrue(effect != null && effect.getAmplifier() == 1 && effect.getDuration() == duration
                && Paralysis.isActive(target), "Missing Paralysis II, duration, or immediate onset");
    }

    private static int countLoot(GameTestHelper test, java.util.List<ItemStack> generated) {
        var drops = generated.stream().filter(stack -> !stack.isEmpty()).toList();
        test.assertTrue(drops.stream().allMatch(stack -> stack.is(ModItems.BOUNCING_JELLYFISH.get())),
                "Unexpected loot item " + drops);
        return drops.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static boolean canSpawnNaturally(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        var type = ModEntityTypes.GLYDE.get();
        return SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.getRandom());
    }

    private static final class LaunchObserver {
        private final Glyde owner;
        private final ArrayList<Long> ticks = new ArrayList<>();
        private final ArrayList<GlydeJellyfish> shots = new ArrayList<>();
        private boolean authoredRelease = true;

        private LaunchObserver(Glyde owner) {
            this.owner = owner;
        }

        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof GlydeJellyfish launched && launched.getOwner() == owner) {
                ticks.add(owner.level().getGameTime());
                shots.add(launched);
                authoredRelease &= (int) owner.attackTicks(0.0F) == Glyde.PREPARE_TICKS + Glyde.RELEASE_TICK
                        && launched.position().distanceToSqr(owner.releasePosition()) < 1.0E-6D;
            }
        }
    }
}
