package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModStructures;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

public final class AtlantisStructure extends Structure {
    public static final MapCodec<AtlantisStructure> CODEC = simpleCodec(AtlantisStructure::new);
    private static final ResourceLocation LAYOUT = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "atlantis_layout");
    private record Site(long chunk, long seed, int bottom, int height, ChunkGenerator generator, AtlantisCatalog catalog) {}
    // Vanilla's locate check asks for a generation point before the chunk creates its start.
    // Retain only recent pure plans and re-key on data reload, dimension generator or retrogen depth.
    private final LoadingCache<RandomState, Cache<Site, Optional<AtlantisPlanner.Plan>>> recent =
            CacheBuilder.newBuilder().weakKeys().maximumSize(4).build(CacheLoader.from(
                    ignored -> CacheBuilder.newBuilder().maximumSize(128).build()));

    private AtlantisStructure(StructureSettings settings) { super(settings); }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var catalog = AtlantisCatalog.current();
        var heights = context.heightAccessor();
        var site = new Site(context.chunkPos().toLong(), context.seed(), heights.getMinBuildHeight(), heights.getHeight(),
                context.chunkGenerator(), catalog);
        var planAtSite = recent.getUnchecked(context.randomState()).asMap().computeIfAbsent(site,
                ignored -> plan(context, catalog, null, 0));
        return planAtSite.map(plan -> {
            var plaza = plan.lots().get(0);
            var center = new BlockPos(context.chunkPos().getMiddleBlockX(), plaza.origin().getY() + 1,
                    context.chunkPos().getMiddleBlockZ());
            return new GenerationStub(center, builder -> {
                for (var lot : plan.lots()) builder.addPiece(new AtlantisPiece(context.structureTemplateManager(),
                        lot, lot == plaza ? plan : null, catalog.loot, context.seed()));
            });
        });
    }

    // Package-local override used by the isolated development server, never by random-spread generation.
    static Optional<AtlantisPlanner.Plan> plan(GenerationContext context, AtlantisPlanner.Scale requested, int testBudget) {
        return plan(context, AtlantisCatalog.current(), requested, testBudget);
    }

    private static Optional<AtlantisPlanner.Plan> plan(GenerationContext context, AtlantisCatalog catalog,
                                                      AtlantisPlanner.Scale requested, int testBudget) {
        var survey = new AtlantisSeabed(context);
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        if (!survey.surfaceBiome(x, z)) return Optional.empty();
        int bed = survey.bed(x, z);
        if (bed < context.heightAccessor().getMinBuildHeight() || bed >= survey.sea - 3) return Optional.empty();
        var random = context.randomState().getOrCreateRandomFactory(LAYOUT).at(x, 0, z);
        var roll = AtlantisPlanner.Scale.draw(random);
        int draw = random.nextIntBetweenInclusive(roll.minBudget, roll.maxBudget);
        var scale = requested == null ? roll : requested;
        int budget = requested == null ? draw : testBudget;
        if (budget < scale.minBudget || budget > scale.maxBudget) throw new IllegalArgumentException("Budget " + budget);
        survey.scale(scale);
        var plan = new AtlantisPlanner(catalog, survey, random, new BlockPos(x, bed, z), scale, budget).plan();
        if (plan == null) return Optional.empty();
        // Validate resource-pack geometry before committing ANY pieces, including compulsory landmarks.
        var manager = context.structureTemplateManager();
        for (var lot : plan.lots()) {
            var module = lot.module();
            var template = manager.get(module.id());
            if (template.isEmpty() || !template.get().getSize().equals(module.size())) return Optional.empty();
        }
        return Optional.of(plan);
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                           BoundingBox clip, ChunkPos chunk, PiecesContainer pieces) {
        if (level instanceof WorldGenRegion region && region.getCenter().equals(chunk)) {
            AtlantisGuards.place(region, clip, chunk, pieces, region.getSeed());
        }
    }

    @Override
    public StructureType<?> type() { return ModStructures.SUNKEN_POLIS.get(); }
}
