package aquaticexpansion.registry;

import net.minecraft.world.entity.SpawnPlacements;

import net.minecraft.world.entity.SpawnPlacementTypes;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoEntity;
import aquaticexpansion.mako.SteelHarpoon;
import aquaticexpansion.entity.fish.Anglerfish;
import aquaticexpansion.entity.fish.AntarcticToothfish;
import aquaticexpansion.entity.fish.Barracuda;
import aquaticexpansion.entity.fish.BlacktipReefShark;
import aquaticexpansion.entity.fish.BucketJellyfish;
import aquaticexpansion.entity.fish.Jellyfish;
import aquaticexpansion.entity.fish.Jellyfish.Species;
import aquaticexpansion.entity.fish.LeopardShark;
import aquaticexpansion.entity.fish.Catfish;
import aquaticexpansion.entity.fish.Coelacanth;
import aquaticexpansion.entity.fish.Cuttlefish;
import aquaticexpansion.entity.fish.FlashlightFish;
import aquaticexpansion.entity.fish.GiantGrouper;
import aquaticexpansion.entity.fish.Chimaera;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.Hairtail;
import aquaticexpansion.entity.fish.HumpheadWrasse;
import aquaticexpansion.entity.fish.BurrowingCrab;
import aquaticexpansion.entity.fish.KingCrab;
import aquaticexpansion.entity.fish.Lionfish;
import aquaticexpansion.entity.fish.Mackerel;
import aquaticexpansion.entity.fish.MarineAngelfish;
import aquaticexpansion.entity.fish.Parrotfish;
import aquaticexpansion.entity.fish.SeaUrchin;
import aquaticexpansion.entity.fish.SeaDrake;
import aquaticexpansion.entity.fish.Sailfish;
import aquaticexpansion.entity.fish.ShortfinMakoShark;
import aquaticexpansion.entity.fish.SleeperShark;
import aquaticexpansion.entity.fish.SkipjackTuna;
import aquaticexpansion.entity.fish.SeaBream;
import aquaticexpansion.entity.fish.Sturgeon;
import aquaticexpansion.entity.fish.TigerShark;
import aquaticexpansion.entity.fish.Tuna;
import aquaticexpansion.entity.monster.DrownedFisherman;
import aquaticexpansion.entity.monster.Glyde;
import aquaticexpansion.entity.monster.SkeletonFish;
import aquaticexpansion.entity.monster.DrownedSailor;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.entity.projectile.CoralBubbleProjectile;
import aquaticexpansion.trident.SpiritTrident;
import aquaticexpansion.trident.Wavefront;
import aquaticexpansion.entity.projectile.DragonFangArrow;
import aquaticexpansion.entity.projectile.FlintlockPellet;
import aquaticexpansion.entity.projectile.GlydeJellyfish;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.worldgen.PelagicBiomes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import net.minecraft.world.entity.MobSpawnType;

import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.Objects;

public final class ModEntityTypes {
    // Extend the enum when this registry class initializes, before Forge invokes the entity suppliers.
    private static final MobCategory WATER_BENTHIC = ModMobCategories.WATER_BENTHIC;
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, AquaticExpansion.MOD_ID);

    public static final ResourceKey<EntityType<?>> MACKEREL_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE,
            Objects.requireNonNull(ResourceLocation.tryBuild(AquaticExpansion.MOD_ID, "mackerel")));
    public static final ResourceKey<EntityType<?>> HAIRTAIL_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE,
            Objects.requireNonNull(ResourceLocation.tryBuild(AquaticExpansion.MOD_ID, "hairtail")));

    public static final DeferredHolder<EntityType<?>, EntityType<Mackerel>> MACKEREL = ENTITY_TYPES.register(
            MACKEREL_KEY.location().getPath(),
            () -> EntityType.Builder.of(Mackerel::new, MobCategory.WATER_AMBIENT)
                    // Temporary cod-sized hitbox pending the final model dimensions.
                    .sized(EntityType.COD.getWidth(), EntityType.COD.getHeight())
                    .clientTrackingRange(4)
                    .build(MACKEREL_KEY.location().toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<Hairtail>> HAIRTAIL = ENTITY_TYPES.register(
            HAIRTAIL_KEY.location().getPath(),
            () -> EntityType.Builder.of(Hairtail::new, MobCategory.WATER_AMBIENT)
                    .sized(Hairtail.WIDTH, Hairtail.HEIGHT)
                    .clientTrackingRange(4)
                    .build(HAIRTAIL_KEY.location().toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<SkipjackTuna>> SKIPJACK_TUNA = ENTITY_TYPES.register(
            SkipjackTuna.ID, () -> EntityType.Builder.of(SkipjackTuna::new, MobCategory.WATER_AMBIENT)
                    .sized(SkipjackTuna.WIDTH, SkipjackTuna.HEIGHT).clientTrackingRange(6)
                    .build(AquaticExpansion.MOD_ID + ":" + SkipjackTuna.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<FlashlightFish>> FLASHLIGHT_FISH = ENTITY_TYPES.register(
            FlashlightFish.ID, () -> EntityType.Builder.of(FlashlightFish::new, MobCategory.WATER_AMBIENT)
                    .sized(FlashlightFish.WIDTH, FlashlightFish.HEIGHT).clientTrackingRange(6)
                    .build(AquaticExpansion.MOD_ID + ":" + FlashlightFish.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Coelacanth>> COELACANTH = ENTITY_TYPES.register(
            Coelacanth.ID, () -> EntityType.Builder.of(Coelacanth::new, MobCategory.WATER_AMBIENT)
                    .sized(Coelacanth.WIDTH, Coelacanth.HEIGHT).clientTrackingRange(6)
                    .build(AquaticExpansion.MOD_ID + ":" + Coelacanth.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Catfish>> CATFISH = ENTITY_TYPES.register(
            Catfish.ID, () -> EntityType.Builder.of(Catfish::new, MobCategory.WATER_AMBIENT)
                    .sized(Catfish.WIDTH, Catfish.HEIGHT).clientTrackingRange(6)
                    .build(AquaticExpansion.MOD_ID + ":" + Catfish.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Sturgeon>> STURGEON = ENTITY_TYPES.register(
            Sturgeon.ID, () -> EntityType.Builder.of(Sturgeon::new, MobCategory.WATER_AMBIENT)
                    .sized(Sturgeon.WIDTH, Sturgeon.HEIGHT).clientTrackingRange(6)
                    .build(AquaticExpansion.MOD_ID + ":" + Sturgeon.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Sailfish>> SAILFISH = ENTITY_TYPES.register(
            Sailfish.ID, () -> EntityType.Builder.of(Sailfish::new, MobCategory.WATER_AMBIENT)
                    .sized(Sailfish.WIDTH, Sailfish.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Sailfish.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Tuna>> TUNA = ENTITY_TYPES.register(
            Tuna.ID, () -> EntityType.Builder.of(Tuna::new, MobCategory.WATER_AMBIENT)
                    .sized(Tuna.WIDTH, Tuna.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Tuna.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<AntarcticToothfish>> ANTARCTIC_TOOTHFISH = ENTITY_TYPES.register(
            AntarcticToothfish.ID, () -> EntityType.Builder.of(AntarcticToothfish::new, MobCategory.WATER_AMBIENT)
                    .sized(AntarcticToothfish.WIDTH, AntarcticToothfish.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + AntarcticToothfish.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<MarineAngelfish>> MARINE_ANGELFISH = ENTITY_TYPES.register(
            "marine_angelfish", () -> EntityType.Builder.of(MarineAngelfish::new, MobCategory.WATER_AMBIENT)
                    .sized(0.8125F, 0.6875F).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":marine_angelfish"));
    public static final DeferredHolder<EntityType<?>, EntityType<SeaBream>> SEA_BREAM = ENTITY_TYPES.register(
            SeaBream.ID, () -> EntityType.Builder.of(SeaBream::new, MobCategory.WATER_AMBIENT)
                    .sized(SeaBream.WIDTH, SeaBream.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + SeaBream.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Parrotfish>> PARROTFISH = ENTITY_TYPES.register(
            Parrotfish.ID, () -> EntityType.Builder.of(Parrotfish::new, MobCategory.WATER_AMBIENT)
                    .sized(Parrotfish.WIDTH, Parrotfish.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + Parrotfish.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Grouper>> GROUPER = ENTITY_TYPES.register(
            "grouper", () -> EntityType.Builder.of(Grouper::new, MobCategory.WATER_AMBIENT)
                    .sized(1.0F, 0.5625F).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":grouper"));
    public static final DeferredHolder<EntityType<?>, EntityType<Chimaera>> CHIMAERA = ENTITY_TYPES.register(
            Chimaera.ID, () -> EntityType.Builder.of(Chimaera::new, MobCategory.WATER_AMBIENT)
                    .sized(Chimaera.WIDTH, Chimaera.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Chimaera.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<GiantGrouper>> GIANT_GROUPER = ENTITY_TYPES.register(
            GiantGrouper.ID, () -> EntityType.Builder.of(GiantGrouper::new, MobCategory.WATER_AMBIENT)
                    .sized(GiantGrouper.WIDTH, GiantGrouper.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + GiantGrouper.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<HumpheadWrasse>> HUMPHEAD_WRASSE = ENTITY_TYPES.register(
            HumpheadWrasse.ID, () -> EntityType.Builder.of(HumpheadWrasse::new, MobCategory.WATER_AMBIENT)
                    .sized(HumpheadWrasse.WIDTH, HumpheadWrasse.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + HumpheadWrasse.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<BlacktipReefShark>> BLACKTIP_REEF_SHARK = ENTITY_TYPES.register(
            BlacktipReefShark.ID, () -> EntityType.Builder.of(BlacktipReefShark::new, MobCategory.WATER_CREATURE)
                    .sized(BlacktipReefShark.WIDTH, BlacktipReefShark.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + BlacktipReefShark.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<LeopardShark>> LEOPARD_SHARK = ENTITY_TYPES.register(
            LeopardShark.ID, () -> EntityType.Builder.of(LeopardShark::new, MobCategory.WATER_CREATURE)
                    .sized(LeopardShark.WIDTH, LeopardShark.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + LeopardShark.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Jellyfish>> SPOTTED_JELLYFISH = ENTITY_TYPES.register(
            Species.SPOTTED.id, () -> EntityType.Builder.<Jellyfish>of(
                    (type, level) -> new BucketJellyfish(type, level, Species.SPOTTED), MobCategory.WATER_CREATURE)
                    .sized(Species.SPOTTED.width, Species.SPOTTED.height).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Species.SPOTTED.id));
    public static final DeferredHolder<EntityType<?>, EntityType<Jellyfish>> IMMORTAL_JELLYFISH = ENTITY_TYPES.register(
            Species.IMMORTAL.id, () -> EntityType.Builder.<Jellyfish>of(
                    (type, level) -> new BucketJellyfish(type, level, Species.IMMORTAL), MobCategory.WATER_CREATURE)
                    .sized(Species.IMMORTAL.width, Species.IMMORTAL.height).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Species.IMMORTAL.id));
    public static final DeferredHolder<EntityType<?>, EntityType<Jellyfish>> LIONS_MANE_JELLYFISH = ENTITY_TYPES.register(
            Species.LIONS_MANE.id, () -> EntityType.Builder.<Jellyfish>of(
                    (type, level) -> new Jellyfish(type, level, Species.LIONS_MANE), MobCategory.WATER_CREATURE)
                    .sized(Species.LIONS_MANE.width, Species.LIONS_MANE.height).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Species.LIONS_MANE.id));
    public static final DeferredHolder<EntityType<?>, EntityType<Jellyfish>> GIANT_PHANTOM_JELLYFISH = ENTITY_TYPES.register(
            Species.GIANT_PHANTOM.id, () -> EntityType.Builder.<Jellyfish>of(
                    (type, level) -> new Jellyfish(type, level, Species.GIANT_PHANTOM), MobCategory.WATER_CREATURE)
                    .sized(Species.GIANT_PHANTOM.width, Species.GIANT_PHANTOM.height).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Species.GIANT_PHANTOM.id));
    public static final DeferredHolder<EntityType<?>, EntityType<TigerShark>> TIGER_SHARK = ENTITY_TYPES.register(
            TigerShark.ID, () -> EntityType.Builder.of(TigerShark::new, MobCategory.WATER_CREATURE)
                    .sized(TigerShark.WIDTH, TigerShark.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + TigerShark.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<ShortfinMakoShark>> SHORTFIN_MAKO_SHARK = ENTITY_TYPES.register(
            ShortfinMakoShark.ID, () -> EntityType.Builder.of(ShortfinMakoShark::new, MobCategory.WATER_CREATURE)
                    .sized(ShortfinMakoShark.WIDTH, ShortfinMakoShark.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + ShortfinMakoShark.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<SleeperShark>> SLEEPER_SHARK = ENTITY_TYPES.register(
            SleeperShark.ID, () -> EntityType.Builder.of(SleeperShark::new, MobCategory.WATER_AMBIENT)
                    .sized(SleeperShark.WIDTH, SleeperShark.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + SleeperShark.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<SeaDrake>> SEA_DRAKE = ENTITY_TYPES.register(
            SeaDrake.ID, () -> EntityType.Builder.of(SeaDrake::new, MobCategory.MONSTER)
                    .sized(SeaDrake.WIDTH, SeaDrake.HEIGHT).clientTrackingRange(9).updateInterval(2)
                    .build(AquaticExpansion.MOD_ID + ":" + SeaDrake.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Barracuda>> BARRACUDA = ENTITY_TYPES.register(
            Barracuda.ID, () -> EntityType.Builder.of(Barracuda::new, MobCategory.WATER_CREATURE)
                    .sized(Barracuda.WIDTH, Barracuda.HEIGHT).clientTrackingRange(8)
                    .build(AquaticExpansion.MOD_ID + ":" + Barracuda.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Cuttlefish>> CUTTLEFISH = ENTITY_TYPES.register(
            Cuttlefish.ID, () -> EntityType.Builder.of(Cuttlefish::new, MobCategory.WATER_AMBIENT)
                    .sized(Cuttlefish.WIDTH, Cuttlefish.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + Cuttlefish.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Anglerfish>> ANGLERFISH = ENTITY_TYPES.register(
            Anglerfish.ID, () -> EntityType.Builder.of(Anglerfish::new, MobCategory.WATER_AMBIENT)
                    .sized(Anglerfish.WIDTH, Anglerfish.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + Anglerfish.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<Lionfish>> LIONFISH = ENTITY_TYPES.register(
            Lionfish.ID, () -> EntityType.Builder.of(Lionfish::new, MobCategory.WATER_AMBIENT)
                    .sized(Lionfish.WIDTH, Lionfish.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + Lionfish.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<BurrowingCrab>> SWIMMING_CRAB = ENTITY_TYPES.register(
            "swimming_crab", () -> EntityType.Builder.<BurrowingCrab>of(BurrowingCrab::new, WATER_BENTHIC)
                    .sized(0.35F, 0.09F).clientTrackingRange(6).build(AquaticExpansion.MOD_ID + ":swimming_crab"));

    public static final DeferredHolder<EntityType<?>, EntityType<BurrowingCrab>> BROWN_CRAB = ENTITY_TYPES.register(
            "brown_crab", () -> EntityType.Builder.<BurrowingCrab>of(BurrowingCrab::new, WATER_BENTHIC)
                    .sized(0.46F, 0.11F).clientTrackingRange(6).build(AquaticExpansion.MOD_ID + ":brown_crab"));

    public static final DeferredHolder<EntityType<?>, EntityType<KingCrab>> KING_CRAB = ENTITY_TYPES.register(
            KingCrab.ID, () -> EntityType.Builder.of(KingCrab::new, WATER_BENTHIC)
                    .sized(KingCrab.WIDTH, KingCrab.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + KingCrab.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<SeaUrchin>> SEA_URCHIN = ENTITY_TYPES.register(
            SeaUrchin.ID, () -> EntityType.Builder.of(SeaUrchin::new, WATER_BENTHIC)
                    .sized(SeaUrchin.WIDTH, SeaUrchin.HEIGHT).clientTrackingRange(4)
                    .build(AquaticExpansion.MOD_ID + ":" + SeaUrchin.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<SteelHarpoon>> STEEL_HARPOON = ENTITY_TYPES.register(
            "steel_harpoon", () -> EntityType.Builder.<SteelHarpoon>of(SteelHarpoon::new, MobCategory.MISC)
                    .sized(.16F, .16F).clientTrackingRange(8).updateInterval(1)
                    .build(AquaticExpansion.MOD_ID + ":steel_harpoon"));
    public static final DeferredHolder<EntityType<?>, EntityType<HarpoonProjectile>> HARPOON = ENTITY_TYPES.register(
            HarpoonProjectile.ID, () -> EntityType.Builder.<HarpoonProjectile>of(HarpoonProjectile::new, MobCategory.MISC)
                    .sized(EntityType.TRIDENT.getWidth(), EntityType.TRIDENT.getHeight())
                    .clientTrackingRange(4).updateInterval(2)
                    .build(AquaticExpansion.MOD_ID + ":" + HarpoonProjectile.ID));
    public static final DeferredHolder<EntityType<?>, EntityType<DragonFangArrow>> DRAGON_FANG_ARROW = ENTITY_TYPES.register(
            DragonFangArrow.ID, () -> EntityType.Builder.<DragonFangArrow>of(DragonFangArrow::new, MobCategory.MISC)
                    .sized(EntityType.ARROW.getWidth(), EntityType.ARROW.getHeight())
                    .clientTrackingRange(EntityType.ARROW.clientTrackingRange()).updateInterval(EntityType.ARROW.updateInterval())
                    .build(AquaticExpansion.MOD_ID + ":" + DragonFangArrow.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<DrownedFisherman>> DROWNED_FISHERMAN = ENTITY_TYPES.register(
            DrownedFisherman.ID,
            () -> EntityType.Builder.of(DrownedFisherman::new, MobCategory.MONSTER)
                    .sized(EntityType.DROWNED.getWidth(), EntityType.DROWNED.getHeight())
                    .eyeHeight(EntityType.DROWNED.getDimensions().eyeHeight())
                    .clientTrackingRange(EntityType.DROWNED.clientTrackingRange())
                    .build(AquaticExpansion.MOD_ID + ":" + DrownedFisherman.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<DrownedSailor>> DROWNED_SAILOR = ENTITY_TYPES.register(
            DrownedSailor.ID, () -> EntityType.Builder.of(DrownedSailor::new, MobCategory.MONSTER)
                    .sized(EntityType.DROWNED.getWidth(), EntityType.DROWNED.getHeight())
                    .eyeHeight(EntityType.DROWNED.getDimensions().eyeHeight())
                    .clientTrackingRange(EntityType.DROWNED.clientTrackingRange())
                    .build(AquaticExpansion.MOD_ID + ":" + DrownedSailor.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<DrownedCaptain>> DROWNED_CAPTAIN = ENTITY_TYPES.register(
            DrownedCaptain.ID, () -> EntityType.Builder.of(DrownedCaptain::new, MobCategory.MONSTER)
                    .sized(EntityType.DROWNED.getWidth() * DrownedCaptain.SIZE_SCALE,
                            EntityType.DROWNED.getHeight() * DrownedCaptain.SIZE_SCALE)
                    .eyeHeight(EntityType.DROWNED.getDimensions().eyeHeight() * DrownedCaptain.SIZE_SCALE)
                    .clientTrackingRange(EntityType.DROWNED.clientTrackingRange())
                    .build(AquaticExpansion.MOD_ID + ":" + DrownedCaptain.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<Glyde>> GLYDE = ENTITY_TYPES.register(Glyde.ID,
            () -> EntityType.Builder.of(Glyde::new, MobCategory.MONSTER)
                    .sized(1.5F, 3.125F).clientTrackingRange(8).build(AquaticExpansion.MOD_ID + ":" + Glyde.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<SkeletonFish>> SKELETON_FISH = ENTITY_TYPES.register(SkeletonFish.ID,
            () -> EntityType.Builder.of(SkeletonFish::new, MobCategory.MONSTER)
                    .sized(0.9F, 0.55F).clientTrackingRange(8).build(AquaticExpansion.MOD_ID + ":" + SkeletonFish.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<GlydeJellyfish>> GLYDE_JELLYFISH = ENTITY_TYPES.register(GlydeJellyfish.ID,
            () -> EntityType.Builder.<GlydeJellyfish>of(GlydeJellyfish::new, MobCategory.MISC)
                    .sized(0.375F, 0.375F).clientTrackingRange(6).updateInterval(1)
                    .build(AquaticExpansion.MOD_ID + ":" + GlydeJellyfish.ID));

    public static final DeferredHolder<EntityType<?>, EntityType<FlintlockPellet>> GRAPESHOT_PROJECTILE =
            registerPellet(FlintlockPellet.GRAPESHOT_ID, 0.088F);
    public static final DeferredHolder<EntityType<?>, EntityType<FlintlockPellet>> BARNACLE_SHOT =
            registerPellet(FlintlockPellet.BARNACLE_ID, 0.105F);

    public static final DeferredHolder<EntityType<?>, EntityType<FlintlockPellet>> SLUG_PROJECTILE = registerPellet("slug_projectile", 0.088F);
    public static final DeferredHolder<EntityType<?>, EntityType<MakoEntity>> MAKO = ENTITY_TYPES.register("mako_01",
            () -> EntityType.Builder.<MakoEntity>of(MakoEntity::new, MobCategory.MISC)
                    .sized(2.0F, 4.0F).clientTrackingRange(12).updateInterval(1)
                    .build(AquaticExpansion.MOD_ID + ":mako_01"));
    public static final DeferredHolder<EntityType<?>, EntityType<SpiritTrident>> SPIRIT_TRIDENT = ENTITY_TYPES.register("spirit_trident",
            () -> EntityType.Builder.<SpiritTrident>of(SpiritTrident::new, MobCategory.MISC)
                    .sized(0.22F, 0.22F).clientTrackingRange(8).updateInterval(1)
                    .build(AquaticExpansion.MOD_ID + ":spirit_trident"));
    public static final DeferredHolder<EntityType<?>, EntityType<Wavefront>> WAVEBREAKER_WAVE = ENTITY_TYPES.register("wavebreaker_wave",
            () -> EntityType.Builder.<Wavefront>of(Wavefront::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F).clientTrackingRange(8).updateInterval(20)
                    .build(AquaticExpansion.MOD_ID + ":wavebreaker_wave"));
    public static final DeferredHolder<EntityType<?>, EntityType<CoralBubbleProjectile>> CORAL_BUBBLE_COLUMN =
            ENTITY_TYPES.register(CoralBubbleProjectile.ID, () -> EntityType.Builder
                    .<CoralBubbleProjectile>of(CoralBubbleProjectile::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F).clientTrackingRange(6).updateInterval(1).setShouldReceiveVelocityUpdates(false)
                    .build(AquaticExpansion.MOD_ID + ":" + CoralBubbleProjectile.ID));

    private static DeferredHolder<EntityType<?>, EntityType<FlintlockPellet>> registerPellet(String id, float size) {
        return ENTITY_TYPES.register(id,
                () -> EntityType.Builder.<FlintlockPellet>of(FlintlockPellet::new, MobCategory.MISC)
                        .sized(size, size).clientTrackingRange(5).updateInterval(2).setShouldReceiveVelocityUpdates(false)
                        .build(AquaticExpansion.MOD_ID + ":" + id));
    }

    private ModEntityTypes() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
        modEventBus.addListener(ModEntityTypes::registerAttributes);
        modEventBus.addListener(ModEntityTypes::registerSpawnPlacements);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(MACKEREL.get(), Mackerel.createAttributes().build());
        event.put(HAIRTAIL.get(), Hairtail.createAttributes().build());
        event.put(SKIPJACK_TUNA.get(), SkipjackTuna.createAttributes().build());
        event.put(FLASHLIGHT_FISH.get(), FlashlightFish.createAttributes().build());
        event.put(COELACANTH.get(), Coelacanth.createAttributes().build());
        event.put(CATFISH.get(), Catfish.createAttributes().build());
        event.put(STURGEON.get(), Sturgeon.createAttributes().build());
        event.put(SAILFISH.get(), Sailfish.createAttributes().build());
        event.put(TUNA.get(), Tuna.createAttributes().build());
        event.put(ANTARCTIC_TOOTHFISH.get(), AntarcticToothfish.createAttributes().build());
        event.put(MARINE_ANGELFISH.get(), MarineAngelfish.createAttributes().build());
        event.put(SEA_BREAM.get(), SeaBream.createAttributes().build());
        event.put(PARROTFISH.get(), Parrotfish.createAttributes().build());
        event.put(GROUPER.get(), Grouper.createAttributes().build());
        event.put(GIANT_GROUPER.get(), GiantGrouper.createAttributes().build());
        event.put(CHIMAERA.get(), Chimaera.createAttributes().build());
        event.put(HUMPHEAD_WRASSE.get(), HumpheadWrasse.createAttributes().build());
        event.put(BLACKTIP_REEF_SHARK.get(), BlacktipReefShark.createAttributes().build());
        event.put(LEOPARD_SHARK.get(), LeopardShark.createAttributes().build());
        event.put(SPOTTED_JELLYFISH.get(), Species.SPOTTED.attributes());
        event.put(IMMORTAL_JELLYFISH.get(), Species.IMMORTAL.attributes());
        event.put(LIONS_MANE_JELLYFISH.get(), Species.LIONS_MANE.attributes());
        event.put(GIANT_PHANTOM_JELLYFISH.get(), Species.GIANT_PHANTOM.attributes());
        event.put(TIGER_SHARK.get(), TigerShark.createAttributes().build());
        event.put(SHORTFIN_MAKO_SHARK.get(), ShortfinMakoShark.createAttributes().build());
        event.put(SLEEPER_SHARK.get(), SleeperShark.createAttributes().build());
        event.put(SEA_DRAKE.get(), SeaDrake.createAttributes().build());
        event.put(BARRACUDA.get(), Barracuda.createAttributes().build());
        event.put(CUTTLEFISH.get(), Cuttlefish.createAttributes().build());
        event.put(ANGLERFISH.get(), Anglerfish.createAttributes().build());
        event.put(LIONFISH.get(), Lionfish.createAttributes().build());
        event.put(SWIMMING_CRAB.get(), BurrowingCrab.attributes(4, 0.0575).build());
        event.put(BROWN_CRAB.get(), BurrowingCrab.attributes(6, 0.045).build());
        event.put(KING_CRAB.get(), KingCrab.createAttributes().build());
        event.put(SEA_URCHIN.get(), SeaUrchin.createAttributes().build());
        event.put(DROWNED_FISHERMAN.get(), Drowned.createAttributes().build());
        event.put(DROWNED_SAILOR.get(), Drowned.createAttributes().build());
        event.put(DROWNED_CAPTAIN.get(), DrownedCaptain.createAttributes().build());
        event.put(GLYDE.get(), Glyde.createAttributes().build());
        event.put(SKELETON_FISH.get(), SkeletonFish.createAttributes().build());
    }

    private static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(SKELETON_FISH.get(), SpawnPlacementTypes.IN_WATER, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                SkeletonFish::checkSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(EntityType.COD, ModEntityTypes::checkPelagicWaterSpawn, RegisterSpawnPlacementsEvent.Operation.OR);
        event.register(EntityType.DOLPHIN, ModEntityTypes::checkPelagicWaterSpawn, RegisterSpawnPlacementsEvent.Operation.OR);
        event.register(MACKEREL.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ModEntityTypes::checkPelagicOrSurfaceWaterSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SKIPJACK_TUNA.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ModEntityTypes::checkPelagicOrSurfaceWaterSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(FLASHLIGHT_FISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FlashlightFish::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(COELACANTH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Coelacanth::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(CATFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Catfish::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(STURGEON.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Sturgeon::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SAILFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ModEntityTypes::checkPelagicOrSurfaceWaterSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(TUNA.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> checkPelagicOrSurfaceWaterSpawn(type, level, reason, pos, random)
                        && Tuna.hasOpenWater(level, pos),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ANTARCTIC_TOOTHFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, AntarcticToothfish::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(HAIRTAIL.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Hairtail::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(MARINE_ANGELFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, WaterAnimal::checkSurfaceWaterAnimalSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SEA_BREAM.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, SeaBream::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(PARROTFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Parrotfish::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(GROUPER.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (type, level, reason, pos, random) ->
                        level.getFluidState(pos).is(FluidTags.WATER)
                        && level.getFluidState(pos.above()).is(FluidTags.WATER)
                        && level.getFluidState(pos.below()).is(FluidTags.WATER),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(HUMPHEAD_WRASSE.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (type, level, reason, pos, random) ->
                        level.getFluidState(pos).is(FluidTags.WATER)
                        && level.getFluidState(pos.above()).is(FluidTags.WATER)
                        && level.getFluidState(pos.below()).is(FluidTags.WATER),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(GIANT_GROUPER.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, GiantGrouper::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(CHIMAERA.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Chimaera::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(BLACKTIP_REEF_SHARK.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlacktipReefShark::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(LEOPARD_SHARK.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, LeopardShark::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SPOTTED_JELLYFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Species.SPOTTED::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(IMMORTAL_JELLYFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Species.IMMORTAL::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(LIONS_MANE_JELLYFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Species.LIONS_MANE::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(GIANT_PHANTOM_JELLYFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Species.GIANT_PHANTOM::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SLEEPER_SHARK.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, SleeperShark::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SEA_DRAKE.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, SeaDrake::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SHORTFIN_MAKO_SHARK.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (type, level, reason, pos, random) ->
                        level.getFluidState(pos).is(FluidTags.WATER)
                        && level.getFluidState(pos.above()).is(FluidTags.WATER)
                        && level.getFluidState(pos.below()).is(FluidTags.WATER),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(TIGER_SHARK.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (type, level, reason, pos, random) ->
                        level.getFluidState(pos).is(FluidTags.WATER)
                        && level.getFluidState(pos.above()).is(FluidTags.WATER)
                        && level.getFluidState(pos.below()).is(FluidTags.WATER),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(BARRACUDA.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Barracuda::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(CUTTLEFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Cuttlefish::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ANGLERFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Anglerfish::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(LIONFISH.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, WaterAnimal::checkSurfaceWaterAnimalSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SWIMMING_CRAB.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.OCEAN_FLOOR, BurrowingCrab::checkSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(BROWN_CRAB.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.OCEAN_FLOOR, BurrowingCrab::checkSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(KING_CRAB.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.OCEAN_FLOOR, KingCrab::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(SEA_URCHIN.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.OCEAN_FLOOR, SeaUrchin::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(GLYDE.get(), SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Glyde::checkSurfaceSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
        registerDrownedPlacement(event, DROWNED_FISHERMAN.get());
        registerDrownedPlacement(event, DROWNED_SAILOR.get());
    }

    private static boolean checkPelagicOrSurfaceWaterSpawn(EntityType<? extends WaterAnimal> type, LevelAccessor level,
                                                           MobSpawnType reason, BlockPos pos, RandomSource random) {
        return WaterAnimal.checkSurfaceWaterAnimalSpawnRules(type, level, reason, pos, random)
                || checkPelagicWaterSpawn(type, level, reason, pos, random);
    }

    private static boolean checkPelagicWaterSpawn(EntityType<? extends WaterAnimal> type, LevelAccessor level,
                                                  MobSpawnType reason, BlockPos pos, RandomSource random) {
        // NaturalSpawner already rolls the altitude chance once for the entire pack.
        return reason == MobSpawnType.NATURAL && pos.getY() >= 17
                && level instanceof ServerLevel server && server.dimension() == Level.OVERWORLD
                && level.getBiome(pos).is(PelagicBiomes.PELAGIC_OCEAN)
                && level.getFluidState(pos).is(FluidTags.WATER)
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER);
    }

    private static <T extends Drowned> void registerDrownedPlacement(RegisterSpawnPlacementsEvent event, EntityType<T> type) {
        event.register(type, SpawnPlacements.getPlacementType(EntityType.DROWNED),
                SpawnPlacements.getHeightmapType(EntityType.DROWNED),
                (candidate, level, reason, pos, random) ->
                        Drowned.checkDrownedSpawnRules(EntityType.DROWNED, level, reason, pos, random),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
