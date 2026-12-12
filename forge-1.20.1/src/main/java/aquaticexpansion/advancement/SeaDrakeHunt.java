package aquaticexpansion.advancement;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.fish.SeaDrake;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.Item;

public final class SeaDrakeHunt {
    private static final String HUNT = "aquatic_expansion:sea_drake_hunt";
    private static final String HUNTER = "Hunter";
    private static final String DISQUALIFIED = "Disqualified";
    private static final TagKey<Item> HARPOONS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "harpoons"));

    private SeaDrakeHunt() {}

    public static void recordDamage(SeaDrake drake, DamageSource source, float previousHealth) {
        CompoundTag data = drake.getPersistentData();
        // A new hit from full health starts a new hunt, including after healing across a save.
        CompoundTag hunt = previousHealth >= drake.getMaxHealth() ? new CompoundTag() : data.getCompound(HUNT);
        if (!hunt.getBoolean(DISQUALIFIED)) {
            ServerPlayer hunter = harpoonAttacker(source);
            if (hunter == null || hunt.hasUUID(HUNTER) && !hunt.getUUID(HUNTER).equals(hunter.getUUID())) {
                hunt.putBoolean(DISQUALIFIED, true);
            } else {
                hunt.putUUID(HUNTER, hunter.getUUID());
            }
            data.put(HUNT, hunt);
        }
    }

    public static void onDeath(SeaDrake drake, DamageSource source) {
        CompoundTag hunt = drake.getPersistentData().getCompound(HUNT);
        if (!hunt.getBoolean(DISQUALIFIED) && hunt.hasUUID(HUNTER)) {
            ServerPlayer hunter = harpoonAttacker(source);
            UUID recorded = hunt.getUUID(HUNTER);
            if (hunter != null && recorded.equals(hunter.getUUID())) {
                OceanAdvancements.seaDrakeHunt(hunter);
            }
        }
    }

    @Nullable
    private static ServerPlayer harpoonAttacker(DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return null;
        }
        if (source.is(DamageTypes.TRIDENT) && source.getDirectEntity() instanceof HarpoonProjectile
                || source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() == player
                && player.getMainHandItem().is(HARPOONS)) {
            return player;
        }
        return null;
    }
}
