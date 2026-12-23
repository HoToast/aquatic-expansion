package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.atlantis.SunkenPolisMigration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSerializer.class)
public abstract class SunkenPolisChunkMixin {
    @Inject(method = "read", at = @At("HEAD"))
    private static void aquaticExpansion$readSunkenPolis(ServerLevel level, PoiManager poi,
            RegionStorageInfo storage, ChunkPos pos, CompoundTag chunk, CallbackInfoReturnable<ProtoChunk> callback) {
        SunkenPolisMigration.upgrade(chunk);
    }
}
