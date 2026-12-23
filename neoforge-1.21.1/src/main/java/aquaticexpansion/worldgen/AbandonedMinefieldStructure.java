package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModStructures;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

public final class AbandonedMinefieldStructure extends Structure {
    public static final MapCodec<AbandonedMinefieldStructure> CODEC = simpleCodec(AbandonedMinefieldStructure::new);
    static final TagKey<Biome> HABITATS = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "has_structure/abandoned_minefield"));

    private AbandonedMinefieldStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        var generator = context.chunkGenerator();
        int firstWater = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState());
        int y = firstWater + AbandonedMinefieldPiece.MIN_CHAIN;
        if (firstWater <= context.heightAccessor().getMinBuildHeight() || y + 1 >= generator.getSeaLevel()
                || !context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y),
                        QuartPos.fromBlock(z), context.randomState().sampler()).is(HABITATS)) {
            return Optional.empty();
        }

        var random = context.random();
        int width = AbandonedMinefieldPiece.sampleSide(random);
        int depth = AbandonedMinefieldPiece.sampleSide(random);
        int left = x - width / 2;
        int near = z - depth / 2;
        var box = new BoundingBox(left, context.heightAccessor().getMinBuildHeight(), near,
                left + width - 1, generator.getSeaLevel() - 1, near + depth - 1);
        var piece = new AbandonedMinefieldPiece(box, chunk, random.nextLong(), AbandonedMinefieldPiece.sampleCount(random));
        return Optional.of(new GenerationStub(new BlockPos(x, y, z), builder -> builder.addPiece(piece)));
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                           RandomSource random, BoundingBox clip, ChunkPos chunk, PiecesContainer pieces) {
        var minefield = (AbandonedMinefieldPiece) pieces.pieces().get(0);
        // FEATURES can access and write the surrounding 3x3. One owner can validate the whole plan
        // together and commit it, even when an outer chunk is requested before the start chunk.
        if (minefield.owns(chunk) && !minefield.place(level, generator.getSeaLevel())
                && level instanceof WorldGenRegion) {
            level.getChunk(chunk.x, chunk.z).setStartForStructure(this, StructureStart.INVALID_START);
        }
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.ABANDONED_MINEFIELD.get();
    }
}
