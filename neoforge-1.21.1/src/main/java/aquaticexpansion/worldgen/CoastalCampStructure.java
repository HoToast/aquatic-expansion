package aquaticexpansion.worldgen;

import aquaticexpansion.registry.ModStructures;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

public final class CoastalCampStructure extends Structure {
    public static final MapCodec<CoastalCampStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(settingsCodec(instance), StructureTemplatePool.CODEC.fieldOf("start_pool")
                    .forGetter(camp -> camp.startPool)).apply(instance, CoastalCampStructure::new));
    private static final int COAST_RADIUS = 128;
    private static final int PROBE_SPACING = 16;
    private static final List<BlockPos> COAST_PROBES = coastProbes();
    private static final int HALF_FOOTPRINT = 11; // All templates are 23 x 23.
    static final int MAX_GRADE = 3;
    private static final int MAX_RELIEF = 5;
    private final Holder<StructureTemplatePool> startPool;

    private CoastalCampStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool) {
        super(settings);
        this.startPool = startPool;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // Vanilla chooses the rotation and returns the rotated first piece's horizontal centre.
        var origin = new BlockPos(context.chunkPos().getMinBlockX(), 0, context.chunkPos().getMinBlockZ());
        return JigsawPlacement.addPieces(context, startPool, Optional.empty(), 1, origin, false,
                Optional.of(Heightmap.Types.WORLD_SURFACE_WG), 32, PoolAliasLookup.EMPTY, DimensionPadding.ZERO, LiquidSettings.APPLY_WATERLOGGING).filter(stub -> {
            var center = stub.position();
            var sampler = context.randomState().sampler();
            var biomes = new BiomeManager((x, y, z) -> context.biomeSource().getNoiseBiome(x, y, z, sampler),
                    BiomeManager.obfuscateSeed(context.seed()));
            return biomes().contains(biomes.getBiome(center))
                    && hasCoast(context, center, biomes) && hasDryFootprint(context, center);
        });
    }

    private static List<BlockPos> coastProbes() {
        var offsets = new ArrayList<BlockPos>();
        // Concentric rings include the cardinal points at exactly 128. Truncating towards
        // zero keeps even the diagonal samples inside the Euclidean distance limit.
        for (int r = PROBE_SPACING; r <= COAST_RADIUS; r += PROBE_SPACING) {
            int count = 8 * (r / PROBE_SPACING);
            for (int i = 0; i < count; i++) {
                double angle = 2 * Math.PI * i / count;
                offsets.add(new BlockPos((int) (r * Math.cos(angle)), 0, (int) (r * Math.sin(angle))));
            }
        }
        return List.copyOf(offsets);
    }

    private static boolean hasCoast(GenerationContext context, BlockPos center, BiomeManager biomes) {
        var generator = context.chunkGenerator();
        int waterY = generator.getSeaLevel() - 1;
        var origin = center.atY(waterY);
        for (var offset : COAST_PROBES) {
            var pos = origin.offset(offset);
            var biome = biomes.getBiome(pos);
            if (!biome.is(BiomeTags.IS_OCEAN) && !biome.is(PelagicBiomes.PELAGIC_OCEAN)) continue;
            if (surfaceY(context, pos.getX(), pos.getZ()) != waterY) continue;
            var column = generator.getBaseColumn(pos.getX(), pos.getZ(), context.heightAccessor(), context.randomState());
            var top = column.getBlock(waterY);
            if (top.getFluidState().is(FluidTags.WATER)
                    || (top.is(BlockTags.ICE) && column.getBlock(waterY - 1).getFluidState().is(FluidTags.WATER))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasDryFootprint(GenerationContext context, BlockPos center) {
        for (int dx = -HALF_FOOTPRINT; dx <= HALF_FOOTPRINT; dx += HALF_FOOTPRINT) {
            for (int dz = -HALF_FOOTPRINT; dz <= HALF_FOOTPRINT; dz += HALF_FOOTPRINT) {
                if (!fitsGrade(context, center, dx, dz)) return false;
            }
        }
        int low = center.getY() - 1, high = low;
        for (int dx = -HALF_FOOTPRINT; dx <= HALF_FOOTPRINT; dx++) {
            for (int dz = -HALF_FOOTPRINT; dz <= HALF_FOOTPRINT; dz++) {
                int x = center.getX() + dx, z = center.getZ() + dz;
                int surface = surfaceY(context, x, z);
                if (Math.abs(surface - (center.getY() - 1)) > MAX_GRADE
                        || !isDrySurface(context, x, z, surface)) return false;
                low = Math.min(low, surface);
                high = Math.max(high, surface);
                if (high - low > MAX_RELIEF) return false;
            }
        }
        return true;
    }

    private static boolean fitsGrade(GenerationContext context, BlockPos center, int dx, int dz) {
        int x = center.getX() + dx, z = center.getZ() + dz;
        int surface = surfaceY(context, x, z);
        return Math.abs(surface - (center.getY() - 1)) <= MAX_GRADE && isDrySurface(context, x, z, surface);
    }

    private static boolean isDrySurface(GenerationContext context, int x, int z, int surface) {
        var generator = context.chunkGenerator();
        if (generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState()) != surface + 1) return false;
        if (surface > generator.getSeaLevel()) return true;
        var top = generator.getBaseColumn(x, z, context.heightAccessor(), context.randomState()).getBlock(surface);
        return top.blocksMotion() && top.getFluidState().isEmpty() && !top.is(BlockTags.ICE);
    }

    private static int surfaceY(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState()) - 1;
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.COASTAL_CAMP.get();
    }
}
