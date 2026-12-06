package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModPotions {
    private static final DeferredRegister<Potion> POTIONS =
            DeferredRegister.create(ForgeRegistries.POTIONS, AquaticExpansion.MOD_ID);
    public static final RegistryObject<Potion> RESISTANCE =
            registerPotion("resistance", "resistance", MobEffects.DAMAGE_RESISTANCE, 1800, 0);
    public static final RegistryObject<Potion> LONG_RESISTANCE =
            registerPotion("long_resistance", "resistance", MobEffects.DAMAGE_RESISTANCE, 4800, 0);
    public static final RegistryObject<Potion> STRONG_RESISTANCE =
            registerPotion("strong_resistance", "resistance", MobEffects.DAMAGE_RESISTANCE, 900, 1);
    public static final RegistryObject<Potion> HASTE =
            registerPotion("haste", "haste", MobEffects.DIG_SPEED, 3600, 0);
    public static final RegistryObject<Potion> LONG_HASTE =
            registerPotion("long_haste", "haste", MobEffects.DIG_SPEED, 9600, 0);
    public static final RegistryObject<Potion> STRONG_HASTE =
            registerPotion("strong_haste", "haste", MobEffects.DIG_SPEED, 1800, 1);
    public static final RegistryObject<Potion> SPINES =
            registerPotion("spines", "spines", ModEffects.SPINES, 1800, 0);
    public static final RegistryObject<Potion> LONG_SPINES =
            registerPotion("long_spines", "spines", ModEffects.SPINES, 4800, 0);
    public static final RegistryObject<Potion> STRONG_SPINES =
            registerPotion("strong_spines", "spines", ModEffects.SPINES, 900, 1);
    public static final RegistryObject<Potion> PARALYSIS =
            registerPotion("paralysis", "paralysis", ModEffects.PARALYSIS, 900, 0);
    public static final RegistryObject<Potion> LONG_PARALYSIS =
            registerPotion("long_paralysis", "paralysis", ModEffects.PARALYSIS, 1800, 0);
    public static final RegistryObject<Potion> STRONG_PARALYSIS =
            registerPotion("strong_paralysis", "paralysis", ModEffects.PARALYSIS, 440, 1);
    public static final RegistryObject<Potion> SWIFTNESS_III =
            registerPotion("swiftness_iii", "swiftness_iii", MobEffects.MOVEMENT_SPEED, 1800, 2);
    public static final RegistryObject<Potion> EXTENDED_NIGHT_VISION =
            registerPotion("extended_night_vision", "extended_night_vision", MobEffects.NIGHT_VISION, 18000, 0);
    public static final RegistryObject<Potion> MERFOLK =
            registerPotion("merfolk", "merfolk", ModEffects.MERFOLK, 9000, 0);
    public static final RegistryObject<Potion> LONG_MERFOLK =
            registerPotion("long_merfolk", "long_merfolk", ModEffects.MERFOLK, 24000, 0);

    private static final List<RegistryObject<Potion>> CREATIVE_POTION_ORDER = List.of(
            RESISTANCE, LONG_RESISTANCE, STRONG_RESISTANCE,
            HASTE, LONG_HASTE, STRONG_HASTE,
            SPINES, LONG_SPINES, STRONG_SPINES,
            PARALYSIS, LONG_PARALYSIS, STRONG_PARALYSIS, SWIFTNESS_III, EXTENDED_NIGHT_VISION, MERFOLK, LONG_MERFOLK);

    private ModPotions() {
    }

    public static void register(IEventBus modEventBus) {
        POTIONS.register(modEventBus);
        modEventBus.addListener(ModPotions::registerBrewing);
    }

    static void addCreativeItems(CreativeModeTab.Output output, Item... forms) {
        for (Item form : forms) {
            for (var potion : CREATIVE_POTION_ORDER) {
                output.accept(PotionUtils.setPotion(new ItemStack(form), potion.get()));
            }
        }
    }

    private static RegistryObject<Potion> registerPotion(String id, String name, MobEffect effect, int duration,
                                                         int amplifier) {
        return registerPotion(id, name, () -> effect, duration, amplifier);
    }

    private static RegistryObject<Potion> registerPotion(String id, String name, Supplier<? extends MobEffect> effect,
                                                         int duration, int amplifier) {
        return POTIONS.register(id, () -> new Potion(AquaticExpansion.MOD_ID + "." + name,
                new MobEffectInstance(effect.get(), duration, amplifier)));
    }

    private static void registerBrewing(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            registerRecipes(ModItems.CUTTLEBONE.get(), RESISTANCE.get(), LONG_RESISTANCE.get(),
                    STRONG_RESISTANCE.get());
            registerRecipes(ModItems.ANGLERFISH_LIVER.get(), HASTE.get(), LONG_HASTE.get(), STRONG_HASTE.get());
            registerRecipes(ModItems.RAW_LIONFISH.get(), SPINES.get(), LONG_SPINES.get(), STRONG_SPINES.get());
            registerRecipes(ModItems.BOUNCING_JELLYFISH.get(), PARALYSIS.get(), LONG_PARALYSIS.get(),
                    STRONG_PARALYSIS.get());
            BrewingRecipeRegistry.addRecipe(new PotionRecipe(Potions.SWIFTNESS, ModItems.SAILFISH_FIN.get(),
                    SWIFTNESS_III.get()));
            BrewingRecipeRegistry.addRecipe(new PotionRecipe(Potions.NIGHT_VISION, ModItems.FLASHLIGHT_FISH.get(),
                    EXTENDED_NIGHT_VISION.get(), true));
            BrewingRecipeRegistry.addRecipe(new PotionRecipe(Potions.AWKWARD, ModItems.FISH_MAW.get(), MERFOLK.get()));
            BrewingRecipeRegistry.addRecipe(new PotionRecipe(Potions.AWKWARD, ModItems.COELACANTH.get(), MERFOLK.get()));
            BrewingRecipeRegistry.addRecipe(new PotionRecipe(MERFOLK.get(), Items.REDSTONE, LONG_MERFOLK.get()));
        });
    }

    private static void registerRecipes(Item ingredient, Potion base, Potion extended, Potion strengthened) {
        BrewingRecipeRegistry.addRecipe(new PotionRecipe(Potions.AWKWARD, ingredient, base));
        BrewingRecipeRegistry.addRecipe(new PotionRecipe(base, Items.REDSTONE, extended));
        BrewingRecipeRegistry.addRecipe(new PotionRecipe(base, Items.GLOWSTONE_DUST, strengthened));
    }

    private record PotionRecipe(Potion base, Item reagent, Potion result, boolean drinkableOnly) implements IBrewingRecipe {
        private PotionRecipe(Potion base, Item reagent, Potion result) {
            this(base, reagent, result, false);
        }

        @Override
        public boolean isInput(ItemStack input) {
            return (input.is(Items.POTION) || !drinkableOnly && (input.is(Items.SPLASH_POTION) || input.is(Items.LINGERING_POTION)))
                    && PotionUtils.getPotion(input) == base;
        }

        @Override
        public boolean isIngredient(ItemStack ingredient) {
            return ingredient.is(reagent);
        }

        @Override
        public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
            return isInput(input) && isIngredient(ingredient)
                    ? PotionUtils.setPotion(new ItemStack(input.getItem()), result) : ItemStack.EMPTY;
        }
    }
}
