package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSoundEvents {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, AquaticExpansion.MOD_ID);
    private static final Map<ResourceLocation, FishSounds> FISH_SOUNDS = new HashMap<>();
    public static final RegistryObject<SoundEvent> REFINERY = registerSound("block.oil_refinery.run");
    public static final RegistryObject<SoundEvent> COMPRESSOR = registerSound("block.air_compressor.run");
    public static final RegistryObject<SoundEvent> NAVAL_MINE_WARNING = registerSound("block.naval_mine.warning");
    public static final RegistryObject<SoundEvent> NAVAL_MINE_EXPLODE = registerSound("block.naval_mine.explode");
    public static final RegistryObject<SoundEvent> CUTTLEFISH_AMBIENT = registerSound("entity.cuttlefish.ambient");
    public static final RegistryObject<SoundEvent> CUTTLEFISH_HURT = registerSound("entity.cuttlefish.hurt");
    public static final RegistryObject<SoundEvent> CUTTLEFISH_DEATH = registerSound("entity.cuttlefish.death");
    public static final RegistryObject<SoundEvent> CUTTLEFISH_SQUIRT = registerSound("entity.cuttlefish.squirt");
    public static final RegistryObject<SoundEvent> KING_CRAB_HURT = registerSound("entity.king_crab.hurt");
    public static final RegistryObject<SoundEvent> KING_CRAB_DEATH = registerSound("entity.king_crab.death");
    public static final RegistryObject<SoundEvent> SEA_URCHIN_HURT = registerSound("entity.sea_urchin.hurt");
    public static final RegistryObject<SoundEvent> SEA_URCHIN_DEATH = registerSound("entity.sea_urchin.death");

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

    public static final RegistryObject<SoundEvent> HARPOON_THROW = registerSound("item.harpoon.throw");
    public static final RegistryObject<SoundEvent> HARPOON_HIT = registerSound("entity.harpoon.hit");
    public static final RegistryObject<SoundEvent> CALL_OF_THE_DEEP = registerSound("event.call_of_the_deep");
    public static final RegistryObject<SoundEvent> FLINTLOCK_RELOAD = registerSound("item.flintlock.reload");
    public static final RegistryObject<SoundEvent> FLINTLOCK_MISFIRE = registerSound("item.flintlock.misfire");
    public static final RegistryObject<SoundEvent> MAKO_HURT = registerSound("entity.mako_01.hurt");
    public static final RegistryObject<SoundEvent> MAKO_HEAVY_HIT = registerSound("entity.mako_01.heavy_hit");
    public static final RegistryObject<SoundEvent> MAKO_STEP = registerSound("entity.mako_01.step");
    public static final RegistryObject<SoundEvent> MAKO_SEABED_STEP = registerSound("entity.mako_01.step_underwater");
    public static final RegistryObject<SoundEvent> FLINTLOCK_FIRE = registerSound("item.flintlock.fire");
    public static final RegistryObject<SoundEvent> FLINTLOCK_RIFLE_FIRE = registerSound("item.flintlock_rifle.fire");
    public static final RegistryObject<SoundEvent> BLUNDERBUSS_FIRE = registerSound("item.blunderbuss.fire");
    public static final RegistryObject<SoundEvent> BARNACLE_FIRE = registerSound("item.barnacle_flintlock.fire");
    // Keep the legacy registry ID for existing worlds. Pellets no longer play a hit sound.
    public static final RegistryObject<SoundEvent> FLINTLOCK_IMPACT = registerSound("entity.flintlock_pellet.hit");
    public static final RegistryObject<SoundEvent> WAVE_RAIN = registerSound("effect.wave_rain");
    public static final RegistryObject<SoundEvent> WAVE_SUBMERGED = registerSound("effect.wave_submerged");
    public static final RegistryObject<SoundEvent> AIR_IMPACT = registerSound("effect.air_impact");
    public static final RegistryObject<SoundEvent> GHOST_WAVE = registerSound("effect.ghost_wave");
    public static final RegistryObject<SoundEvent> SPIRIT_SUMMON = registerSound("effect.spirit_summon");
    public static final RegistryObject<SoundEvent> SPIRIT_RELEASE = registerSound("effect.spirit_release");
    public static final RegistryObject<SoundEvent> SPIRIT_DISSOLVE = registerSound("effect.spirit_dissolve");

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

    private static RegistryObject<SoundEvent> registerSound(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path)));
    }

    public record FishSounds(RegistryObject<SoundEvent> hurt, RegistryObject<SoundEvent> death,
                             RegistryObject<SoundEvent> flop, RegistryObject<SoundEvent> swim) {
    }
}
