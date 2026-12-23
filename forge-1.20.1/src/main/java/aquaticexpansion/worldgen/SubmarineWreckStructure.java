package aquaticexpansion.worldgen;

import aquaticexpansion.mixin.StructureTemplateAccess;
import aquaticexpansion.registry.ModStructures;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class SubmarineWreckStructure extends Structure {
    public static final Codec<SubmarineWreckStructure> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(settingsCodec(instance), ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf())
                    .fieldOf("templates").forGetter(s -> s.templates)).apply(instance, SubmarineWreckStructure::new));
    private static final Holder<StructureProcessorList> OUTFITTING =
            Holder.direct(new StructureProcessorList(List.of(SubmarineOutfitting.INSTANCE)));
    private static final int MAX_RELIEF = 6, MAX_BURIAL = 2, MAX_GAP = 3;
    private static final LoadingCache<StructureTemplate, Hull> HULLS =
            CacheBuilder.newBuilder().weakKeys().build(CacheLoader.from(Hull::read));
    private final List<ResourceLocation> templates;

    private SubmarineWreckStructure(StructureSettings settings, List<ResourceLocation> templates) {
        super(settings);
        this.templates = List.copyOf(templates);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        return survey(context).filter(site -> !WreckClearance.intersects(context, site.bounds))
                .map(site -> site.start(context));
    }

    record Site(ResourceLocation id, Rotation rotation, BlockPos origin, BoundingBox bounds) {
        GenerationStub start(GenerationContext context) {
            var manager = context.structureTemplateManager();
            var element = StructurePoolElement.single(id.toString(), OUTFITTING).apply(StructureTemplatePool.Projection.RIGID);
            return new GenerationStub(context.chunkPos().getMiddleBlockPosition(origin.getY()), pieces -> pieces.addPiece(
                    new PoolElementStructurePiece(manager, element, origin, 0, rotation, bounds)));
        }
    }

    Optional<Site> survey(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        int sea = context.chunkGenerator().getSeaLevel();
        var surface = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(sea - 1),
                QuartPos.fromBlock(z), context.randomState().sampler());
        boolean midnight = surface.is(PelagicBiomes.PELAGIC_OCEAN);
        if (!midnight && !PelagicBiomes.isVanillaDeepOcean(surface)) return Optional.empty();

        // One draw per candidate. Never re-roll the variant on a difficult seabed.
        var id = Util.getRandom(templates, context.random());
        var rotation = Rotation.getRandom(context.random());
        var manager = context.structureTemplateManager();
        var template = manager.get(id).orElse(null);
        if (template == null) return Optional.empty();
        var size = template.getSize();
        var corner = new BlockPos(x, 0, z).subtract(new BlockPos(size.getX() / 2, 0, size.getZ() / 2).rotate(rotation));
        var fit = fit(context, HULLS.getUnchecked(template), corner, rotation, midnight);
        if (fit == null) return Optional.empty();
        var origin = corner.atY(fit.y);
        var bounds = template.getBoundingBox(new StructurePlaceSettings().setRotation(rotation), origin);
        if (bounds.maxY() + 1 >= sea || (midnight && bounds.maxY() >= 0)) return Optional.empty();
        if (!PelagicBiomes.permitsSeafloorStructure(context, bounds, fit.low,
                biome -> midnight ? biome.is(PelagicBiomes.MIDNIGHT_ZONE) : PelagicBiomes.isVanillaDeepOcean(biome))) {
            return Optional.empty();
        }
        var water = context.chunkGenerator().getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        if (!water.getBlock(bounds.maxY() + 1).getFluidState().is(FluidTags.WATER)) return Optional.empty();
        return Optional.of(new Site(id, rotation, origin, bounds));
    }

    private record Fit(int y, int low) {}

    private static Fit fit(GenerationContext context, Hull hull, BlockPos origin, Rotation rotation, boolean midnight) {
        PelagicTerrain terrain = null;
        if (midnight && context.biomeSource() instanceof PelagicBiomes.Source source
                && source.aquaticExpansion$region() != null) terrain = source.aquaticExpansion$region().terrain();
        var probes = terrain == null ? hull.samples : hull.columns;
        int[] seats = new int[probes.size()];
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, minOrigin = context.heightAccessor().getMinBuildHeight();
        for (int i = 0; i < probes.size(); i++) {
            BlockPos local = probes.get(i);
            var at = origin.offset(local.rotate(rotation));
            int bed;
            if (terrain != null) {
                var column = terrain.column(at.getX(), at.getZ());
                bed = column.floor();
                if (terrain.landforms.surface(at.getX(), at.getZ(), column, 0) == Blocks.MAGMA_BLOCK) return null;
            } else {
                bed = context.chunkGenerator().getBaseHeight(at.getX(), at.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
                        context.heightAccessor(), context.randomState()) - 1;
            }
            if (bed <= context.heightAccessor().getMinBuildHeight()) return null;
            seats[i] = bed + 1 - local.getY();
            minOrigin = Math.max(minOrigin, seats[i] - MAX_BURIAL);
            if (local.getY() <= 1) {
                low = Math.min(low, bed);
                high = Math.max(high, bed);
                if (high - low > MAX_RELIEF) return null;
            }
        }
        // Prefer one block of burial on level ground. Each half independently needs
        // real contact, including the offset stern of the severed templates.
        minOrigin = Math.max(minOrigin, (low + high) >> 1);
        int[] total = new int[2], contact = new int[2], gap = new int[2], clearance = new int[2];
        for (int i = 0; i < probes.size(); i++) {
            var local = probes.get(i);
            if (local.getY() > 1) continue;
            int side = local.getZ() < hull.split ? 0 : 1;
            total[side]++;
            clearance[side] = Math.max(clearance[side], minOrigin - seats[i]);
            if (seats[i] >= minOrigin) contact[side]++;
            if (minOrigin - seats[i] > MAX_GAP) gap[side]++;
        }
        for (int i = 0; i < 2; i++) {
            if (contact[i] == 0 || gap[i] * 10 > total[i]) return null;
        }
        // A 3x3 cell's lowest keel block can mask a drop under the adjacent raised ribs.
        // Refine only marginal halves. Midnight already used every hull column.
        if (terrain == null && (clearance[0] >= MAX_GAP - 1 || clearance[1] >= MAX_GAP - 1)) {
            // Base heights precede carvers and surface changes. Reserve two blocks on sloping sites
            // only when a whole patch of raised ribs would otherwise be left exposed.
            int[] exact = new int[2], exposed = new int[2];
            for (var local : hull.columns) {
                if (local.getY() > 1) continue;
                int side = local.getZ() < hull.split ? 0 : 1;
                if (clearance[side] < MAX_GAP - 1) continue;
                var at = origin.offset(local.rotate(rotation));
                int bed = context.chunkGenerator().getBaseHeight(at.getX(), at.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
                        context.heightAccessor(), context.randomState()) - 1;
                low = Math.min(low, bed);
                high = Math.max(high, bed);
                if (high - low > MAX_RELIEF || bed + 1 - local.getY() - minOrigin > MAX_BURIAL) return null;
                exact[side]++;
                if (minOrigin + local.getY() - bed - 1 > MAX_GAP - 2) exposed[side]++;
            }
            if (exposed[0] * 10 > exact[0] || exposed[1] * 10 > exact[1]) return null;
        }
        return new Fit(minOrigin, low);
    }

    private record Hull(List<BlockPos> columns, List<BlockPos> samples, int split) {
        static Hull read(StructureTemplate template) {
            var size = template.getSize();
            int[] floor = new int[size.getX() * size.getZ()];
            Arrays.fill(floor, Integer.MAX_VALUE);
            for (var block : ((StructureTemplateAccess) template).aquaticExpansion$getPalettes().get(0).blocks()) {
                if (!block.state().blocksMotion()) continue;
                var p = block.pos();
                int index = p.getZ() * size.getX() + p.getX();
                floor[index] = Math.min(floor[index], p.getY());
            }
            var columns = new ArrayList<BlockPos>();
            // Keep the keel and the outer shell separate even when they share a 3x3 sample cell.
            var samples = new LinkedHashMap<Integer, BlockPos>();
            for (int i = 0; i < floor.length; i++) {
                if (floor[i] == Integer.MAX_VALUE) continue;
                var p = new BlockPos(i % size.getX(), floor[i], i / size.getX());
                columns.add(p);
                int cell = (p.getZ() / 3 * size.getX() + p.getX() / 3) * 2 + (p.getY() <= 1 ? 0 : 1);
                samples.merge(cell, p, (a, b) -> a.getY() <= b.getY() ? a : b);
            }
            return new Hull(List.copyOf(columns), List.copyOf(samples.values()), size.getZ() / 2);
        }
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.SUBMARINE_WRECK.get();
    }
}
