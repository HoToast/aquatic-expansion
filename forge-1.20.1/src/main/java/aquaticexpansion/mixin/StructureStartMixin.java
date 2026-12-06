package aquaticexpansion.mixin;

import aquaticexpansion.world.ShipwreckCrewSpawns;
import aquaticexpansion.world.ShipwreckWeaponChests;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureStart.class)
public abstract class StructureStartMixin {
    @Unique
    private volatile boolean aquaticExpansion$crewPlaced;

    @Inject(method = "placeInChunk", at = @At("RETURN"))
    private void aquaticExpansion$placeShipwreckCrew(WorldGenLevel level, StructureManager structures,
            ChunkGenerator generator, RandomSource random, BoundingBox bounds, ChunkPos chunk, CallbackInfo callback) {
        // FEATURES runs once for this chunk. A full chunk's persisted generation status prevents
        // re-entry after a reload, even if all crew have since died or despawned.
        if (!(level instanceof WorldGenRegion region)) {
            return;
        }
        StructureStart start = (StructureStart) (Object) this;
        ShipwreckWeaponChests.place(region, start, bounds, chunk);
        if (!aquaticExpansion$crewPlaced && ShipwreckCrewSpawns.place(region, start, chunk)) {
            aquaticExpansion$crewPlaced = true;
        }
    }
}
