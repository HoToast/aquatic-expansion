package aquaticexpansion.registry;

import net.minecraft.core.registries.Registries;

import aquaticexpansion.AquaticExpansion;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModSoundEvents {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, AquaticExpansion.MOD_ID);
    private static final Map<ResourceLocation, FishSounds> FISH_SOUNDS = new HashMap<>();
    public static final DeferredHolder<SoundEvent, SoundEvent> REFINERY = registerSound("block.oil_refinery.run");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMPRESSOR = registerSound("block.air_compressor.run");
    public static final DeferredHolder<SoundEvent, SoundEvent> NAVAL_MINE_WARNING = registerSound("block.naval_mine.warning");
    public static final DeferredHolder<SoundEvent, SoundEvent> NAVAL_MINE_EXPLODE = registerSound("block.naval_mine.explode");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUTTLEFISH_AMBIENT = registerSound("entity.cuttlefish.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUTTLEFISH_HURT = registerSound("entity.cuttlefish.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUTTLEFISH_DEATH = registerSound("entity.cuttlefish.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CUTTLEFISH_SQUIRT = registerSound("entity.cuttlefish.squirt");
    public static final DeferredHolder<SoundEvent, SoundEvent> KING_CRAB_HURT = registerSound("entity.king_crab.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> KING_CRAB_DEATH = registerSound("entity.king_crab.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEA_URCHIN_HURT = registerSound("entity.sea_urchin.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEA_URCHIN_DEATH = registerSound("entity.sea_urchin.death");

    static {
        registerFish(ModEntityTypes.MARINE_ANGELFISH.getId());
        registerFish(ModEntityTypes.SEA_BREAM.getId());
        registerFish(ModEntityTypes.GROUPER.getId());
        registerFish(ModEntityTypes.HUMPHEAD_WRASSE.getId());
        registerFish(ModEntityTypes.BLACKTIP_REEF_SHARK.getId());
        registerFish(ModEntityTypes.LEOPARD_SHARK.getId());
        registerFish(ModEntityTypes.TIGER_SHARK.getId());
        registerFish(ModEntityTypes.SHORTFIN_MAKO_SHARK.getId());
        registerFish(ModEntityTypes.MACKEREL.getId());
        registerFish(ModEntityTypes.SKIPJACK_TUNA.getId());
        registerFish(ModEntityTypes.SAILFISH.getId());
        registerFish(ModEntityTypes.TUNA.getId());
        registerFish(ModEntityTypes.ANTARCTIC_TOOTHFISH.getId());
        registerFish(ModEntityTypes.HAIRTAIL.getId());
        registerFish(ModEntityTypes.BARRACUDA.getId());
        registerFish(ModEntityTypes.ANGLERFISH.getId());
        registerFish(ModEntityTypes.LIONFISH.getId());
    }

    public static final DeferredHolder<SoundEvent, SoundEvent> HARPOON_THROW = registerSound("item.harpoon.throw");
    public static final DeferredHolder<SoundEvent, SoundEvent> HARPOON_HIT = registerSound("entity.harpoon.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> CALL_OF_THE_DEEP = registerSound("event.call_of_the_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLINTLOCK_RELOAD = registerSound("item.flintlock.reload");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLINTLOCK_MISFIRE = registerSound("item.flintlock.misfire");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAKO_HURT = registerSound("entity.mako_01.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAKO_HEAVY_HIT = registerSound("entity.mako_01.heavy_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAKO_STEP = registerSound("entity.mako_01.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAKO_SEABED_STEP = registerSound("entity.mako_01.step_underwater");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLINTLOCK_FIRE = registerSound("item.flintlock.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLINTLOCK_RIFLE_FIRE = registerSound("item.flintlock_rifle.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLUNDERBUSS_FIRE = registerSound("item.blunderbuss.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARNACLE_FIRE = registerSound("item.barnacle_flintlock.fire");
    // Keep the legacy registry ID for existing worlds. Pellets no longer play a hit sound.
    public static final DeferredHolder<SoundEvent, SoundEvent> FLINTLOCK_IMPACT = registerSound("entity.flintlock_pellet.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> WAVE_RAIN = registerSound("effect.wave_rain");
    public static final DeferredHolder<SoundEvent, SoundEvent> WAVE_SUBMERGED = registerSound("effect.wave_submerged");
    public static final DeferredHolder<SoundEvent, SoundEvent> AIR_IMPACT = registerSound("effect.air_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> GHOST_WAVE = registerSound("effect.ghost_wave");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPIRIT_SUMMON = registerSound("effect.spirit_summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPIRIT_RELEASE = registerSound("effect.spirit_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPIRIT_DISSOLVE = registerSound("effect.spirit_dissolve");

    private ModSoundEvents() {
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }

    @Nullable
    public static FishSounds forFish(EntityType<?> type) {
        return FISH_SOUNDS.get(EntityType.getKey(type));
    }

    private static void registerFish(ResourceLocation entityId) {
        String prefix = "entity." + entityId.getPath() + ".";
        FISH_SOUNDS.put(entityId, new FishSounds(registerSound(prefix + "hurt"), registerSound(prefix + "death"),
                registerSound(prefix + "flop"), registerSound(prefix + "swim")));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> registerSound(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path)));
    }

    public record FishSounds(DeferredHolder<SoundEvent, SoundEvent> hurt, DeferredHolder<SoundEvent, SoundEvent> death,
                             DeferredHolder<SoundEvent, SoundEvent> flop, DeferredHolder<SoundEvent, SoundEvent> swim) {
    }
}
