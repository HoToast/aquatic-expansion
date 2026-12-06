package aquaticexpansion.worldgen;

import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import aquaticexpansion.registry.ModStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;

public final class WhaleFallStructure extends Structure {
    public static final MapCodec<WhaleFallStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(settingsCodec(instance), ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf())
                    .fieldOf("templates").forGetter(s -> s.templates)).apply(instance, WhaleFallStructure::new));
    private final List<ResourceLocation> templates;
    private static final Holder<StructureProcessorList> SEATING =
            Holder.direct(new StructureProcessorList(List.of(WhaleFallSeating.INSTANCE)));

    private WhaleFallStructure(StructureSettings settings, List<ResourceLocation> templates) {
        super(settings);
        this.templates = List.copyOf(templates);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        if (!context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(-8),
                QuartPos.fromBlock(z), context.randomState().sampler()).is(PelagicBiomes.MIDNIGHT_ZONE)) return Optional.empty();

        var id = Util.getRandom(templates, context.random());
        var rotation = Rotation.getRandom(context.random());
        var manager = context.structureTemplateManager();
        var template = manager.get(id).orElseThrow();
        var settings = new StructurePlaceSettings().setRotation(rotation);
        var size = template.getSize();
        var offset = new BlockPos(size.getX() / 2, 0, size.getZ() / 2).rotate(rotation);
        var corner = new BlockPos(x, 0, z).subtract(offset);
        var generator = context.chunkGenerator();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        // Use the occupied footprint, including detached jaw and tail bones. On a one-block
        // step the low bones rest on the floor and the high-side bases sit flush with sediment.
        var columns = template.filterBlocks(corner, settings, Blocks.BONE_BLOCK).stream()
                .map(b -> b.pos().atY(0)).distinct().toList();
        if (columns.isEmpty()) return Optional.empty();
        for (var column : columns) {
            int firstWater = generator.getBaseHeight(column.getX(), column.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(), context.randomState());
            low = Math.min(low, firstWater);
            high = Math.max(high, firstWater);
            if (low <= context.heightAccessor().getMinBuildHeight() || high + size.getY() > 0 || high - low > 1)
                return Optional.empty();
        }
        var origin = corner.atY(low);
        var bounds = template.getBoundingBox(settings, origin);
        if (!PelagicBiomes.permitsSeafloorStructure(context, bounds, low - 1,
                biome -> biome.is(PelagicBiomes.MIDNIGHT_ZONE))) return Optional.empty();
        var water = generator.getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        if (!water.getBlock(bounds.maxY() + 1).getFluidState().is(FluidTags.WATER)) return Optional.empty();
        var element = StructurePoolElement.single(id.toString(), SEATING).apply(StructureTemplatePool.Projection.RIGID);
        return Optional.of(new GenerationStub(new BlockPos(x, low, z), pieces -> pieces.addPiece(
                new PoolElementStructurePiece(manager, element, origin, 0, rotation, bounds, LiquidSettings.APPLY_WATERLOGGING))));
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.WHALE_FALL.get();
    }
}
