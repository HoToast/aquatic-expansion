package aquaticexpansion.gametest;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.monster.DrownedFisherman;
import aquaticexpansion.entity.monster.DrownedFisherman.Animation;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModSoundEvents;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.SwampHutPiece;
import net.minecraft.world.level.levelgen.structure.structures.SwampHutStructure;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.world.phys.Vec3;




import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;




@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DrownedFishermanGameTests {
    private static final String TEMPLATE = SeaPlatinumGameTests.TEMPLATE;
    private static final String BATCH = "drownedFisherman";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fishermanKeepsVanillaAttributesAndItsAssignedWeapon(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.DROWNED_FISHERMAN.get();
        var normal = EntityType.DROWNED.create(level);
        test.assertTrue(type.getCategory() == MobCategory.MONSTER
                && type.getWidth() == EntityType.DROWNED.getWidth()
                && type.getHeight() == EntityType.DROWNED.getHeight()
                && SpawnPlacements.getPlacementType(type) == SpawnPlacements.getPlacementType(EntityType.DROWNED)
                && SpawnPlacements.getHeightmapType(type) == SpawnPlacements.getHeightmapType(EntityType.DROWNED),
                "Fisherman changed the vanilla spawn category, geometry or placement");
        var hard = new DifficultyInstance(Difficulty.HARD, 4_000_000L, 2_000_000L, 1.0F);
        var counts = new EnumMap<HarpoonVariant, Integer>(HarpoonVariant.class);
        for (int i = 0; i < 480; i++) {
            var fisherman = type.create(level);
            fisherman.getRandom().setSeed(i * 10_007L);
            fisherman.finalizeSpawn(level, hard, MobSpawnType.COMMAND, new Drowned.ZombieGroupData(false, false));
            test.assertTrue(fisherman.getMaxHealth() == 20 && fisherman.getType().is(EntityTypeTags.UNDEAD)
                            && fisherman.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)
                            == normal.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)
                            && fisherman.getAttributeBaseValue(Attributes.ARMOR) == normal.getAttributeBaseValue(Attributes.ARMOR),
                    "Fisherman lost its fixed health or vanilla drowned attributes");
            test.assertTrue(fisherman.getMainHandItem().getItem() instanceof HarpoonItem,
                    "Fisherman spawned without a harpoon");
            var weapon = (HarpoonItem) fisherman.getMainHandItem().getItem();
            counts.merge(weapon.variant(), 1, Integer::sum);
            var restored = type.create(level);
            restored.load(fisherman.saveWithoutId(new CompoundTag()));
            restored.onAddedToLevel();
            test.assertTrue(restored.getMainHandItem().is(weapon), "The saved fisherman rerolled its harpoon");
        }
        test.assertTrue(counts.size() == 3 && counts.getOrDefault(HarpoonVariant.BAMBOO, 0) > 85
                        && counts.getOrDefault(HarpoonVariant.BAMBOO, 0) < 155
                        && counts.getOrDefault(HarpoonVariant.FLINT, 0) > 200
                        && counts.getOrDefault(HarpoonVariant.FLINT, 0) < 280
                        && counts.getOrDefault(HarpoonVariant.IRON, 0) > 85
                        && counts.getOrDefault(HarpoonVariant.IRON, 0) < 155,
                "Unexpected fisherman weapon distribution: " + counts);
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 120)
    public static void fishermanReplacesOnlyNaturalVanillaDrownedCandidates(GameTestHelper test) {
        var level = test.getLevel();
        var random = RandomSource.create(1795320691L);
        var type = ModEntityTypes.DROWNED_FISHERMAN.get();
        var sailor = ModEntityTypes.DROWNED_SAILOR.get();
        int fishermen = 0;
        int sailors = 0;
        for (int i = 0; i < 20_000; i++) {
            var selected = DrownedFisherman.selectWildDrownedVariant(EntityType.DROWNED, random);
            if (selected == type) {
                fishermen++;
            } else if (selected == sailor) {
                sailors++;
            } else {
                test.assertTrue(selected == EntityType.DROWNED, "Unexpected wild drowned variant: " + selected);
            }
        }
        test.assertTrue(fishermen >= 4_800 && fishermen <= 5_200 && sailors >= 880 && sailors <= 1_120
                        && DrownedFisherman.selectWildDrownedVariant(type, random) == type
                        && DrownedFisherman.selectWildDrownedVariant(EntityType.ZOMBIE, random) == EntityType.ZOMBIE,
                "Expected one 70/25/5 roll for vanilla drowned, fishermen and sailors: " + fishermen + "/" + sailors);

        var chunk = level.getChunk(35, 35);
        var center = chunk.getPos().getMiddleBlockPosition(38);
        var river = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.RIVER);
        for (var section : chunk.getSections()) {
            var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
            for (var pos : BlockPos.betweenClosed(0, 0, 0, 3, 3, 3)) {
                biomes.set(pos.getX(), pos.getY(), pos.getZ(), river);
            }
        }
        var min = center.offset(-8, -2, -8);
        var max = center.offset(7, 4, 7);
        for (var pos : BlockPos.betweenClosed(min, max)) {
            boolean wall = pos.getY() == min.getY() || pos.getY() == max.getY()
                    || pos.getX() == min.getX() || pos.getX() == max.getX()
                    || pos.getZ() == min.getZ() || pos.getZ() == max.getZ();
            level.setBlock(pos, (wall ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
        }
        test.runAfterDelay(45, () -> checkNaturalReplacement(test, center, chunk.getPos()));
    }

    private static void checkNaturalReplacement(GameTestHelper test, BlockPos center, ChunkPos chunkPos) {
        var level = test.getLevel();
        var chunk = level.getChunk(chunkPos.x, chunkPos.z);
        var type = ModEntityTypes.DROWNED_FISHERMAN.get();
        test.assertTrue(level.getMaxLocalRawBrightness(center) == 0
                        && level.getBiome(center).is(Biomes.RIVER),
                "Natural spawn fixture is not a dark river: sky=" + level.getBrightness(LightLayer.SKY, center));
        var observer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "FishermanSpawnTest"));
        observer.setPos(center.getX() + 42, center.getY(), center.getZ());
        var counts = new int[3];
        level.players().add(observer);
        try {
            for (int i = 0; i < 8_000 && (counts[0] == 0 || counts[1] == 0 || counts[2] == 0); i++) {
                NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, chunk, center,
                        (candidate, pos, unused) -> candidate == EntityType.DROWNED
                                && chunkPos.equals(new ChunkPos(pos)),
                        (mob, unused) -> {
                            test.assertTrue(mob.isAddedToLevel() && mob instanceof Drowned,
                                    "A candidate produced an incorrect or uncounted entity");
                            if (mob.getType() == ModEntityTypes.DROWNED_SAILOR.get()) {
                                test.assertTrue(!mob.isBaby() && !mob.isPassenger(), "A wild sailor must spawn as an adult");
                                counts[2]++;
                            } else {
                                test.assertTrue(mob.getType() == EntityType.DROWNED || mob.getType() == type,
                                        "A captain or unrelated entity entered the wild drowned pool");
                                counts[mob.getType() == type ? 1 : 0]++;
                            }
                            mob.discard();
                        });
            }
            test.assertTrue(counts[0] > 0 && counts[1] > 0 && counts[2] > 0,
                    "NaturalSpawner did not insert all three wild drowned types: " + java.util.Arrays.toString(counts));
            checkStructurePool(test, center, chunk);
        } finally {
            level.players().remove(observer);
        }
        test.succeed();
    }

    private static void checkStructurePool(GameTestHelper test, BlockPos center, LevelChunk chunk) {
        var level = test.getLevel();
        var override = new StructureSpawnOverride(StructureSpawnOverride.BoundingBoxType.PIECE,
                WeightedRandomList.create(new MobSpawnSettings.SpawnerData(EntityType.DROWNED, 1, 1, 1)));
        var hut = new SwampHutStructure(new Structure.StructureSettings(HolderSet.direct(level.getBiome(center)),
                Map.of(MobCategory.MONSTER, override), GenerationStep.Decoration.SURFACE_STRUCTURES,
                TerrainAdjustment.NONE));
        var piece = new SwampHutPiece(RandomSource.create(1), center.getX() - 3, center.getZ() - 3);
        piece.move(0, center.getY() - piece.getBoundingBox().minY(), 0);
        var start = new StructureStart(hut, chunk.getPos(), 0, new PiecesContainer(List.of(piece)));
        var oldStarts = new HashMap<>(chunk.getAllStarts());
        var oldReferences = new HashMap<>(chunk.getAllReferences());
        int[] spawns = {0};
        try {
            chunk.setStartForStructure(hut, start);
            chunk.addReferenceForStructure(hut, chunk.getPos().toLong());
            test.assertTrue(level.getChunkSource().getGenerator().getMobsAt(
                            level.getBiome(center), level.structureManager(), MobCategory.MONSTER, center) == override.spawns(),
                    "Expected the synthetic structure to override river spawns");
            for (int i = 0; i < 2_500 && spawns[0] < 32; i++) {
                NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, chunk, center,
                        (candidate, pos, unused) -> candidate == EntityType.DROWNED
                                && piece.getBoundingBox().isInside(pos),
                        (mob, unused) -> {
                            test.assertTrue(mob.getType() == EntityType.DROWNED,
                                    "A structure spawn was replaced with a wild drowned variant");
                            spawns[0]++;
                            mob.discard();
                        });
            }
        } finally {
            chunk.setAllStarts(oldStarts);
            chunk.setAllReferences(oldReferences);
        }
        test.assertTrue(spawns[0] >= 32, "The structure pool did not spawn enough drowned: " + spawns[0]);
    }

    @GameTest(template = "predator_waterway", batch = BATCH, timeoutTicks = 90)
    public static void fishermanThrowsOneMatchingHarpoonAtTheReleaseFrame(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 2, 13, 4, 6)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var fisherman = test.spawn(ModEntityTypes.DROWNED_FISHERMAN.get(), 2.5F, 2, 4.5F);
        fisherman.setNoGravity(true);
        fisherman.setPersistenceRequired();
        var target = test.spawn(EntityType.IRON_GOLEM, 9.5F, 2, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        var variant = ((HarpoonItem) fisherman.getMainHandItem().getItem()).variant();
        fisherman.setTarget(target);
        var probe = new ThrowProbe(fisherman);
        NeoForge.EVENT_BUS.register(probe);
        test.onEachTick(probe::samplePose);
        test.runAtTickTime(42, () -> {
            try {
                test.assertTrue(probe.projectileTicks.equals(List.of(3)) && probe.variants.equals(List.of(variant)),
                        "Expected one matching projectile at tick 3, got " + probe.projectileTicks);
                test.assertTrue(probe.soundTicks.equals(List.of(3)),
                        "Throw sound must play once at tick 3, got " + probe.soundTicks);
                test.assertTrue(probe.handMatchedRelease && probe.throwLength == 8 && !fisherman.isHarpoonReleased(),
                        "Hand must switch at release and be restored at the end of the 8-tick throw");
                test.assertTrue(fisherman.getMainHandItem().getCount() == 1, "Throwing changed the assigned equipment");
                test.succeed();
            } finally {
                NeoForge.EVENT_BUS.unregister(probe);
            }
        });
    }

    @GameTest(template = "predator_waterway", batch = BATCH, timeoutTicks = 90)
    public static void fishermanMeleeHitsWhenSwingStartsAndKeepsItsInterval(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 2, 13, 4, 6)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var fisherman = test.spawn(ModEntityTypes.DROWNED_FISHERMAN.get(), 5.5F, 2, 4.5F);
        fisherman.setNoGravity(true);
        var target = test.spawn(EntityType.IRON_GOLEM, 6.5F, 2, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        fisherman.setTarget(target);
        var position = target.position();
        var probe = new MeleeProbe(fisherman, target);
        NeoForge.EVENT_BUS.register(probe);
        test.onEachTick(() -> {
            target.setPos(position);
            target.setDeltaMovement(Vec3.ZERO);
        });
        test.runAtTickTime(62, () -> {
            try {
                test.assertTrue(probe.times.size() >= 2 && probe.allAtSwingStart, "Fisherman must deal damage at swing tick zero");
                for (int i = 1; i < probe.times.size(); i++) {
                    test.assertTrue(probe.times.get(i) - probe.times.get(i - 1) == 27,
                            "The melee hit-to-hit interval must remain 27 ticks: " + probe.times);
                }
                test.succeed();
            } finally {
                NeoForge.EVENT_BUS.unregister(probe);
                target.discard();
                fisherman.discard();
            }
        });
    }

    private static final class MeleeProbe {
        private final DrownedFisherman fisherman;
        private final LivingEntity target;
        private final List<Long> times = new ArrayList<>();
        private boolean allAtSwingStart = true;

        private MeleeProbe(DrownedFisherman fisherman, LivingEntity target) {
            this.fisherman = fisherman;
            this.target = target;
        }

        @SubscribeEvent
        public void record(LivingDamageEvent.Post event) {
            if (event.getEntity() == target && event.getSource().getDirectEntity() == fisherman && event.getNewDamage() > 0.0F) {
                times.add(fisherman.level().getGameTime());
                allAtSwingStart &= fisherman.animation(0, false) == Animation.MELEE
                        && fisherman.animationTicks(Animation.MELEE, 0) == 0.0F;
            }
        }
    }

    private static final class ThrowProbe {
        private final DrownedFisherman fisherman;
        private final List<Integer> projectileTicks = new ArrayList<>();
        private final List<HarpoonVariant> variants = new ArrayList<>();
        private final List<Integer> soundTicks = new ArrayList<>();
        private long throwStart = -1;
        private long throwLength = -1;
        private boolean handMatchedRelease = true;

        private ThrowProbe(DrownedFisherman fisherman) {
            this.fisherman = fisherman;
        }

        @SubscribeEvent
        public void onProjectile(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof HarpoonProjectile projectile && projectile.getOwner() == fisherman) {
                projectileTicks.add(releasePhaseTick());
                variants.add(projectile.variant());
            }
        }

        @SubscribeEvent
        public void onSound(PlayLevelSoundEvent.AtPosition event) {
            if (event.getLevel() == fisherman.level() && event.getPosition().distanceToSqr(fisherman.position()) < 0.01
                    && event.getSound() != null && event.getSound().value() == ModSoundEvents.HARPOON_THROW.get()) {
                soundTicks.add(releasePhaseTick());
                handMatchedRelease &= fisherman.isHarpoonReleased();
            }
        }

        private int releasePhaseTick() {
            return fisherman.animation(0.0F, false) == Animation.THROW
                    ? (int) fisherman.animationTicks(Animation.THROW, 0.0F) : -1;
        }

        private void samplePose() {
            int elapsed = releasePhaseTick();
            long now = fisherman.level().getGameTime();
            if (elapsed >= 0) {
                throwStart = now - elapsed;
                handMatchedRelease &= fisherman.isHarpoonReleased() == (elapsed >= 3);
            } else if (throwStart >= 0 && throwLength < 0) {
                throwLength = now - throwStart;
            }
        }
    }
}
