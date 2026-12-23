package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModStructures;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

public final class ResearchStationStructure extends Structure {
    private static final MapCodec<List<ResourceLocation>> TEMPLATE_POOL = Codec.mapEither(
            ResourceLocation.CODEC.fieldOf("template"),
            ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf()).fieldOf("templates")
    ).xmap(choice -> choice.map(List::of, List::copyOf),
            pool -> pool.size() == 1 ? Either.left(pool.get(0)) : Either.right(pool));
    public static final MapCodec<ResearchStationStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(settingsCodec(instance), TEMPLATE_POOL.forGetter(structure -> structure.templatePool))
                    .apply(instance, ResearchStationStructure::new));
    private static final ResourceLocation SITE_RANDOM = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station_site");
    private static final ResourceLocation VARIANT_RANDOM = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station_variant");
    // All layouts use this footing and fit inside the planted ruin's envelope.
    private static final ResourceLocation ENVELOPE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/abandoned");
    private static final ResourceLocation INTACT = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "research_station/intact");
    private static final int VANILLA_DEEP_DIVISOR = 8;
    private static final int VANILLA_SHALLOW_DIVISOR = 512;
    private static final int MAX_MIDNIGHT_RELIEF = 8;
    private static final int MAX_SHALLOW_FOUNDATION_RECESS = 6;
    private final List<ResourceLocation> templatePool;

    private ResearchStationStructure(StructureSettings settings, List<ResourceLocation> templatePool) {
        super(settings);
        this.templatePool = templatePool;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var generator = context.chunkGenerator();
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        int sea = generator.getSeaLevel();
        var surface = biomeAt(context, x, sea - 1, z);
        // Vanilla chooses a weighted entry from the structure set. Both entries must
        // agree on the site, orientation, depth and biomes when vanilla tries a fallback.
        var sites = context.randomState().getOrCreateRandomFactory(SITE_RANDOM);
        var random = sites.at(x, 0, z);
        boolean midnight = PelagicBiomes.isLayer(surface);
        int allowedRecess = 0;
        Predicate<Holder<Biome>> footprintBiomes;
        if (midnight) {
            // Half of the structure set's 50% pass in the midnight zone. Keep the orientation draw at (x, 0, z).
            if (!sites.at(x, 1, z).nextBoolean()) return Optional.empty();
            footprintBiomes = biome -> biome.is(PelagicBiomes.MIDNIGHT_ZONE);
            if (!footprintBiomes.test(biomeAt(context, x, -1, z))) return Optional.empty();
        } else if (PelagicBiomes.isVanillaDeepOcean(surface)) {
            if (random.nextInt(VANILLA_DEEP_DIVISOR) != 0) return Optional.empty();
            footprintBiomes = PelagicBiomes::isVanillaDeepOcean;
        } else if (PelagicBiomes.isVanillaShallowOcean(surface)) {
            if (random.nextInt(VANILLA_SHALLOW_DIVISOR) != 0) return Optional.empty();
            // A rare shallow start can extend offshore into neighbouring vanilla deep water.
            footprintBiomes = PelagicBiomes::isVanillaOcean;
            allowedRecess = MAX_SHALLOW_FOUNDATION_RECESS;
        } else {
            return Optional.empty();
        }
        var rotation = Rotation.getRandom(random);
        var templates = context.structureTemplateManager();
        var envelope = templates.get(ENVELOPE).orElseThrow();
        var size = envelope.getSize();
        var offset = new BlockPos(size.getX() / 2, 0, size.getZ() / 2).rotate(rotation);
        var corner = new BlockPos(x - offset.getX(), 0, z - offset.getZ());
        var survey = ResearchStationPiece.footprint(envelope).survey();
        if (survey.isEmpty()) return Optional.empty();
        int maxSubmergedOrigin = (midnight ? Math.min(0, sea - 1) : sea - 1) - size.getY();
        int highestOrigin = Integer.MIN_VALUE, lowestBed = Integer.MAX_VALUE;
        for (var local : survey) {
            var at = corner.offset(local.rotate(rotation));
            int firstWater = generator.getBaseHeight(at.getX(), at.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(), context.randomState());
            highestOrigin = Math.max(highestOrigin, firstWater - local.getY());
            lowestBed = Math.min(lowestBed, firstWater - 1);
            if (highestOrigin > maxSubmergedOrigin + allowedRecess) return Optional.empty();
        }

        // The coarse survey can miss a narrow crest between two samples. Use the cached
        // terrain profile for the entire footing only after the normal site checks pass.
        if (midnight && context.biomeSource() instanceof PelagicBiomes.Source source
                && source.aquaticExpansion$region() != null) {
            var terrain = source.aquaticExpansion$region().terrain();
            int highestBed = Integer.MIN_VALUE;
            for (var local : ResearchStationPiece.footprint(envelope).columns()) {
                var at = corner.offset(local.rotate(rotation));
                int bed = terrain.column(at.getX(), at.getZ()).floor();
                highestBed = Math.max(highestBed, bed);
                lowestBed = Math.min(lowestBed, bed);
                if (highestBed - lowestBed > MAX_MIDNIGHT_RELIEF) return Optional.empty();
                highestOrigin = Math.max(highestOrigin, bed + 1 - local.getY());
                if (highestOrigin > maxSubmergedOrigin) return Optional.empty();
            }
        }
        var origin = corner.atY(Math.min(highestOrigin, maxSubmergedOrigin));
        // Only shallow sites may use the side of a slope. Both variants share the
        // same doorway, so use the intact doors even when placing a flooded ruin.
        if (highestOrigin > maxSubmergedOrigin && !hasOpenApproach(context, origin, rotation)) return Optional.empty();
        var bounds = envelope.getBoundingBox(ResearchStationPiece.settings(rotation), origin);
        if (lowestBed < context.heightAccessor().getMinBuildHeight() ||
                !PelagicBiomes.permitsSeafloorStructure(context, bounds, lowestBed, footprintBiomes)) return Optional.empty();
        var centerColumn = generator.getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        if (!centerColumn.getBlock(bounds.maxY() + 1).getFluidState().is(FluidTags.WATER)) return Optional.empty();
        // Choose the layout once per start, independently of the site's orientation.
        var variantRandom = context.randomState().getOrCreateRandomFactory(VARIANT_RANDOM).at(x, 0, z);
        var template = Util.getRandom(templatePool, variantRandom);
        return Optional.of(new GenerationStub(new BlockPos(x, origin.getY() + 1, z),
                pieces -> pieces.addPiece(new ResearchStationPiece(templates, template, rotation, origin))));
    }

    private static boolean hasOpenApproach(GenerationContext context, BlockPos origin, Rotation rotation) {
        var generator = context.chunkGenerator();
        var layout = context.structureTemplateManager().get(INTACT).orElseThrow();
        var doors = layout.filterBlocks(origin, ResearchStationPiece.settings(rotation), Blocks.SPRUCE_DOOR);
        boolean foundEntrance = false;
        for (var door : doors) {
            if (door.state().getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
            foundEntrance = true;
            var outward = door.state().getValue(DoorBlock.FACING).getOpposite();
            for (int distance = 1; distance <= 2; distance++) {
                var approach = door.pos().relative(outward, distance);
                var column = generator.getBaseColumn(approach.getX(), approach.getZ(), context.heightAccessor(), context.randomState());
                for (int y = approach.getY(); y < generator.getSeaLevel() - 1; y++) {
                    if (!column.getBlock(y).getFluidState().is(FluidTags.WATER)) return false;
                }
            }
        }
        return foundEntrance;
    }

    private static Holder<Biome> biomeAt(GenerationContext context, int x, int y, int z) {
        return context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y),
                QuartPos.fromBlock(z), context.randomState().sampler());
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.RESEARCH_STATION.get();
    }
}
