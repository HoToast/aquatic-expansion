package aquaticexpansion.world;

import net.minecraft.world.item.ItemStack;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.level.storage.loot.LootTable;

import net.minecraft.resources.ResourceKey;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mixin.TemplateStructurePieceAccess;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces.ShipwreckPiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class ShipwreckWeaponChests {
    static final ResourceKey<LootTable> LOOT_TABLE = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "chests/shipwreck_weapon"));
    private static final long CHEST_SALT = 0xE7844A716589B609L;
    private static final long LOOT_SALT = 0xD250DF468D8B5077L;
    private static final long BEACH_SALT = 0x8F8CF9027BACBAF9L;
    private static final int GENERATION_CHANCE_PERCENT = 67;

    // The template origin and pivot come from the vanilla piece. A sideways
    // site sits directly on the upper face of a horizontal mast log.
    private static final Map<String, Site> SITES = Map.ofEntries(
            Map.entry("minecraft:shipwreck/with_mast", Site.deck(2, 6, 7, Direction.NORTH)),
            Map.entry("minecraft:shipwreck/with_mast_degraded", Site.deck(2, 6, 7, Direction.NORTH)),
            Map.entry("minecraft:shipwreck/rightsideup_full", Site.deck(2, 5, 17, Direction.SOUTH)),
            Map.entry("minecraft:shipwreck/rightsideup_full_degraded", Site.deck(6, 5, 17, Direction.SOUTH)),
            Map.entry("minecraft:shipwreck/rightsideup_fronthalf", Site.deck(2, 5, 8, Direction.SOUTH)),
            Map.entry("minecraft:shipwreck/rightsideup_fronthalf_degraded", Site.deck(1, 5, 12, Direction.EAST)),
            Map.entry("minecraft:shipwreck/rightsideup_backhalf", Site.deck(2, 5, 5, Direction.SOUTH)),
            Map.entry("minecraft:shipwreck/rightsideup_backhalf_degraded", Site.deck(6, 5, 5, Direction.SOUTH)),
            Map.entry("minecraft:shipwreck/sideways_full", Site.mast(3, 5, 16)),
            Map.entry("minecraft:shipwreck/sideways_full_degraded", Site.mast(3, 5, 16)),
            Map.entry("minecraft:shipwreck/sideways_fronthalf", Site.mast(3, 5, 11)),
            Map.entry("minecraft:shipwreck/sideways_fronthalf_degraded", Site.mast(3, 5, 11)),
            Map.entry("minecraft:shipwreck/sideways_backhalf", Site.mast(3, 5, 5)),
            Map.entry("minecraft:shipwreck/sideways_backhalf_degraded", Site.mast(3, 5, 5)));

    private ShipwreckWeaponChests() {
    }

    public static void place(WorldGenRegion region, StructureStart start, BoundingBox chunkBounds, ChunkPos chunk) {
        if (!chunk.equals(region.getCenter()) || start.getPieces().size() != 1
                || !(start.getPieces().get(0) instanceof ShipwreckPiece piece)) {
            return;
        }
        var registry = region.registryAccess().registryOrThrow(Registries.STRUCTURE);
        boolean beached = start.getStructure() == registry.get(BuiltinStructures.SHIPWRECK_BEACHED);
        if (beached || start.getStructure() == registry.get(BuiltinStructures.SHIPWRECK)) {
            placeInDecorationChunk(region, piece, start.getChunkPos(), beached, chunkBounds, chunk);
        }
    }

    static Site site(String templateName) {
        return SITES.get(templateName);
    }

    static boolean rollsChest(long worldSeed, ChunkPos startChunk, boolean beached) {
        return RandomSource.create(shipSeed(worldSeed, startChunk, beached)).nextInt(100) < GENERATION_CHANCE_PERCENT;
    }

    static boolean placeInDecorationChunk(WorldGenLevel level, ShipwreckPiece piece, ChunkPos startChunk,
            boolean beached, BoundingBox chunkBounds, ChunkPos chunk) {
        Site candidate = site(((TemplateStructurePieceAccess) piece).aquaticExpansion$getTemplateName());
        if (candidate == null) {
            return false;
        }

        var settings = piece.placeSettings();
        BlockPos origin = piece.templatePosition();
        BlockPos pos = StructureTemplate.calculateRelativePosition(settings, candidate.position()).offset(origin);
        // Only the owning chunk can check or write the site.
        if (!chunk.equals(new ChunkPos(pos)) || !chunkBounds.isInside(pos)
                || !piece.template().getBoundingBox(settings, origin).isInside(pos)
                || level.isOutsideBuildHeight(pos.below()) || level.isOutsideBuildHeight(pos.above())) {
            return false;
        }

        BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.SINGLE)
                .setValue(ChestBlock.FACING, candidate.facing()).mirror(settings.getMirror()).rotate(settings.getRotation());
        BlockPos approach = pos.relative(chest.getValue(ChestBlock.FACING));
        if (!chunk.equals(new ChunkPos(approach)) || !chunkBounds.isInside(approach)) {
            return false;
        }
        BlockState existing = level.getBlockState(pos);
        BlockState support = level.getBlockState(pos.below());
        if (!isOpen(existing) || !isOpen(level.getBlockState(pos.above()))
                || !isOpen(level.getBlockState(approach)) || !isOpen(level.getBlockState(approach.above()))
                || !candidate.matchesSupport(support) || !support.isFaceSturdy(level, pos.below(), Direction.UP)) {
            return false;
        }
        // The template is available on both sides of the boundary even when
        // the neighboring chunk has not decorated its portion of the wreck.
        var templateSettings = settings.copy().setBoundingBox(null);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = pos.relative(side);
            boolean otherChest = chunk.equals(new ChunkPos(neighbor)) && chunkBounds.isInside(neighbor)
                    ? level.getBlockState(neighbor).getBlock() instanceof ChestBlock
                    : piece.template().filterBlocks(origin, templateSettings, Blocks.CHEST).stream()
                            .anyMatch(entry -> entry.pos().equals(neighbor));
            if (otherChest) {
                return false;
            }
        }
        if (!rollsChest(level.getSeed(), startChunk, beached)
                || !level.setBlock(pos, chest.setValue(ChestBlock.WATERLOGGED, existing.is(Blocks.WATER)),
                        Block.UPDATE_CLIENTS)
                || !(level.getBlockEntity(pos) instanceof ChestBlockEntity container)) {
            return false;
        }
        ItemStack namedChest = new ItemStack(Blocks.CHEST);
        namedChest.set(DataComponents.CUSTOM_NAME, Component.translatable("container.aquatic_expansion.shipwreck_weapon"));
        container.applyComponentsFromItemStack(namedChest);
        container.setLootTable(LOOT_TABLE, RandomSupport.mixStafford13(shipSeed(level.getSeed(), startChunk, beached)
                ^ LOOT_SALT));
        container.setChanged();
        return true;
    }

    private static boolean isOpen(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER);
    }

    private static long shipSeed(long worldSeed, ChunkPos startChunk, boolean beached) {
        return RandomSupport.mixStafford13(worldSeed ^ RandomSupport.mixStafford13(startChunk.toLong())
                ^ CHEST_SALT ^ (beached ? BEACH_SALT : 0L));
    }

    record Site(BlockPos position, Direction facing, boolean onMast) {
        static Site deck(int x, int y, int z, Direction facing) {
            return new Site(new BlockPos(x, y, z), facing, false);
        }

        static Site mast(int x, int y, int z) {
            return new Site(new BlockPos(x, y, z), Direction.WEST, true);
        }

        boolean matchesSupport(BlockState support) {
            return onMast ? support.is(BlockTags.LOGS) && support.hasProperty(RotatedPillarBlock.AXIS)
                    && support.getValue(RotatedPillarBlock.AXIS).isHorizontal() : support.is(BlockTags.PLANKS);
        }
    }
}
