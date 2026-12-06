package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.PelagicRegion;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import java.util.Set;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Cancellable HEAD callbacks run in ascending mixin priority on this Forge version.
// Resolve our footprint before Alex's Caves (-69420) and TerraBlender (1000); the native probe and exterior fall through.
@Mixin(value = MultiNoiseBiomeSource.class, priority = -70_000)
public abstract class MultiNoiseBiomeSourceMixin extends BiomeSource implements PelagicBiomes.Source {
    @Unique private PelagicRegion aquaticExpansion$region;
    @Unique private Holder<Biome> aquaticExpansion$upper;
    @Unique private Holder<Biome> aquaticExpansion$lower;
    @Unique private Set<Holder<Biome>> aquaticExpansion$possible;

    @Override
    public void aquaticExpansion$bind(PelagicRegion region, Holder<Biome> upper, Holder<Biome> lower) {
        aquaticExpansion$upper = upper;
        aquaticExpansion$lower = lower;
        aquaticExpansion$possible = ImmutableSet.<Holder<Biome>>builder().addAll(super.possibleBiomes())
                .add(upper).add(lower).build();
        aquaticExpansion$region = region;
    }

    @Override
    public PelagicRegion aquaticExpansion$region() {
        return aquaticExpansion$region;
    }

    @Override
    public Set<Holder<Biome>> possibleBiomes() {
        return aquaticExpansion$possible != null ? aquaticExpansion$possible : super.possibleBiomes();
    }

    @Nullable
    @Override
    public Pair<BlockPos, Holder<Biome>> findClosestBiome3d(BlockPos origin, int radius, int horizontalStep,
            int verticalStep, Predicate<Holder<Biome>> target, Climate.Sampler sampler, LevelReader level) {
        if (aquaticExpansion$region == null || !(target.test(aquaticExpansion$upper) || target.test(aquaticExpansion$lower))
                || super.possibleBiomes().stream().anyMatch(target)) {
            return super.findClosestBiome3d(origin, radius, horizontalStep, verticalStep, target, sampler, level);
        }
        // Vanilla's 64-block vertical stride from Y=64 visits 0, then skips below the searchable minimum.
        // For a layer-only search, visit each horizontal column once at the nearest valid block Y.
        int y = Mth.clamp(origin.getY(), level.getMinBuildHeight(), level.getMaxBuildHeight() - 1);
        if (!target.test(aquaticExpansion$upper)) {
            y = Math.min(-1, y);
        } else if (!target.test(aquaticExpansion$lower)) {
            y = Math.max(0, y);
        }
        if (level.isOutsideBuildHeight(y)) {
            return null;
        }
        for (BlockPos offset : BlockPos.spiralAround(BlockPos.ZERO, radius / horizontalStep, Direction.EAST, Direction.SOUTH)) {
            int x = origin.getX() + offset.getX() * horizontalStep;
            int z = origin.getZ() + offset.getZ() * horizontalStep;
            int quartX = QuartPos.fromBlock(x);
            int quartZ = QuartPos.fromBlock(z);
            if (aquaticExpansion$region.contains(quartX, quartZ)) {
                var biome = getNoiseBiome(quartX, QuartPos.fromBlock(y), quartZ, sampler);
                if (target.test(biome)) {
                    return Pair.of(new BlockPos(x, y, z), biome);
                }
            }
        }
        return null;
    }

    @Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;",
            at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$sampleLayers(int quartX, int quartY, int quartZ, Climate.Sampler sampler,
            CallbackInfoReturnable<Holder<Biome>> callback) {
        if (aquaticExpansion$region != null && aquaticExpansion$region.replaces(quartX, quartZ, sampler)) {
            callback.setReturnValue(QuartPos.toBlock(quartY) >= 0 ? aquaticExpansion$upper : aquaticExpansion$lower);
        }
    }
}
