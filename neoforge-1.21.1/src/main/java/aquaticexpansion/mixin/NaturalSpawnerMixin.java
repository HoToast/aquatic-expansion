package aquaticexpansion.mixin;

import aquaticexpansion.config.WaterAmbientCapConfig;
import aquaticexpansion.entity.monster.DrownedFisherman;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModMobCategories;
import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.SchoolSpawnPositions;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
    private static final String POSITION_SPAWNER = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;"
            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;"
            + "Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V";

    @Unique
    private static final ThreadLocal<Boolean> aquaticExpansion$wildDrownedCandidate = new ThreadLocal<>();
    @Unique
    private static final String NEXT_FLOAT = "Lnet/minecraft/util/RandomSource;nextFloat()F";
    @Unique
    private static final String PICK_SPAWN = "Lnet/minecraft/world/level/NaturalSpawner;getRandomSpawnMobAt("
            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/StructureManager;"
            + "Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/entity/MobCategory;"
            + "Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Ljava/util/Optional;";

    @Shadow
    private static BlockPos getRandomPosWithin(Level level, LevelChunk chunk) {
        throw new AssertionError();
    }

    @Shadow
    private static Optional<MobSpawnSettings.SpawnerData> getRandomSpawnMobAt(ServerLevel level,
            StructureManager structures, ChunkGenerator generator, MobCategory category,
            RandomSource random, BlockPos pos) {
        throw new AssertionError();
    }

    @Inject(method = POSITION_SPAWNER, at = @At("HEAD"))
    private static void aquaticExpansion$beginSchoolScope(MobCategory category, ServerLevel level, ChunkAccess chunk,
            BlockPos origin, NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback afterSpawn,
            CallbackInfo callback) {
        if (category == MobCategory.WATER_AMBIENT) {
            SchoolSpawnPositions.begin();
        }
    }

    @Inject(method = POSITION_SPAWNER, at = @At("RETURN"))
    private static void aquaticExpansion$endSchoolScope(MobCategory category, ServerLevel level, ChunkAccess chunk,
            BlockPos origin, NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback afterSpawn,
            CallbackInfo callback) {
        if (category == MobCategory.WATER_AMBIENT) {
            SchoolSpawnPositions.current().end();
        }
    }

    // The first nextFloat initializes the attempt count at the start of each vanilla pack.
    @Inject(method = POSITION_SPAWNER, at = @At(value = "INVOKE", target = NEXT_FLOAT, ordinal = 0))
    private static void aquaticExpansion$clearSchoolPack(MobCategory category, ServerLevel level, ChunkAccess chunk,
            BlockPos origin, NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback afterSpawn,
            CallbackInfo callback) {
        if (category == MobCategory.WATER_AMBIENT) {
            SchoolSpawnPositions.current().resetPack();
        }
    }

    @Redirect(method = POSITION_SPAWNER, at = @At(value = "INVOKE", target = PICK_SPAWN))
    private static Optional<MobSpawnSettings.SpawnerData> aquaticExpansion$centerSchoolPack(ServerLevel level,
            StructureManager structures, ChunkGenerator generator, MobCategory category, RandomSource random, BlockPos pos) {
        var entry = getRandomSpawnMobAt(level, structures, generator, category, random, pos);
        if (category == MobCategory.WATER_AMBIENT && entry.isPresent()
                && SchoolSpawnPositions.appliesTo(entry.get().type)) {
            SchoolSpawnPositions.current().setCenter(pos, entry.get().type);
        }
        return entry;
    }

    // These two stores update the horizontal walk after each nextInt pair, before vanilla
    // builds the candidate BlockPos and derives the nearest-player and final spawn coordinates.
    @ModifyVariable(method = POSITION_SPAWNER, at = @At("STORE"), index = 13, slice = @Slice(
            from = @At(value = "INVOKE", target = NEXT_FLOAT, ordinal = 0),
            to = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;set(III)"
                    + "Lnet/minecraft/core/BlockPos$MutableBlockPos;")))
    private static int aquaticExpansion$schoolX(int vanillaX, MobCategory category, ServerLevel level) {
        return category == MobCategory.WATER_AMBIENT ? SchoolSpawnPositions.current().nextX(level, vanillaX) : vanillaX;
    }

    @ModifyVariable(method = POSITION_SPAWNER, at = @At("STORE"), index = 14, slice = @Slice(
            from = @At(value = "INVOKE", target = NEXT_FLOAT, ordinal = 0),
            to = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;set(III)"
                    + "Lnet/minecraft/core/BlockPos$MutableBlockPos;")))
    private static int aquaticExpansion$schoolZ(int vanillaZ, MobCategory category) {
        return category == MobCategory.WATER_AMBIENT ? SchoolSpawnPositions.current().currentZ(vanillaZ) : vanillaZ;
    }

    @Inject(method = "getRandomSpawnMobAt", at = @At("HEAD"), cancellable = true)
    private static void aquaticExpansion$preserveBenthicBiomeSuppression(ServerLevel level, StructureManager structures,
            ChunkGenerator generator, MobCategory category, RandomSource random, BlockPos pos,
            CallbackInfoReturnable<Optional<MobSpawnSettings.SpawnerData>> callback) {
        // These species used the vanilla WATER_AMBIENT exclusion in biomes tagged for reduced spawning.
        if (category == ModMobCategories.WATER_BENTHIC && level.getBiome(pos).is(BiomeTags.REDUCED_WATER_AMBIENT_SPAWNS)
                && random.nextFloat() < 0.98F) {
            callback.setReturnValue(Optional.empty());
        }
    }

    // NaturalSpawner picks one entry per pack. Members retain its Y and must still pass
    // vanilla's per-position pool membership, placement, collision and mob cap checks.
    @Inject(method = "getRandomSpawnMobAt", at = @At("RETURN"), cancellable = true)
    private static void aquaticExpansion$filterPelagicPack(ServerLevel level, StructureManager structures,
            ChunkGenerator generator, MobCategory category, RandomSource random, BlockPos pos,
            CallbackInfoReturnable<Optional<MobSpawnSettings.SpawnerData>> callback) {
        int y = pos.getY();
        if (y >= 33 || level.dimension() != Level.OVERWORLD
                || (category != MobCategory.WATER_AMBIENT && category != MobCategory.WATER_CREATURE)) {
            return;
        }
        var selected = callback.getReturnValue();
        if (selected.isEmpty() || !aquaticExpansion$isPelagicSpecies(selected.get().type)
                || !level.getBiome(pos).is(PelagicBiomes.PELAGIC_OCEAN)) {
            return;
        }
        if (y <= 16 || random.nextInt(5) != 0) {
            callback.setReturnValue(Optional.empty());
        }
    }

    @Unique
    private static boolean aquaticExpansion$isPelagicSpecies(EntityType<?> type) {
        return type == EntityType.COD || type == EntityType.DOLPHIN
                || type == ModEntityTypes.MACKEREL.get() || type == ModEntityTypes.SKIPJACK_TUNA.get()
                || type == ModEntityTypes.BARRACUDA.get() || type == ModEntityTypes.SAILFISH.get()
                || type == ModEntityTypes.TUNA.get()
                || type == ModEntityTypes.CUTTLEFISH.get() || type == ModEntityTypes.SHORTFIN_MAKO_SHARK.get()
                || type == ModEntityTypes.HAIRTAIL.get();
    }

    @Redirect(method = POSITION_SPAWNER,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;"
                    + "test(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/level/chunk/ChunkAccess;)Z"))
    private static boolean aquaticExpansion$checkSpawnCandidate(NaturalSpawner.SpawnPredicate predicate,
            EntityType<?> candidate, BlockPos position, ChunkAccess spawnChunk,
            MobCategory category, ServerLevel level, ChunkAccess chunk, BlockPos origin,
            NaturalSpawner.SpawnPredicate callerPredicate, NaturalSpawner.AfterSpawnCallback afterSpawn) {
        if (category == MobCategory.WATER_AMBIENT && SchoolSpawnPositions.appliesTo(candidate)
                && !SchoolSpawnPositions.current().canSpawnAt(level, position)) {
            return false;
        }
        if (!predicate.test(candidate, position, spawnChunk)) {
            return false;
        }
        if (candidate == EntityType.DROWNED) {
            var structures = level.structureManager();
            var biome = level.getBiome(position);
            // Vanilla returns the exact biome list unless a structure supplies its own pool.
            boolean biomePool = !NaturalSpawner.isInNetherFortressBounds(position, level, category, structures)
                    && level.getChunkSource().getGenerator().getMobsAt(biome, structures, category, position)
                    == biome.value().getMobSettings().getMobs(category);
            aquaticExpansion$wildDrownedCandidate.set(biomePool);
        }
        return true;
    }

    @ModifyArg(method = POSITION_SPAWNER,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;getMobForSpawn("
                    + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/EntityType;)"
                    + "Lnet/minecraft/world/entity/Mob;"), index = 1)
    private static EntityType<?> aquaticExpansion$selectDrownedVariant(ServerLevel level, EntityType<?> candidate) {
        if (candidate != EntityType.DROWNED) {
            return candidate;
        }
        // The position predicate immediately precedes construction for this candidate.
        boolean wildSpawn = Boolean.TRUE.equals(aquaticExpansion$wildDrownedCandidate.get());
        aquaticExpansion$wildDrownedCandidate.remove();
        return wildSpawn ? DrownedFisherman.selectWildDrownedVariant(candidate, level.getRandom()) : candidate;
    }

    @Redirect(method = "spawnForChunk", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;"
            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;"
            + "Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;"
            + "Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"))
    private static void aquaticExpansion$spawnCategory(MobCategory category, ServerLevel level, LevelChunk chunk,
            NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback afterSpawn,
            ServerLevel callerLevel, LevelChunk callerChunk, NaturalSpawner.SpawnState state,
            boolean spawnFriendlies, boolean spawnEnemies, boolean spawnPersistent) {
        double probability = WaterAmbientCapConfig.extraAttemptProbability();
        boolean benthic = category == ModMobCategories.WATER_BENTHIC;
        if (!benthic && (category != MobCategory.WATER_AMBIENT || probability <= 0)) {
            NaturalSpawner.spawnCategoryForChunk(category, level, chunk, predicate, afterSpawn);
            return;
        }

        var limits = (NaturalSpawnStateAccess) (Object) state;
        var profiler = level.getProfiler();
        // Recheck limits before each candidate, including placements displaced across a chunk border.
        NaturalSpawner.SpawnPredicate limited = (type, pos, spawnChunk) ->
                limits.aquaticExpansion$canSpawnForCategory(category, new ChunkPos(pos))
                        && predicate.test(type, pos, spawnChunk);
        BlockPos first = getRandomPosWithin(level, chunk);
        if (first.getY() >= level.getMinBuildHeight() + 1) {
            aquaticExpansion$spawnAt(category, level, chunk, first, limited, afterSpawn, profiler,
                    benthic ? "aquatic_expansion.water_benthic.attempt" : "aquatic_expansion.water_ambient.base_attempt",
                    benthic ? "aquatic_expansion.water_benthic.spawn" : "aquatic_expansion.water_ambient.base_spawn");
        }
        if (benthic || !limits.aquaticExpansion$canSpawnForCategory(category, chunk.getPos())
                || level.random.nextDouble() >= probability) {
            return;
        }
        for (int retry = 0; retry < 4; retry++) {
            BlockPos extra = getRandomPosWithin(level, chunk);
            if (extra.equals(first)) {
                continue;
            }
            if (extra.getY() >= level.getMinBuildHeight() + 1) {
                aquaticExpansion$spawnAt(category, level, chunk, extra, limited, afterSpawn, profiler,
                        "aquatic_expansion.water_ambient.extra_attempt", "aquatic_expansion.water_ambient.extra_spawn");
            }
            return;
        }
    }

    @Unique
    private static void aquaticExpansion$spawnAt(MobCategory category, ServerLevel level, LevelChunk chunk,
            BlockPos origin, NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback afterSpawn,
            ProfilerFiller profiler, String attemptCounter, String spawnCounter) {
        profiler.incrementCounter(attemptCounter);
        NaturalSpawner.spawnCategoryForPosition(category, level, chunk, origin, predicate, (mob, spawnChunk) -> {
            // NeoForge sets this flag on successful insertion, even before the chunk is visible to tracking.
            if (mob.isAddedToLevel() && !mob.isRemoved()) {
                afterSpawn.run(mob, spawnChunk);
                profiler.incrementCounter(spawnCounter);
            }
        });
    }
}
