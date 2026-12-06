package aquaticexpansion.effect;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class SpinesCombat {
    private static final int CONTACT_COOLDOWN = 20;
    private static final int DEBUFF_DURATION = 80;
    private static final ResourceKey<DamageType> SPINES_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            id("spines"));
    private static final TagKey<DamageType> MELEE = TagKey.create(Registries.DAMAGE_TYPE, id("spines_melee"));
    private static final Map<ServerLevel, LevelContacts> LEVELS = new IdentityHashMap<>();

    private SpinesCombat() {
    }

    static void track(LivingEntity holder, int amplifier) {
        if (holder.level() instanceof ServerLevel level && holder.isAlive() && !holder.isSpectator()) {
            LevelContacts contacts = LEVELS.computeIfAbsent(level, ignored -> new LevelContacts());
            if (!contacts.resolving) {
                contacts.holders.put(holder, amplifier);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMeleeDamage(LivingHurtEvent event) {
        LivingEntity holder = event.getEntity();
        DamageSource source = event.getSource();
        if (!(holder.level() instanceof ServerLevel level) || event.getAmount() <= 0 || !source.is(MELEE)
                || source.is(SPINES_DAMAGE) || !(source.getEntity() instanceof LivingEntity attacker)
                || source.getDirectEntity() != attacker || !validTarget(holder, attacker)) {
            return;
        }
        MobEffectInstance effect = holder.getEffect(ModEffects.SPINES.get());
        if (effect != null) {
            LevelContacts contacts = LEVELS.computeIfAbsent(level, ignored -> new LevelContacts());
            if (!contacts.resolving) {
                contacts.retaliations.merge(new Retaliation(holder, attacker), effect.getAmplifier(), Math::max);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            LevelContacts contacts = LEVELS.get(level);
            if (contacts != null) {
                contacts.resolve(level);
                if (contacts.holders.isEmpty() && contacts.retaliations.isEmpty() && contacts.cooldowns.isEmpty()) {
                    LEVELS.remove(level);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LEVELS.remove(level);
        }
    }

    private static boolean validTarget(LivingEntity holder, LivingEntity target) {
        return holder != target && holder.level() == target.level() && target.isAlive() && !target.isSpectator();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    private static final class LevelContacts {
        private final Map<LivingEntity, Integer> holders = new LinkedHashMap<>();
        private final Map<Retaliation, Integer> retaliations = new LinkedHashMap<>();
        private final Map<Contact, Long> cooldowns = new HashMap<>();
        private boolean resolving;

        private void resolve(ServerLevel level) {
            long now = level.getGameTime();
            cooldowns.values().removeIf(expiry -> now >= expiry);
            if (retaliations.isEmpty() && holders.isEmpty()) {
                return;
            }

            resolving = true;
            try {
                var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SPINES_DAMAGE);
                // Resolve delivered melee first. Contact for the same pair is covered by the stronger hit.
                retaliations.forEach((hit, amplifier) -> {
                    if (hit.holder().level() == level && validTarget(hit.holder(), hit.attacker())) {
                        boolean overlap = hit.holder().getBoundingBox().intersects(hit.attacker().getBoundingBox());
                        if (overlap) {
                            cooldowns.put(new Contact(hit.holder().getUUID(), hit.attacker().getUUID()),
                                    now + CONTACT_COOLDOWN);
                        }
                        Integer overlapAmplifier = overlap ? holders.get(hit.holder()) : null;
                        float damage = overlapAmplifier == null ? 3 + amplifier
                                : Math.max(3 + amplifier, 2 + overlapAmplifier);
                        apply(hit.holder(), hit.attacker(), damage, new DamageSource(type, hit.holder()));
                    }
                });
                holders.forEach((holder, amplifier) -> {
                    if (holder.isAlive() && holder.level() == level) {
                        var bounds = holder.getBoundingBox();
                        var source = new DamageSource(type, holder);
                        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds,
                                candidate -> validTarget(holder, candidate)
                                        && bounds.intersects(candidate.getBoundingBox()))) {
                            Contact contact = new Contact(holder.getUUID(), target.getUUID());
                            if (cooldowns.putIfAbsent(contact, now + CONTACT_COOLDOWN) == null) {
                                apply(holder, target, 2 + amplifier, source);
                            }
                        }
                    }
                });
            } finally {
                retaliations.clear();
                holders.clear();
                resolving = false;
            }
        }

        private void apply(LivingEntity holder, LivingEntity target, float damage, DamageSource source) {
            if (!target.hurt(source, damage)) {
                return;
            }
            target.playSound(SoundEvents.THORNS_HIT, 1.0F, 1.0F);
            if (!target.isInvertedHealAndHarm()) {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, DEBUFF_DURATION), holder);
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, DEBUFF_DURATION), holder);
            }
        }
    }

    private record Retaliation(LivingEntity holder, LivingEntity attacker) {
    }

    private record Contact(UUID holder, UUID target) {
    }
}
