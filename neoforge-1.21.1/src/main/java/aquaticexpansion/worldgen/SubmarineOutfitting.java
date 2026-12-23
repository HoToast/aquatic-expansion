package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Applied only when placing a wreck piece. Manual template previews keep their empty chests. */
public final class SubmarineOutfitting extends StructureProcessor {
    public static final SubmarineOutfitting INSTANCE = new SubmarineOutfitting();

    private static final ResourceLocation REFINERY = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "oil_refinery");
    private static final ResourceLocation COMPRESSOR = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "air_compressor");

    private SubmarineOutfitting() {}

    @Override
    public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot,
            StructureBlockInfo local, StructureBlockInfo block, StructurePlaceSettings settings) {
        var clip = settings.getBoundingBox();
        if (clip != null && !clip.isInside(block.pos())) return null;
        var state = block.state();
        if (state.is(Blocks.CHEST)) {
            // Rolled layouts retain the original longitudinal stations. Use template coordinates.
            String role = switch (local.pos().getZ()) {
                case 16, 20, 21 -> "technology";
                case 7, 8 -> "food";
                default -> "supplies";
            };
            var tag = block.nbt() == null ? new CompoundTag() : block.nbt().copy();
            tag.remove("Items");
            tag.putString("LootTable", AquaticExpansion.MOD_ID + ":chests/submarine_wreck/" + role);
            return new StructureBlockInfo(block.pos(), state, tag);
        }
        // MachineBlock inherits the identity rotation. The template rotates chests itself.
        if (!state.hasBlockEntity()) return block;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (REFINERY.equals(id) || COMPRESSOR.equals(id)) {
            var facing = BlockStateProperties.HORIZONTAL_FACING;
            var rotated = settings.getRotation().rotate(state.getValue(facing));
            return new StructureBlockInfo(block.pos(), state.setValue(facing, rotated), block.nbt());
        }
        return block;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModStructures.SUBMARINE_OUTFITTING.get();
    }
}
