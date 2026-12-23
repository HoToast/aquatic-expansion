package aquaticexpansion.mako;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A confirmed hit, sent once. Encode the contact relative to its block for sub-pixel precision. */
public record HarpoonImpact(BlockPos pos, Direction face, Vec3 point) implements CustomPacketPayload {
    static final Type<HarpoonImpact> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
            aquaticexpansion.AquaticExpansion.MOD_ID, "mako_impact"));
    @Override public Type<HarpoonImpact> type() { return TYPE; }

    void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeEnum(face);
        buf.writeFloat((float)(point.x - pos.getX()));
        buf.writeFloat((float)(point.y - pos.getY()));
        buf.writeFloat((float)(point.z - pos.getZ()));
    }

    static HarpoonImpact read(FriendlyByteBuf buf) {
        var pos = buf.readBlockPos();
        var face = buf.readEnum(Direction.class);
        return new HarpoonImpact(pos, face, Vec3.atLowerCornerOf(pos).add(
                buf.readFloat(), buf.readFloat(), buf.readFloat()));
    }

    /** Bound the mark to the actual struck piece of a slab, stair, wall, etc. */
    public AABB surface(VoxelShape shape) {
        var axis = face.getAxis();
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        for (var box : shape.toAabbs()) {
            var world = box.move(pos);
            double plane = positive ? world.max(axis) : world.min(axis);
            if (Math.abs(point.get(axis) - plane) < .0001 && world.inflate(.0001).contains(point)) return world;
        }
        return null;
    }
}
