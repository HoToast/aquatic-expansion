package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoAttachment;
import aquaticexpansion.mako.ChassisItem;
import aquaticexpansion.mako.MakoArmItem;
import aquaticexpansion.mako.MakoArmAction;
import aquaticexpansion.industry.CombustibleIceItem;
import aquaticexpansion.industry.Supply;
import aquaticexpansion.industry.TankItem;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.MarineAngelfish;
import aquaticexpansion.entity.fish.SeaBream;
import aquaticexpansion.item.CoralSwordItem;
import aquaticexpansion.item.RumItem;
import aquaticexpansion.item.CutlassItem;
import aquaticexpansion.item.DragonFangArrowItem;
import aquaticexpansion.item.DrakeskinArmorItem;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.FlintlockType;
import aquaticexpansion.item.HarpoonCrossbowItem;
import aquaticexpansion.item.HarpoonItem;
import aquaticexpansion.item.SteelHarpoonItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.item.MarineFishSpawnEggItem;
import aquaticexpansion.item.ParrotfishBucketItem;
import aquaticexpansion.item.ReefFishBucketItem;
import aquaticexpansion.item.PressureSuitArmorMaterial;
import aquaticexpansion.item.SeaPlatinumArmorMaterial;
import aquaticexpansion.item.SeaPlatinumTier;
import aquaticexpansion.item.SeaUrchinBucketItem;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, AquaticExpansion.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AquaticExpansion.MOD_ID);

    public static final RegistryObject<BlockItem> COMBUSTIBLE_ICE_ORE = registerBlockItem(ModBlocks.COMBUSTIBLE_ICE_ORE);
    public static final RegistryObject<BlockItem> DEEPSLATE_COMBUSTIBLE_ICE_ORE =
            registerBlockItem(ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE);
    public static final RegistryObject<BlockItem> SEA_PLATINUM_ORE = registerBlockItem(ModBlocks.SEA_PLATINUM_ORE);
    public static final RegistryObject<BlockItem> DEEPSLATE_SEA_PLATINUM_ORE =
            registerBlockItem(ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE);
    public static final RegistryObject<BlockItem> SEA_PLATINUM_BLOCK = registerBlockItem(ModBlocks.SEA_PLATINUM_BLOCK);
    public static final RegistryObject<BlockItem> OIL_REFINERY = ITEMS.register("oil_refinery",
            () -> new BlockItem(ModBlocks.OIL_REFINERY.get(), new Item.Properties().stacksTo(1)));
    public static final RegistryObject<BlockItem> AIR_COMPRESSOR = registerBlockItem(ModBlocks.AIR_COMPRESSOR);
    public static final RegistryObject<Item> MAKO_BLUEPRINT = ITEMS.register("mako_01_blueprint",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> CONTROL_CORE = ITEMS.register("control_core",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MAKO_CHASSIS = ITEMS.register("mako_01_chassis", ChassisItem::new);
    public static final RegistryObject<Item> MAKO_STANDARD_ARM = ITEMS.register(
            "mako_01_standard_arm", () -> new MakoArmItem("standard", false, MakoArmAction.PUNCH));
    public static final RegistryObject<Item> MAKO_HYDRAULIC_CLAW_ARM = ITEMS.register(
            "mako_01_hydraulic_claw_arm", () -> new MakoArmItem("hydraulic_claw", false, MakoArmAction.INTERACT));
    public static final RegistryObject<Item> MAKO_DRILL_ARM = ITEMS.register(
            "mako_01_drill_arm", () -> new MakoArmItem("drill", false, MakoArmAction.DRILL_START, MakoArmAction.DRILL_LOOP, MakoArmAction.DRILL_STOP));
    public static final RegistryObject<Item> MAKO_ALLOY_BLADE_ARM = ITEMS.register(
            "mako_01_alloy_blade_arm", () -> new MakoArmItem("alloy_blade", false, MakoArmAction.SLASH));
    public static final RegistryObject<Item> MAKO_TURBO_THRUSTER = ITEMS.register(
            "mako_01_turbo_thruster", MakoAttachment.Turbo::new);
    public static final RegistryObject<Item> MAKO_ARMOR_PLATING = ITEMS.register(
            "mako_01_armor_plating", () -> new MakoAttachment.Plating(false));
    public static final RegistryObject<Item> MAKO_FIREPROOF_ARMOR_PLATING = ITEMS.register(
            "mako_01_fireproof_armor_plating", () -> new MakoAttachment.Plating(true));
    public static final RegistryObject<Item> MAKO_AUTOCANNON_ARM = ITEMS.register(
            "mako_01_autocannon_arm", () -> new MakoArmItem("autocannon", true, MakoArmAction.FIRE_RECOIL));
    public static final RegistryObject<Item> STEEL_HARPOON = ITEMS.register(
            "steel_harpoon", SteelHarpoonItem::new);
    public static final RegistryObject<Item> FUEL_TANK = ITEMS.register("fuel_tank", () -> new TankItem(Supply.FUEL));
    public static final RegistryObject<Item> OXYGEN_TANK = ITEMS.register("oxygen_tank", () -> new TankItem(Supply.OXYGEN));
    public static final RegistryObject<Item> COMBUSTIBLE_ICE = ITEMS.register("combustible_ice", CombustibleIceItem::new);
    public static final RegistryObject<BlockItem> NAVAL_MINE = registerBlockItem(ModBlocks.NAVAL_MINE);
    public static final RegistryObject<BlockItem> NET_FENCE = registerBlockItem(ModBlocks.NET_FENCE);
    private static final List<RegistryObject<BlockItem>> WHITE_SAND_FAMILY =
            ModBlocks.WHITE_SAND_FAMILY.stream().map(ModItems::registerBlockItem).toList();
    private static final List<RegistryObject<BlockItem>> STEEL_FAMILY =
            ModBlocks.STEEL_FAMILY.stream().map(ModItems::registerBlockItem).toList();
    private static final List<RegistryObject<BlockItem>> DEEP_SEA_DECORATIONS =
            ModBlocks.DEEP_SEA_DECORATIONS.stream().map(ModItems::registerBlockItem).toList();
    public static final RegistryObject<Item> RAW_SEA_PLATINUM = ITEMS.register("raw_sea_platinum",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SEA_PLATINUM_INGOT = ITEMS.register("sea_platinum_ingot",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SEA_PLATINUM_NUGGET = ITEMS.register("sea_platinum_nugget",
            () -> new Item(new Item.Properties()));

    public static final RegistryObject<SwordItem> SEA_PLATINUM_SWORD = ITEMS.register("sea_platinum_sword",
            () -> new SwordItem(SeaPlatinumTier.INSTANCE, 3, -2.4F, new Item.Properties()));
    public static final RegistryObject<PickaxeItem> SEA_PLATINUM_PICKAXE = ITEMS.register("sea_platinum_pickaxe",
            () -> new PickaxeItem(SeaPlatinumTier.INSTANCE, 1, -2.8F, new Item.Properties()));
    public static final RegistryObject<AxeItem> SEA_PLATINUM_AXE = ITEMS.register("sea_platinum_axe",
            () -> new AxeItem(SeaPlatinumTier.INSTANCE, 5.0F, -3.0F, new Item.Properties()));
    public static final RegistryObject<ShovelItem> SEA_PLATINUM_SHOVEL = ITEMS.register("sea_platinum_shovel",
            () -> new ShovelItem(SeaPlatinumTier.INSTANCE, 1.5F, -3.0F, new Item.Properties()));
    public static final RegistryObject<HoeItem> SEA_PLATINUM_HOE = ITEMS.register("sea_platinum_hoe",
            () -> new HoeItem(SeaPlatinumTier.INSTANCE, -4, 0.0F, new Item.Properties()));

    public static final RegistryObject<ArmorItem> SEA_PLATINUM_HELMET =
            registerSeaPlatinumArmor("sea_platinum_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<ArmorItem> SEA_PLATINUM_CHESTPLATE =
            registerSeaPlatinumArmor("sea_platinum_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<ArmorItem> SEA_PLATINUM_LEGGINGS =
            registerSeaPlatinumArmor("sea_platinum_leggings", ArmorItem.Type.LEGGINGS);
    public static final RegistryObject<ArmorItem> SEA_PLATINUM_BOOTS =
            registerSeaPlatinumArmor("sea_platinum_boots", ArmorItem.Type.BOOTS);
    public static final RegistryObject<ArmorItem> PRESSURE_SUIT = ITEMS.register("pressure_suit",
            () -> new ArmorItem(PressureSuitArmorMaterial.INSTANCE, ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> DRAGON_FANG = ITEMS.register("dragon_fang", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SEA_DRAKE_HIDE = ITEMS.register("sea_drake_hide", () -> new Item(new Item.Properties()));
    public static final RegistryObject<DragonFangArrowItem> DRAGON_FANG_ARROW =
            ITEMS.register("dragon_fang_arrow", DragonFangArrowItem::new);
    public static final RegistryObject<DrakeskinArmorItem> DRAKESKIN_HELMET = ITEMS.register("drakeskin_helmet",
            () -> new DrakeskinArmorItem(ArmorItem.Type.HELMET));
    public static final RegistryObject<DrakeskinArmorItem> DRAKESKIN_CHESTPLATE = ITEMS.register("drakeskin_chestplate",
            () -> new DrakeskinArmorItem(ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<DrakeskinArmorItem> DRAKESKIN_LEGGINGS = ITEMS.register("drakeskin_leggings",
            () -> new DrakeskinArmorItem(ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<DrakeskinArmorItem> DRAKESKIN_BOOTS = ITEMS.register("drakeskin_boots",
            () -> new DrakeskinArmorItem(ArmorItem.Type.BOOTS));

    public static final RegistryObject<Item> COOKED_TROPICAL_FISH = ITEMS.register("cooked_tropical_fish",
            () -> fishFood(4, 4.8F));
    public static final RegistryObject<RumItem> RUM = ITEMS.register("rum", RumItem::new);
    public static final RegistryObject<ItemNameBlockItem> RAW_OYSTER = ITEMS.register("raw_oyster",
            () -> new ItemNameBlockItem(ModBlocks.OYSTER_CLUSTER.get(), new Item.Properties()
                    .food(new FoodProperties.Builder().nutrition(2).saturationMod(0.1F).build())));
    public static final RegistryObject<Item> COOKED_OYSTER = ITEMS.register("cooked_oyster",
            () -> fishFood(4, 4.0F));

    public static final RegistryObject<Item> RAW_MACKEREL = ITEMS.register("raw_mackerel",
            () -> fishFood(2, 0.3F));
    public static final RegistryObject<Item> RAW_CATFISH = ITEMS.register("raw_catfish",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_CATFISH = ITEMS.register("cooked_catfish",
            () -> fishFood(8, 9.6F));
    public static final RegistryObject<MobBucketItem> CATFISH_BUCKET = ITEMS.register("catfish_bucket",
            () -> new MobBucketItem(ModEntityTypes.CATFISH, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ForgeSpawnEggItem> CATFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.CATFISH, 0x52686C, 0xB7C1B6);
    public static final RegistryObject<Item> RAW_STURGEON = ITEMS.register("raw_sturgeon",
            () -> fishFood(4, 1.6F));
    public static final RegistryObject<Item> COOKED_STURGEON = ITEMS.register("cooked_sturgeon",
            () -> fishFood(10, 16.0F));
    public static final RegistryObject<Item> CAVIAR = ITEMS.register("caviar",
            () -> fishFood(4, 9.6F));
    public static final RegistryObject<MobBucketItem> STURGEON_BUCKET = ITEMS.register("sturgeon_bucket",
            () -> new MobBucketItem(ModEntityTypes.STURGEON, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ForgeSpawnEggItem> STURGEON_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.STURGEON, 0x626C65, 0xD1CEBA);
    public static final RegistryObject<Item> RAW_SEA_BREAM = ITEMS.register("raw_sea_bream",
            () -> fishFood(2, 0.8F));
    public static final RegistryObject<Item> COOKED_SEA_BREAM = ITEMS.register("cooked_sea_bream",
            () -> fishFood(6, 6 * 0.8F * 2));
    public static final RegistryObject<Item> FISH_FOOD = ITEMS.register("fish_food",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<MobBucketItem> SEA_BREAM_BUCKET = ITEMS.register("sea_bream_bucket",
            () -> new ReefFishBucketItem(ModEntityTypes.SEA_BREAM, SeaBream.VARIANTS,
                    new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ForgeSpawnEggItem> SEA_BREAM_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SEA_BREAM, 0xB75F69, 0x97CADA);
    public static final RegistryObject<Item> RAW_PARROTFISH = ITEMS.register("raw_parrotfish",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_PARROTFISH = ITEMS.register("cooked_parrotfish",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(7).saturationMod(0.6F).build())));
    public static final RegistryObject<Item> PARROTFISH_DROPPINGS = ITEMS.register("parrotfish_droppings",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<ParrotfishBucketItem> PARROTFISH_BUCKET = ITEMS.register("parrotfish_bucket",
            () -> new ParrotfishBucketItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ForgeSpawnEggItem> PARROTFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.PARROTFISH, 0x3A8B78, 0xD98F9F);
    public static final RegistryObject<Item> COOKED_MACKEREL = ITEMS.register("cooked_mackerel",
            () -> fishFood(5, 8.0F));
    public static final RegistryObject<MobBucketItem> MACKEREL_BUCKET = ITEMS.register("mackerel_bucket",
            () -> new MobBucketItem(ModEntityTypes.MACKEREL, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_SKIPJACK_TUNA = ITEMS.register("raw_skipjack_tuna",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_SKIPJACK_TUNA = ITEMS.register("cooked_skipjack_tuna",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(8)
                    .saturationMod(0.8F).build())));
    public static final RegistryObject<Item> SAILFISH_FILLET = ITEMS.register("sailfish_fillet",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_SAILFISH_FILLET = ITEMS.register("cooked_sailfish_fillet",
            () -> fishFood(8, 12.8F));
    public static final RegistryObject<Item> RAW_TUNA_STEAK = ITEMS.register("raw_tuna_steak",
            () -> fishFood(4, 1.6F));
    public static final RegistryObject<Item> COOKED_TUNA_STEAK = ITEMS.register("cooked_tuna_steak",
            () -> fishFood(8, 12.8F));
    public static final RegistryObject<Item> SAILFISH_FIN = ITEMS.register("sailfish_fin",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> FISH_MAW = ITEMS.register("fish_maw",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> TOOTHFISH_FILLET = ITEMS.register("toothfish_fillet",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_TOOTHFISH_FILLET = ITEMS.register("cooked_toothfish_fillet",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(8)
                    .saturationMod(0.8F).build())));
    public static final RegistryObject<MobBucketItem> SKIPJACK_TUNA_BUCKET = ITEMS.register("skipjack_tuna_bucket",
            () -> new MobBucketItem(ModEntityTypes.SKIPJACK_TUNA, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> FLASHLIGHT_FISH = ITEMS.register("flashlight_fish",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<MobBucketItem> FLASHLIGHT_FISH_BUCKET = ITEMS.register("flashlight_fish_bucket",
            () -> new MobBucketItem(ModEntityTypes.FLASHLIGHT_FISH, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> COELACANTH = ITEMS.register("coelacanth",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<MobBucketItem> COELACANTH_BUCKET = ITEMS.register("coelacanth_bucket",
            () -> new MobBucketItem(ModEntityTypes.COELACANTH, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_HAIRTAIL = ITEMS.register("raw_hairtail",
            () -> new Item(new Item.Properties().food(fishFoodProperties(3, 0.6F)
                    .effect(() -> new MobEffectInstance(MobEffects.CONFUSION, 15 * 20), 1.0F).build())));
    public static final RegistryObject<Item> COOKED_HAIRTAIL = ITEMS.register("cooked_hairtail",
            () -> fishFood(8, 11.2F));
    public static final RegistryObject<MobBucketItem> HAIRTAIL_BUCKET = ITEMS.register("hairtail_bucket",
            () -> new MobBucketItem(ModEntityTypes.HAIRTAIL, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_MARINE_ANGELFISH = ITEMS.register("raw_marine_angelfish",
            () -> nauseatingFishFood(2, 0.4F, 15 * 20));
    public static final RegistryObject<Item> COOKED_MARINE_ANGELFISH = ITEMS.register("cooked_marine_angelfish",
            () -> fishFood(5, 6.0F));
    public static final RegistryObject<MobBucketItem> MARINE_ANGELFISH_BUCKET = ITEMS.register("marine_angelfish_bucket",
            () -> new ReefFishBucketItem(ModEntityTypes.MARINE_ANGELFISH, MarineAngelfish.VARIANTS,
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_GROUPER = ITEMS.register("raw_grouper",
            () -> nauseatingFishFood(3, 1.2F, 30 * 20));
    public static final RegistryObject<Item> COOKED_GROUPER = ITEMS.register("cooked_grouper",
            () -> fishFood(10, 16.0F));
    public static final RegistryObject<Item> RAW_GROUPER_FILLET = ITEMS.register("raw_grouper_fillet",
            () -> nauseatingFishFood(2, 0.3F, 10 * 20));
    public static final RegistryObject<Item> COOKED_GROUPER_FILLET = ITEMS.register("cooked_grouper_fillet",
            () -> fishFood(6, 9.6F));
    public static final RegistryObject<MobBucketItem> GROUPER_BUCKET = ITEMS.register("grouper_bucket",
            () -> new ReefFishBucketItem(ModEntityTypes.GROUPER, Grouper.VARIANTS,
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<MobBucketItem> BLACKTIP_REEF_SHARK_BUCKET = ITEMS.register(
            "blacktip_reef_shark_bucket", () -> new MobBucketItem(ModEntityTypes.BLACKTIP_REEF_SHARK,
                    () -> Fluids.WATER, () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<MobBucketItem> LEOPARD_SHARK_BUCKET = ITEMS.register(
            "leopard_shark_bucket", () -> new MobBucketItem(ModEntityTypes.LEOPARD_SHARK,
                    () -> Fluids.WATER, () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<MobBucketItem> SPOTTED_JELLYFISH_BUCKET = ITEMS.register(
            "spotted_jellyfish_bucket", () -> new MobBucketItem(ModEntityTypes.SPOTTED_JELLYFISH,
                    () -> Fluids.WATER, () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<MobBucketItem> IMMORTAL_JELLYFISH_BUCKET = ITEMS.register(
            "immortal_jellyfish_bucket", () -> new MobBucketItem(ModEntityTypes.IMMORTAL_JELLYFISH,
                    () -> Fluids.WATER, () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_SHARK_STEAK = ITEMS.register("raw_shark_steak",
            () -> fishFood(2, 0.4F));
    public static final RegistryObject<Item> COOKED_SHARK_STEAK = ITEMS.register("cooked_shark_steak",
            () -> fishFood(7, 9.6F));
    public static final RegistryObject<Item> SHARK_TOOTH = ITEMS.register("shark_tooth",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> RAW_BARRACUDA = ITEMS.register("raw_barracuda",
            () -> nauseatingFishFood(3, 0.6F, 15 * 20));
    public static final RegistryObject<Item> COOKED_BARRACUDA = ITEMS.register("cooked_barracuda",
            () -> fishFood(9, 12.8F));
    public static final RegistryObject<Item> RAW_CUTTLEFISH = ITEMS.register("raw_cuttlefish",
            () -> fishFood(1, 0.2F));
    public static final RegistryObject<Item> COOKED_CUTTLEFISH = ITEMS.register("cooked_cuttlefish",
            () -> fishFood(5, 6.0F));
    public static final RegistryObject<Item> CUTTLEBONE = ITEMS.register("cuttlebone",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> BOUNCING_JELLYFISH = ITEMS.register("bouncing_jellyfish",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<MobBucketItem> CUTTLEFISH_BUCKET = ITEMS.register("cuttlefish_bucket",
            () -> new MobBucketItem(ModEntityTypes.CUTTLEFISH, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> RAW_ANGLERFISH = ITEMS.register("raw_anglerfish",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_ANGLERFISH = ITEMS.register("cooked_anglerfish",
            () -> fishFood(8, 12.8F));
    public static final RegistryObject<Item> ANGLERFISH_LIVER = ITEMS.register("anglerfish_liver",
            () -> fishFood(8, 14.4F));
    public static final RegistryObject<MobBucketItem> ANGLERFISH_BUCKET = ITEMS.register("anglerfish_bucket",
            () -> new MobBucketItem(ModEntityTypes.ANGLERFISH, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> RAW_LIONFISH = ITEMS.register("raw_lionfish",
            () -> new Item(new Item.Properties().food(fishFoodProperties(2, 0.4F)
                    .effect(() -> new MobEffectInstance(MobEffects.POISON, 300), 1.0F)
                    .effect(() -> new MobEffectInstance(MobEffects.CONFUSION, 300), 1.0F).build())));
    public static final RegistryObject<Item> COOKED_LIONFISH = ITEMS.register("cooked_lionfish",
            () -> fishFood(6, 9.6F));
    public static final RegistryObject<MobBucketItem> LIONFISH_BUCKET = ITEMS.register("lionfish_bucket",
            () -> new MobBucketItem(ModEntityTypes.LIONFISH, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_SWIMMING_CRAB = ITEMS.register("raw_swimming_crab",
            () -> fishFood(2, 0.4F));
    public static final RegistryObject<Item> COOKED_SWIMMING_CRAB = ITEMS.register("cooked_swimming_crab",
            () -> fishFood(6, 7.2F));
    public static final RegistryObject<MobBucketItem> SWIMMING_CRAB_BUCKET = ITEMS.register("swimming_crab_bucket",
            () -> new MobBucketItem(ModEntityTypes.SWIMMING_CRAB, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ForgeSpawnEggItem> SWIMMING_CRAB_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SWIMMING_CRAB, 0x415F5B, 0xA0B09A);

    public static final RegistryObject<Item> RAW_BROWN_CRAB = ITEMS.register("raw_brown_crab",
            () -> fishFood(3, 0.6F));
    public static final RegistryObject<Item> COOKED_BROWN_CRAB = ITEMS.register("cooked_brown_crab",
            () -> fishFood(7, 8.4F));
    public static final RegistryObject<MobBucketItem> BROWN_CRAB_BUCKET = ITEMS.register("brown_crab_bucket",
            () -> new MobBucketItem(ModEntityTypes.BROWN_CRAB, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ForgeSpawnEggItem> BROWN_CRAB_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.BROWN_CRAB, 0x65483A, 0xB88160);

    public static final RegistryObject<Item> RAW_KING_CRAB_LEG = ITEMS.register("raw_king_crab_leg",
            () -> fishFood(2, 0.4F));
    public static final RegistryObject<Item> COOKED_KING_CRAB_LEG = ITEMS.register("cooked_king_crab_leg",
            () -> fishFood(5, 6.0F));
    public static final RegistryObject<MobBucketItem> KING_CRAB_BUCKET = ITEMS.register("king_crab_bucket",
            () -> new MobBucketItem(ModEntityTypes.KING_CRAB, () -> Fluids.WATER,
                    () -> SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RAW_SEA_URCHIN = ITEMS.register("raw_sea_urchin",
            () -> fishFood(2, 0.4F));
    public static final RegistryObject<Item> COOKED_SEA_URCHIN = ITEMS.register("cooked_sea_urchin",
            () -> new Item(new Item.Properties().food(fishFoodProperties(5, 8.0F)
                    .effect(() -> new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300), 1.0F).build())));
    public static final RegistryObject<SeaUrchinBucketItem> SEA_URCHIN_BUCKET = ITEMS.register("sea_urchin_bucket",
            () -> new SeaUrchinBucketItem(new Item.Properties().stacksTo(1)));

    // Provisional values from the art handoff; the palettes are pending project approval.
    public static final RegistryObject<ForgeSpawnEggItem> MACKEREL_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.MACKEREL, 0x789EAB, 0x214553);
    public static final RegistryObject<ForgeSpawnEggItem> SKIPJACK_TUNA_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SKIPJACK_TUNA, 0xBBCDD5, 0x263650);
    public static final RegistryObject<ForgeSpawnEggItem> FLASHLIGHT_FISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.FLASHLIGHT_FISH, 0x262E39, 0x749D96);
    public static final RegistryObject<ForgeSpawnEggItem> COELACANTH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.COELACANTH, 0x344B68, 0xA4B6C2);
    public static final RegistryObject<ForgeSpawnEggItem> SAILFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SAILFISH, 0x284972, 0x78A9C8);
    public static final RegistryObject<ForgeSpawnEggItem> TUNA_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.TUNA, 0x193657, 0xB6CED8);
    public static final RegistryObject<ForgeSpawnEggItem> ANTARCTIC_TOOTHFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.ANTARCTIC_TOOTHFISH, 0x414644, 0xB7B2A4);
    public static final RegistryObject<ForgeSpawnEggItem> HAIRTAIL_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.HAIRTAIL, 0xD7E3E0, 0x586771);
    public static final RegistryObject<ForgeSpawnEggItem> MARINE_ANGELFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.MARINE_ANGELFISH, 0x263F69, 0xD4A94E);
    public static final RegistryObject<ForgeSpawnEggItem> GROUPER_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.GROUPER, 0x94523A, 0xDFB46B);
    public static final RegistryObject<ForgeSpawnEggItem> GIANT_GROUPER_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.GIANT_GROUPER, 0x514C43, 0x9BA48B);
    public static final RegistryObject<ForgeSpawnEggItem> CHIMAERA_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.CHIMAERA, 0x455957, 0xAAC7BF);
    public static final RegistryObject<ForgeSpawnEggItem> BLACKTIP_REEF_SHARK_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.BLACKTIP_REEF_SHARK, 0xA7B0B4, 0x262B2E);
    public static final RegistryObject<ForgeSpawnEggItem> LEOPARD_SHARK_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.LEOPARD_SHARK, 0xABA69B, 0x453E3A);
    public static final RegistryObject<ForgeSpawnEggItem> SPOTTED_JELLYFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SPOTTED_JELLYFISH, 0xF5C66B, 0xFFFBE5);
    public static final RegistryObject<ForgeSpawnEggItem> IMMORTAL_JELLYFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.IMMORTAL_JELLYFISH, 0xBCDFEA, 0xC34A43);
    public static final RegistryObject<ForgeSpawnEggItem> LIONS_MANE_JELLYFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.LIONS_MANE_JELLYFISH, 0xF89A41, 0x8F3024);
    public static final RegistryObject<ForgeSpawnEggItem> GIANT_PHANTOM_JELLYFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.GIANT_PHANTOM_JELLYFISH, 0x891F34, 0x3A0D29);
    public static final RegistryObject<ForgeSpawnEggItem> TIGER_SHARK_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.TIGER_SHARK, 0xA58B71, 0x543C31);
    public static final RegistryObject<ForgeSpawnEggItem> BARRACUDA_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.BARRACUDA, 0xA9BDB9, 0x394E53);
    public static final RegistryObject<ForgeSpawnEggItem> CUTTLEFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.CUTTLEFISH, 0x775D48, 0xE3C69C);
    public static final RegistryObject<ForgeSpawnEggItem> ANGLERFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.ANGLERFISH, 0x352C31, 0x55DDFB);
    public static final RegistryObject<ForgeSpawnEggItem> LIONFISH_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.LIONFISH, 0x914739, 0xF4E2C8);
    public static final RegistryObject<ForgeSpawnEggItem> KING_CRAB_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.KING_CRAB, 0xB47B54, 0xEFDBB9);
    public static final RegistryObject<ForgeSpawnEggItem> SEA_URCHIN_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SEA_URCHIN, 0x392C50, 0xA08CAB);

    public static final RegistryObject<ForgeSpawnEggItem> HUMPHEAD_WRASSE_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.HUMPHEAD_WRASSE, 0x2F8F87, 0xA4CB99);
    public static final RegistryObject<ForgeSpawnEggItem> SHORTFIN_MAKO_SHARK_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SHORTFIN_MAKO_SHARK, 0x213F61, 0xC7D3D3);
    public static final RegistryObject<ForgeSpawnEggItem> SLEEPER_SHARK_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SLEEPER_SHARK, 0x404A4B, 0xA5AEAA);
    public static final RegistryObject<ForgeSpawnEggItem> SEA_DRAKE_SPAWN_EGG =
            registerSpawnEgg(ModEntityTypes.SEA_DRAKE, 0x43596B, 0xE5E7DF);

    private static final Map<HarpoonVariant, RegistryObject<HarpoonItem>> HARPOONS = registerHarpoons();
    public static final RegistryObject<HarpoonCrossbowItem> HARPOON_CROSSBOW =
            ITEMS.register("harpoon_crossbow", HarpoonCrossbowItem::new);

    private static final RegistryObject<Item> CREATIVE_TAB_ICON =
            ITEMS.register("creative_tab_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<ForgeSpawnEggItem> DROWNED_FISHERMAN_SPAWN_EGG =
            ITEMS.register("drowned_fisherman_spawn_egg", () ->
                    new ForgeSpawnEggItem(ModEntityTypes.DROWNED_FISHERMAN, 0x62573E, 0x7EC5B3, new Item.Properties()));
    public static final RegistryObject<ForgeSpawnEggItem> DROWNED_SAILOR_SPAWN_EGG =
            ITEMS.register("drowned_sailor_spawn_egg", () ->
                    new ForgeSpawnEggItem(ModEntityTypes.DROWNED_SAILOR, 0x596C85, 0xC4BFA9, new Item.Properties()));
    public static final RegistryObject<ForgeSpawnEggItem> DROWNED_CAPTAIN_SPAWN_EGG =
            ITEMS.register("drowned_captain_spawn_egg", () ->
                    new ForgeSpawnEggItem(ModEntityTypes.DROWNED_CAPTAIN, 0x212F43, 0xAA8D58, new Item.Properties()));
    public static final RegistryObject<ForgeSpawnEggItem> GLYDE_SPAWN_EGG =
            ITEMS.register("glyde_spawn_egg", () ->
                    new ForgeSpawnEggItem(ModEntityTypes.GLYDE, 0x8449BC, 0xF2B2E1, new Item.Properties()));
    public static final RegistryObject<ForgeSpawnEggItem> SKELETON_FISH_SPAWN_EGG =
            ITEMS.register("skeleton_fish_spawn_egg", () ->
                    new ForgeSpawnEggItem(ModEntityTypes.SKELETON_FISH, 0x515B69, 0xA4D1C5, new Item.Properties()));

    public static final RegistryObject<Item> GRAPESHOT =
            ITEMS.register("grapeshot", () -> new Item(new Item.Properties()));
    public static final RegistryObject<FlintlockItem> FLINTLOCK_PISTOL = registerFlintlock(FlintlockType.PISTOL);
    public static final RegistryObject<FlintlockItem> BLUNDERBUSS = registerFlintlock(FlintlockType.BLUNDERBUSS);
    public static final RegistryObject<FlintlockItem> BARNACLE_FLINTLOCK = registerFlintlock(FlintlockType.BARNACLE);
    public static final RegistryObject<FlintlockItem> FLINTLOCK_RIFLE = registerFlintlock(FlintlockType.RIFLE);
    public static final RegistryObject<FlintlockItem> SPYGLASS_FLINTLOCK_RIFLE = registerFlintlock(FlintlockType.SCOPED_RIFLE);
    public static final RegistryObject<FlintlockItem> BAYONET_FLINTLOCK_RIFLE = registerFlintlock(FlintlockType.BAYONET_RIFLE);
    public static final RegistryObject<Item> SLUG = ITEMS.register("slug", () -> new Item(new Item.Properties()));

    public static final RegistryObject<CutlassItem> WOODEN_CUTLASS = registerCutlass("wooden_cutlass", Tiers.WOOD);
    public static final RegistryObject<CutlassItem> STONE_CUTLASS = registerCutlass("stone_cutlass", Tiers.STONE);
    public static final RegistryObject<CutlassItem> IRON_CUTLASS = registerCutlass("iron_cutlass", Tiers.IRON);
    public static final RegistryObject<CutlassItem> GOLDEN_CUTLASS = registerCutlass("golden_cutlass", Tiers.GOLD);
    public static final RegistryObject<CutlassItem> DIAMOND_CUTLASS = registerCutlass("diamond_cutlass", Tiers.DIAMOND);
    public static final RegistryObject<CutlassItem> SEA_PLATINUM_CUTLASS = ITEMS.register("sea_platinum_cutlass",
            () -> new CutlassItem(SeaPlatinumTier.INSTANCE, new Item.Properties()));
    public static final RegistryObject<CutlassItem> NETHERITE_CUTLASS = ITEMS.register("netherite_cutlass",
            () -> new CutlassItem(Tiers.NETHERITE, new Item.Properties().fireResistant()));
    public static final RegistryObject<CutlassItem> RUSTED_CUTLASS = ITEMS.register("rusted_cutlass", CutlassItem::rusted);
    public static final RegistryObject<CoralSwordItem> CORAL_SWORD =
            ITEMS.register("coral_sword", () -> new CoralSwordItem(false));
    public static final RegistryObject<CoralSwordItem> CURSED_CORAL_SWORD =
            ITEMS.register("cursed_coral_sword", () -> new CoralSwordItem(true));

    private static final RegistryObject<CreativeModeTab> AQUATIC_EXPANSION_TAB =
            CREATIVE_TABS.register(AquaticExpansion.MOD_ID, () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.aquatic_expansion"))
                    .icon(() -> CREATIVE_TAB_ICON.get().getDefaultInstance())
                    .displayItems(ModItems::displayAquaticExpansionItems)
                    .build());

    private ModItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        modEventBus.addListener(ModItems::addCreativeItems);
        modEventBus.addListener(ModItems::registerDispenserBehaviors);
        MinecraftForge.EVENT_BUS.addListener(ModItems::ignoreRetiredCrabBodies);
    }

    // Only obsolete body stacks expire. All retained crab items keep their original registry IDs.
    private static void ignoreRetiredCrabBodies(MissingMappingsEvent event) {
        for (var mapping : event.getMappings(Registries.ITEM, AquaticExpansion.MOD_ID)) {
            String path = mapping.getKey().getPath();
            if (path.equals("raw_king_crab_body") || path.equals("cooked_king_crab_body")) {
                mapping.ignore();
            }
        }
    }

    private static Map<HarpoonVariant, RegistryObject<HarpoonItem>> registerHarpoons() {
        var harpoons = new EnumMap<HarpoonVariant, RegistryObject<HarpoonItem>>(HarpoonVariant.class);
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            harpoons.put(variant, ITEMS.register(variant.itemId(), () -> new HarpoonItem(variant)));
        }
        return harpoons;
    }

    private static RegistryObject<FlintlockItem> registerFlintlock(FlintlockType type) {
        return ITEMS.register(type.id(), () -> new FlintlockItem(type));
    }

    private static RegistryObject<CutlassItem> registerCutlass(String id, Tier tier) {
        return ITEMS.register(id, () -> new CutlassItem(tier, new Item.Properties()));
    }

    public static HarpoonItem harpoon(HarpoonVariant variant) {
        return HARPOONS.get(variant).get();
    }

    private static void registerDispenserBehaviors(FMLCommonSetupEvent event) {
        event.enqueueWork(HarpoonItem::registerDispenserBehaviors);
    }

    private static RegistryObject<BlockItem> registerBlockItem(RegistryObject<Block> block) {
        return ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static RegistryObject<ArmorItem> registerSeaPlatinumArmor(String name, ArmorItem.Type type) {
        return ITEMS.register(name, () -> new ArmorItem(SeaPlatinumArmorMaterial.INSTANCE, type, new Item.Properties()));
    }

    private static Item fishFood(int nutrition, float saturationPoints) {
        return new Item(new Item.Properties().food(fishFoodProperties(nutrition, saturationPoints).build()));
    }

    private static Item nauseatingFishFood(int nutrition, float saturationPoints, int nauseaTicks) {
        FoodProperties food = fishFoodProperties(nutrition, saturationPoints)
                .effect(() -> new MobEffectInstance(MobEffects.CONFUSION, nauseaTicks), 1.0F).build();
        return new Item(new Item.Properties().food(food));
    }

    private static FoodProperties.Builder fishFoodProperties(int nutrition, float saturationPoints) {
        return new FoodProperties.Builder().nutrition(nutrition).saturationMod(saturationPoints / (2 * nutrition));
    }

    private static RegistryObject<ForgeSpawnEggItem> registerSpawnEgg(
            RegistryObject<? extends EntityType<? extends Mob>> entityType, int backgroundColor, int highlightColor) {
        return ITEMS.register(entityType.getId().getPath() + "_spawn_egg",
                () -> new MarineFishSpawnEggItem(entityType, backgroundColor, highlightColor, new Item.Properties()));
    }

    private static void addSeaUrchinBuckets(Consumer<ItemStack> accept) {
        var bucket = SEA_URCHIN_BUCKET.get();
        for (int count = 1; count <= SeaUrchinBucketItem.CAPACITY; count++) {
            accept.accept(bucket.filledWith(count));
        }
    }

    private static void displayAquaticExpansionItems(CreativeModeTab.ItemDisplayParameters parameters,
                                                      CreativeModeTab.Output output) {
        // Industrial supplies
        output.accept(MAKO_BLUEPRINT.get());
        output.accept(CONTROL_CORE.get());
        output.accept(MAKO_CHASSIS.get());
        output.accept(MAKO_STANDARD_ARM.get());
        output.accept(MAKO_HYDRAULIC_CLAW_ARM.get());
        output.accept(MAKO_DRILL_ARM.get());
        output.accept(MAKO_ALLOY_BLADE_ARM.get());
        output.accept(MAKO_AUTOCANNON_ARM.get());
        output.accept(MAKO_TURBO_THRUSTER.get());
        output.accept(MAKO_ARMOR_PLATING.get());
        output.accept(MAKO_FIREPROOF_ARMOR_PLATING.get());
        output.accept(STEEL_HARPOON.get());
        output.accept(OIL_REFINERY.get());
        output.accept(AIR_COMPRESSOR.get());
        output.accept(FUEL_TANK.get());
        output.accept(Supply.FUEL.createFullTank());
        output.accept(OXYGEN_TANK.get());
        output.accept(Supply.OXYGEN.createFullTank());
        output.accept(COMBUSTIBLE_ICE.get());

        // Building blocks
        output.accept(NAVAL_MINE.get());
        output.accept(NET_FENCE.get().getDefaultInstance());
        WHITE_SAND_FAMILY.forEach(item -> output.accept(item.get()));
        STEEL_FAMILY.forEach(item -> output.accept(item.get()));
        output.accept(SEA_PLATINUM_BLOCK.get().getDefaultInstance());

        // Natural blocks
        output.accept(SEA_PLATINUM_ORE.get().getDefaultInstance());
        output.accept(DEEPSLATE_SEA_PLATINUM_ORE.get().getDefaultInstance());
        output.accept(COMBUSTIBLE_ICE_ORE.get());
        output.accept(DEEPSLATE_COMBUSTIBLE_ICE_ORE.get());
        DEEP_SEA_DECORATIONS.forEach(item -> output.accept(item.get()));

        // Tools and utilities
        output.accept(SEA_PLATINUM_SHOVEL.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_PICKAXE.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_AXE.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_HOE.get().getDefaultInstance());
        output.accept(MACKEREL_BUCKET.get().getDefaultInstance());
        output.accept(SKIPJACK_TUNA_BUCKET.get().getDefaultInstance());
        output.accept(HAIRTAIL_BUCKET.get().getDefaultInstance());
        output.accept(MARINE_ANGELFISH_BUCKET.get().getDefaultInstance());
        output.accept(GROUPER_BUCKET.get().getDefaultInstance());
        output.accept(BLACKTIP_REEF_SHARK_BUCKET.get().getDefaultInstance());
        output.accept(LEOPARD_SHARK_BUCKET.get().getDefaultInstance());
        output.accept(SPOTTED_JELLYFISH_BUCKET.get().getDefaultInstance());
        output.accept(IMMORTAL_JELLYFISH_BUCKET.get().getDefaultInstance());
        output.accept(LIONFISH_BUCKET.get().getDefaultInstance());
        output.accept(ANGLERFISH_BUCKET.get().getDefaultInstance());
        output.accept(CUTTLEFISH_BUCKET.get().getDefaultInstance());
        output.accept(SWIMMING_CRAB_BUCKET.get().getDefaultInstance());
        output.accept(BROWN_CRAB_BUCKET.get().getDefaultInstance());
        output.accept(KING_CRAB_BUCKET.get().getDefaultInstance());
        addSeaUrchinBuckets(output::accept);
        output.accept(FLASHLIGHT_FISH_BUCKET.get().getDefaultInstance());
        output.accept(COELACANTH_BUCKET.get().getDefaultInstance());
        output.accept(CATFISH_BUCKET.get().getDefaultInstance());
        output.accept(STURGEON_BUCKET.get().getDefaultInstance());
        output.accept(SEA_BREAM_BUCKET.get().getDefaultInstance());
        output.accept(PARROTFISH_BUCKET.get().getDefaultInstance());

        // Combat: melee, trident-like weapons, armor, ranged weapons and ammunition
        output.accept(SEA_PLATINUM_SWORD.get().getDefaultInstance());
        output.accept(WOODEN_CUTLASS.get().getDefaultInstance());
        output.accept(STONE_CUTLASS.get().getDefaultInstance());
        output.accept(IRON_CUTLASS.get().getDefaultInstance());
        output.accept(GOLDEN_CUTLASS.get().getDefaultInstance());
        output.accept(DIAMOND_CUTLASS.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_CUTLASS.get().getDefaultInstance());
        output.accept(NETHERITE_CUTLASS.get().getDefaultInstance());
        output.accept(RUSTED_CUTLASS.get().getDefaultInstance());
        output.accept(CORAL_SWORD.get().getDefaultInstance());
        output.accept(CURSED_CORAL_SWORD.get().getDefaultInstance());
        output.accept(harpoon(HarpoonVariant.BAMBOO).getDefaultInstance());
        output.accept(harpoon(HarpoonVariant.FLINT).getDefaultInstance());
        output.accept(harpoon(HarpoonVariant.SHARK_TOOTH).getDefaultInstance());
        output.accept(harpoon(HarpoonVariant.IRON).getDefaultInstance());
        output.accept(harpoon(HarpoonVariant.SEA_PLATINUM).getDefaultInstance());
        output.accept(HARPOON_CROSSBOW.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_HELMET.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_CHESTPLATE.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_LEGGINGS.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_BOOTS.get().getDefaultInstance());
        output.accept(PRESSURE_SUIT.get().getDefaultInstance());
        output.accept(DRAKESKIN_HELMET.get().getDefaultInstance());
        output.accept(DRAKESKIN_CHESTPLATE.get().getDefaultInstance());
        output.accept(DRAKESKIN_LEGGINGS.get().getDefaultInstance());
        output.accept(DRAKESKIN_BOOTS.get().getDefaultInstance());
        output.accept(DRAGON_FANG_ARROW.get().getDefaultInstance());
        output.accept(FLINTLOCK_PISTOL.get().getDefaultInstance());
        output.accept(BLUNDERBUSS.get().getDefaultInstance());
        output.accept(BARNACLE_FLINTLOCK.get().getDefaultInstance());
        output.accept(GRAPESHOT.get().getDefaultInstance());
        output.accept(FLINTLOCK_RIFLE.get().getDefaultInstance());
        output.accept(SPYGLASS_FLINTLOCK_RIFLE.get().getDefaultInstance());
        output.accept(BAYONET_FLINTLOCK_RIFLE.get().getDefaultInstance());
        output.accept(SLUG.get().getDefaultInstance());
        ModPotions.addCreativeItems(output, Items.TIPPED_ARROW);

        // Food and drinks
        output.accept(COOKED_TROPICAL_FISH.get().getDefaultInstance());
        output.accept(RAW_MACKEREL.get().getDefaultInstance());
        output.accept(COOKED_MACKEREL.get().getDefaultInstance());
        output.accept(RAW_CATFISH.get().getDefaultInstance());
        output.accept(COOKED_CATFISH.get().getDefaultInstance());
        output.accept(RAW_STURGEON.get().getDefaultInstance());
        output.accept(COOKED_STURGEON.get().getDefaultInstance());
        output.accept(CAVIAR.get().getDefaultInstance());
        output.accept(RAW_SEA_BREAM.get().getDefaultInstance());
        output.accept(COOKED_SEA_BREAM.get().getDefaultInstance());
        output.accept(RAW_PARROTFISH.get().getDefaultInstance());
        output.accept(COOKED_PARROTFISH.get().getDefaultInstance());
        output.accept(RAW_SKIPJACK_TUNA.get().getDefaultInstance());
        output.accept(COOKED_SKIPJACK_TUNA.get().getDefaultInstance());
        output.accept(SAILFISH_FILLET.get().getDefaultInstance());
        output.accept(COOKED_SAILFISH_FILLET.get().getDefaultInstance());
        output.accept(RAW_TUNA_STEAK.get().getDefaultInstance());
        output.accept(COOKED_TUNA_STEAK.get().getDefaultInstance());
        output.accept(TOOTHFISH_FILLET.get().getDefaultInstance());
        output.accept(COOKED_TOOTHFISH_FILLET.get().getDefaultInstance());
        output.accept(RAW_HAIRTAIL.get().getDefaultInstance());
        output.accept(COOKED_HAIRTAIL.get().getDefaultInstance());
        output.accept(RAW_MARINE_ANGELFISH.get().getDefaultInstance());
        output.accept(COOKED_MARINE_ANGELFISH.get().getDefaultInstance());
        output.accept(RAW_GROUPER.get().getDefaultInstance());
        output.accept(COOKED_GROUPER.get().getDefaultInstance());
        output.accept(RAW_GROUPER_FILLET.get().getDefaultInstance());
        output.accept(COOKED_GROUPER_FILLET.get().getDefaultInstance());
        output.accept(RAW_SHARK_STEAK.get().getDefaultInstance());
        output.accept(COOKED_SHARK_STEAK.get().getDefaultInstance());
        output.accept(RAW_BARRACUDA.get().getDefaultInstance());
        output.accept(COOKED_BARRACUDA.get().getDefaultInstance());
        output.accept(RAW_CUTTLEFISH.get().getDefaultInstance());
        output.accept(COOKED_CUTTLEFISH.get().getDefaultInstance());
        output.accept(RAW_ANGLERFISH.get().getDefaultInstance());
        output.accept(COOKED_ANGLERFISH.get().getDefaultInstance());
        output.accept(ANGLERFISH_LIVER.get().getDefaultInstance());
        output.accept(RAW_LIONFISH.get().getDefaultInstance());
        output.accept(COOKED_LIONFISH.get().getDefaultInstance());
        output.accept(RAW_SWIMMING_CRAB.get().getDefaultInstance());
        output.accept(COOKED_SWIMMING_CRAB.get().getDefaultInstance());
        output.accept(RAW_BROWN_CRAB.get().getDefaultInstance());
        output.accept(COOKED_BROWN_CRAB.get().getDefaultInstance());
        output.accept(RAW_OYSTER.get());
        output.accept(COOKED_OYSTER.get());
        output.accept(RAW_KING_CRAB_LEG.get().getDefaultInstance());
        output.accept(COOKED_KING_CRAB_LEG.get().getDefaultInstance());
        output.accept(RUM.get());
        output.accept(RAW_SEA_URCHIN.get().getDefaultInstance());
        output.accept(COOKED_SEA_URCHIN.get().getDefaultInstance());
        ModPotions.addCreativeItems(output, Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION);

        // Ingredients
        output.accept(RAW_SEA_PLATINUM.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_INGOT.get().getDefaultInstance());
        output.accept(SEA_PLATINUM_NUGGET.get().getDefaultInstance());
        output.accept(SHARK_TOOTH.get().getDefaultInstance());
        output.accept(DRAGON_FANG.get().getDefaultInstance());
        output.accept(SEA_DRAKE_HIDE.get().getDefaultInstance());
        output.accept(SAILFISH_FIN.get().getDefaultInstance());
        output.accept(CUTTLEBONE.get().getDefaultInstance());
        output.accept(BOUNCING_JELLYFISH.get().getDefaultInstance());
        output.accept(FISH_MAW.get().getDefaultInstance());
        output.accept(FISH_FOOD.get().getDefaultInstance());
        output.accept(PARROTFISH_DROPPINGS.get().getDefaultInstance());
        output.accept(FLASHLIGHT_FISH.get().getDefaultInstance());
        output.accept(COELACANTH.get().getDefaultInstance());

        // Spawn eggs
        output.accept(MACKEREL_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SKIPJACK_TUNA_SPAWN_EGG.get().getDefaultInstance());
        output.accept(FLASHLIGHT_FISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(COELACANTH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(CATFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(STURGEON_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SEA_BREAM_SPAWN_EGG.get().getDefaultInstance());
        output.accept(PARROTFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SAILFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(TUNA_SPAWN_EGG.get().getDefaultInstance());
        output.accept(ANTARCTIC_TOOTHFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(HAIRTAIL_SPAWN_EGG.get().getDefaultInstance());
        output.accept(MARINE_ANGELFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(GROUPER_SPAWN_EGG.get().getDefaultInstance());
        output.accept(GIANT_GROUPER_SPAWN_EGG.get().getDefaultInstance());
        output.accept(CHIMAERA_SPAWN_EGG.get().getDefaultInstance());
        output.accept(CUTTLEFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(ANGLERFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SWIMMING_CRAB_SPAWN_EGG.get().getDefaultInstance());
        output.accept(BROWN_CRAB_SPAWN_EGG.get().getDefaultInstance());
        output.accept(KING_CRAB_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SEA_URCHIN_SPAWN_EGG.get().getDefaultInstance());
        output.accept(LIONFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(BLACKTIP_REEF_SHARK_SPAWN_EGG.get().getDefaultInstance());
        output.accept(LEOPARD_SHARK_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SPOTTED_JELLYFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(IMMORTAL_JELLYFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(LIONS_MANE_JELLYFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(GIANT_PHANTOM_JELLYFISH_SPAWN_EGG.get().getDefaultInstance());
        output.accept(TIGER_SHARK_SPAWN_EGG.get().getDefaultInstance());
        output.accept(BARRACUDA_SPAWN_EGG.get().getDefaultInstance());
        output.accept(HUMPHEAD_WRASSE_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SHORTFIN_MAKO_SHARK_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SLEEPER_SHARK_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SEA_DRAKE_SPAWN_EGG.get().getDefaultInstance());
        output.accept(DROWNED_FISHERMAN_SPAWN_EGG.get().getDefaultInstance());
        output.accept(DROWNED_SAILOR_SPAWN_EGG.get().getDefaultInstance());
        output.accept(DROWNED_CAPTAIN_SPAWN_EGG.get().getDefaultInstance());
        output.accept(GLYDE_SPAWN_EGG.get().getDefaultInstance());
        output.accept(SKELETON_FISH_SPAWN_EGG.get().getDefaultInstance());
    }

    private static void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.NATURAL_BLOCKS)) {
            event.accept(SEA_PLATINUM_ORE);
            event.accept(DEEPSLATE_SEA_PLATINUM_ORE);
            event.accept(COMBUSTIBLE_ICE_ORE);
            event.accept(DEEPSLATE_COMBUSTIBLE_ICE_ORE);
            DEEP_SEA_DECORATIONS.forEach(item -> event.accept(item.get()));
            event.accept(RAW_OYSTER);
        }
        if (event.getTabKey().equals(CreativeModeTabs.BUILDING_BLOCKS)) {
            event.accept(SEA_PLATINUM_BLOCK);
            event.accept(NET_FENCE);
            WHITE_SAND_FAMILY.forEach(item -> event.accept(item.get()));
            STEEL_FAMILY.forEach(item -> event.accept(item.get()));
        }
        if (event.getTabKey().equals(CreativeModeTabs.REDSTONE_BLOCKS)) {
            event.accept(NAVAL_MINE.get());
        }
        if (event.getTabKey().equals(CreativeModeTabs.FOOD_AND_DRINKS)) {
            event.accept(COOKED_TROPICAL_FISH);
            event.accept(RUM);
            event.accept(RAW_MACKEREL);
            event.accept(COOKED_MACKEREL);
            event.accept(RAW_CATFISH);
            event.accept(COOKED_CATFISH);
            event.accept(RAW_STURGEON);
            event.accept(COOKED_STURGEON);
            event.accept(CAVIAR);
            event.accept(RAW_SEA_BREAM);
            event.accept(COOKED_SEA_BREAM);
            event.accept(RAW_PARROTFISH);
            event.accept(COOKED_PARROTFISH);
            event.accept(RAW_SKIPJACK_TUNA);
            event.accept(COOKED_SKIPJACK_TUNA);
            event.accept(SAILFISH_FILLET);
            event.accept(COOKED_SAILFISH_FILLET);
            event.accept(RAW_TUNA_STEAK);
            event.accept(COOKED_TUNA_STEAK);
            event.accept(TOOTHFISH_FILLET);
            event.accept(COOKED_TOOTHFISH_FILLET);
            event.accept(RAW_HAIRTAIL);
            event.accept(COOKED_HAIRTAIL);
            event.accept(RAW_MARINE_ANGELFISH);
            event.accept(COOKED_MARINE_ANGELFISH);
            event.accept(RAW_GROUPER);
            event.accept(COOKED_GROUPER);
            event.accept(RAW_GROUPER_FILLET);
            event.accept(COOKED_GROUPER_FILLET);
            event.accept(RAW_SHARK_STEAK);
            event.accept(COOKED_SHARK_STEAK);
            event.accept(RAW_BARRACUDA);
            event.accept(COOKED_BARRACUDA);
            event.accept(RAW_CUTTLEFISH);
            event.accept(COOKED_CUTTLEFISH);
            event.accept(RAW_ANGLERFISH);
            event.accept(COOKED_ANGLERFISH);
            event.accept(ANGLERFISH_LIVER);
            event.accept(RAW_LIONFISH);
            event.accept(COOKED_LIONFISH);
            event.accept(RAW_SWIMMING_CRAB);
            event.accept(COOKED_SWIMMING_CRAB);
            event.accept(RAW_BROWN_CRAB);
            event.accept(COOKED_BROWN_CRAB);
            event.accept(RAW_OYSTER);
            event.accept(COOKED_OYSTER);
            event.accept(RAW_KING_CRAB_LEG);
            event.accept(COOKED_KING_CRAB_LEG);
            event.accept(RAW_SEA_URCHIN);
            event.accept(COOKED_SEA_URCHIN);
        }
        if (event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) {
            event.accept(RAW_SEA_PLATINUM);
            event.accept(SEA_PLATINUM_INGOT);
            event.accept(SEA_PLATINUM_NUGGET);
            event.accept(SHARK_TOOTH);
            event.accept(DRAGON_FANG);
            event.accept(SEA_DRAKE_HIDE);
            event.accept(SAILFISH_FIN);
            event.accept(FISH_MAW);
            event.accept(FISH_FOOD);
            event.accept(PARROTFISH_DROPPINGS);
            event.accept(CUTTLEBONE);
            event.accept(FLASHLIGHT_FISH);
            event.accept(COELACANTH);
            event.accept(BOUNCING_JELLYFISH);
        }
        if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            event.accept(SEA_PLATINUM_SHOVEL);
            event.accept(SEA_PLATINUM_PICKAXE);
            event.accept(SEA_PLATINUM_AXE);
            event.accept(SEA_PLATINUM_HOE);
            event.accept(MACKEREL_BUCKET);
            event.accept(SKIPJACK_TUNA_BUCKET);
            event.accept(FLASHLIGHT_FISH_BUCKET);
            event.accept(COELACANTH_BUCKET);
            event.accept(CATFISH_BUCKET);
            event.accept(STURGEON_BUCKET);
            event.accept(SEA_BREAM_BUCKET);
            event.accept(PARROTFISH_BUCKET);
            event.accept(HAIRTAIL_BUCKET);
            event.accept(MARINE_ANGELFISH_BUCKET);
            event.accept(GROUPER_BUCKET);
            event.accept(BLACKTIP_REEF_SHARK_BUCKET);
            event.accept(LEOPARD_SHARK_BUCKET);
            event.accept(SPOTTED_JELLYFISH_BUCKET);
            event.accept(IMMORTAL_JELLYFISH_BUCKET);
            event.accept(CUTTLEFISH_BUCKET);
            event.accept(ANGLERFISH_BUCKET);
            event.accept(LIONFISH_BUCKET);
            event.accept(SWIMMING_CRAB_BUCKET);
            event.accept(BROWN_CRAB_BUCKET);
            event.accept(KING_CRAB_BUCKET);
            addSeaUrchinBuckets(event::accept);
        }
        if (event.getTabKey().equals(CreativeModeTabs.COMBAT)) {
            event.accept(WOODEN_CUTLASS);
            event.accept(STONE_CUTLASS);
            event.accept(IRON_CUTLASS);
            event.accept(GOLDEN_CUTLASS);
            event.accept(DIAMOND_CUTLASS);
            event.accept(SEA_PLATINUM_CUTLASS);
            event.accept(NETHERITE_CUTLASS);
            event.accept(RUSTED_CUTLASS);
            event.accept(CORAL_SWORD);
            event.accept(CURSED_CORAL_SWORD);
            HARPOONS.values().forEach(event::accept);
            event.accept(HARPOON_CROSSBOW);
            event.accept(FLINTLOCK_PISTOL);
            event.accept(BLUNDERBUSS);
            event.accept(BARNACLE_FLINTLOCK);
            event.accept(GRAPESHOT);
            event.accept(FLINTLOCK_RIFLE);
            event.accept(SPYGLASS_FLINTLOCK_RIFLE);
            event.accept(BAYONET_FLINTLOCK_RIFLE);
            event.accept(SLUG);
            event.accept(SEA_PLATINUM_SWORD);
            event.accept(SEA_PLATINUM_AXE);
            event.accept(SEA_PLATINUM_HELMET);
            event.accept(SEA_PLATINUM_CHESTPLATE);
            event.accept(SEA_PLATINUM_LEGGINGS);
            event.accept(SEA_PLATINUM_BOOTS);
            event.accept(PRESSURE_SUIT);
            event.accept(DRAKESKIN_HELMET);
            event.accept(DRAKESKIN_CHESTPLATE);
            event.accept(DRAKESKIN_LEGGINGS);
            event.accept(DRAKESKIN_BOOTS);
            event.accept(DRAGON_FANG_ARROW);
        }
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            event.accept(MACKEREL_SPAWN_EGG);
            event.accept(SKIPJACK_TUNA_SPAWN_EGG);
            event.accept(FLASHLIGHT_FISH_SPAWN_EGG);
            event.accept(COELACANTH_SPAWN_EGG);
            event.accept(CATFISH_SPAWN_EGG);
            event.accept(STURGEON_SPAWN_EGG);
            event.accept(SEA_BREAM_SPAWN_EGG);
            event.accept(PARROTFISH_SPAWN_EGG);
            event.accept(SAILFISH_SPAWN_EGG);
            event.accept(TUNA_SPAWN_EGG);
            event.accept(ANTARCTIC_TOOTHFISH_SPAWN_EGG);
            event.accept(HAIRTAIL_SPAWN_EGG);
            event.accept(MARINE_ANGELFISH_SPAWN_EGG);
            event.accept(GROUPER_SPAWN_EGG);
            event.accept(GIANT_GROUPER_SPAWN_EGG);
            event.accept(CHIMAERA_SPAWN_EGG);
            event.accept(BLACKTIP_REEF_SHARK_SPAWN_EGG);
            event.accept(LEOPARD_SHARK_SPAWN_EGG);
            event.accept(SPOTTED_JELLYFISH_SPAWN_EGG);
            event.accept(IMMORTAL_JELLYFISH_SPAWN_EGG);
            event.accept(LIONS_MANE_JELLYFISH_SPAWN_EGG);
            event.accept(GIANT_PHANTOM_JELLYFISH_SPAWN_EGG);
            event.accept(TIGER_SHARK_SPAWN_EGG);
            event.accept(BARRACUDA_SPAWN_EGG);
            event.accept(CUTTLEFISH_SPAWN_EGG);
            event.accept(ANGLERFISH_SPAWN_EGG);
            event.accept(LIONFISH_SPAWN_EGG);
            event.accept(SWIMMING_CRAB_SPAWN_EGG);
            event.accept(BROWN_CRAB_SPAWN_EGG);
            event.accept(KING_CRAB_SPAWN_EGG);
            event.accept(SEA_URCHIN_SPAWN_EGG);
            event.accept(HUMPHEAD_WRASSE_SPAWN_EGG);
            event.accept(SHORTFIN_MAKO_SHARK_SPAWN_EGG);
            event.accept(SLEEPER_SHARK_SPAWN_EGG);
            event.accept(SEA_DRAKE_SPAWN_EGG);
            event.accept(DROWNED_FISHERMAN_SPAWN_EGG);
            event.accept(DROWNED_SAILOR_SPAWN_EGG);
            event.accept(DROWNED_CAPTAIN_SPAWN_EGG);
            event.accept(GLYDE_SPAWN_EGG);
            event.accept(SKELETON_FISH_SPAWN_EGG);
        }
    }
}
