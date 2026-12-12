package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

public final class TridentDamage {
    public static final ResourceKey<DamageType> WAVE = type("wavebreaker");
    public static final ResourceKey<DamageType> SPIRIT = type("spirit_trident");

    private TridentDamage() {}

    private static ResourceKey<DamageType> type(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path));
    }

    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, Entity direct, @Nullable Entity owner) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), direct, owner);
    }

    public static boolean independent(DamageSource source) {
        return source.is(WAVE) || source.is(SPIRIT);
    }
}
