package aquaticexpansion.registry;

import net.minecraft.core.registries.Registries;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.brewing.IBrewingRecipe;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModPotions {
    private static final DeferredRegister<Potion> POTIONS =
            DeferredRegister.create(Registries.POTION, AquaticExpansion.MOD_ID);
    public static final DeferredHolder<Potion, Potion> RESISTANCE =
            registerPotion("resistance", "resistance", MobEffects.DAMAGE_RESISTANCE, 1800, 0);
    public static final DeferredHolder<Potion, Potion> LONG_RESISTANCE =
            registerPotion("long_resistance", "resistance", MobEffects.DAMAGE_RESISTANCE, 4800, 0);
    public static final DeferredHolder<Potion, Potion> STRONG_RESISTANCE =
            registerPotion("strong_resistance", "resistance", MobEffects.DAMAGE_RESISTANCE, 900, 1);
    public static final DeferredHolder<Potion, Potion> HASTE =
            registerPotion("haste", "haste", MobEffects.DIG_SPEED, 3600, 0);
    public static final DeferredHolder<Potion, Potion> LONG_HASTE =
            registerPotion("long_haste", "haste", MobEffects.DIG_SPEED, 9600, 0);
    public static final DeferredHolder<Potion, Potion> STRONG_HASTE =
            registerPotion("strong_haste", "haste", MobEffects.DIG_SPEED, 1800, 1);
    public static final DeferredHolder<Potion, Potion> SPINES =
            registerPotion("spines", "spines", ModEffects.SPINES, 1800, 0);
    public static final DeferredHolder<Potion, Potion> LONG_SPINES =
            registerPotion("long_spines", "spines", ModEffects.SPINES, 4800, 0);
    public static final DeferredHolder<Potion, Potion> STRONG_SPINES =
            registerPotion("strong_spines", "spines", ModEffects.SPINES, 900, 1);
    public static final DeferredHolder<Potion, Potion> PARALYSIS =
            registerPotion("paralysis", "paralysis", ModEffects.PARALYSIS, 900, 0);
    public static final DeferredHolder<Potion, Potion> LONG_PARALYSIS =
            registerPotion("long_paralysis", "paralysis", ModEffects.PARALYSIS, 1800, 0);
    public static final DeferredHolder<Potion, Potion> STRONG_PARALYSIS =
            registerPotion("strong_paralysis", "paralysis", ModEffects.PARALYSIS, 440, 1);
    public static final DeferredHolder<Potion, Potion> SWIFTNESS_III =
            registerPotion("swiftness_iii", "swiftness_iii", MobEffects.MOVEMENT_SPEED, 1800, 2);
    public static final DeferredHolder<Potion, Potion> EXTENDED_NIGHT_VISION =
            registerPotion("extended_night_vision", "extended_night_vision", MobEffects.NIGHT_VISION, 18000, 0);
    public static final DeferredHolder<Potion, Potion> MERFOLK =
            registerPotion("merfolk", "merfolk", ModEffects.MERFOLK, 9000, 0);
    public static final DeferredHolder<Potion, Potion> LONG_MERFOLK =
            registerPotion("long_merfolk", "long_merfolk", ModEffects.MERFOLK, 24000, 0);

    private static final List<DeferredHolder<Potion, Potion>> CREATIVE_POTION_ORDER = List.of(
            RESISTANCE, LONG_RESISTANCE, STRONG_RESISTANCE,
            HASTE, LONG_HASTE, STRONG_HASTE,
            SPINES, LONG_SPINES, STRONG_SPINES,
            PARALYSIS, LONG_PARALYSIS, STRONG_PARALYSIS, SWIFTNESS_III, EXTENDED_NIGHT_VISION, MERFOLK, LONG_MERFOLK);

    private ModPotions() {
    }

    public static void register(IEventBus modEventBus) {
        POTIONS.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(ModPotions::registerBrewing);
    }

    static void addCreativeItems(CreativeModeTab.Output output, Item... forms) {
        for (Item form : forms) {
            for (var potion : CREATIVE_POTION_ORDER) {
                output.accept(PotionContents.createItemStack(form, potion));
            }
        }
    }

    private static DeferredHolder<Potion, Potion> registerPotion(String id, String name, Holder<MobEffect> effect,
                                                                 int duration, int amplifier) {
        return POTIONS.register(id, () -> new Potion(AquaticExpansion.MOD_ID + "." + name,
                new MobEffectInstance(effect, duration, amplifier)));
    }

    private static void registerBrewing(RegisterBrewingRecipesEvent event) {
        PotionBrewing.Builder builder = event.getBuilder();
        registerRecipes(builder, ModItems.CUTTLEBONE.get(), RESISTANCE, LONG_RESISTANCE, STRONG_RESISTANCE);
        registerRecipes(builder, ModItems.ANGLERFISH_LIVER.get(), HASTE, LONG_HASTE, STRONG_HASTE);
        registerRecipes(builder, ModItems.RAW_LIONFISH.get(), SPINES, LONG_SPINES, STRONG_SPINES);
        registerRecipes(builder, ModItems.BOUNCING_JELLYFISH.get(), PARALYSIS, LONG_PARALYSIS, STRONG_PARALYSIS);
        builder.addMix(Potions.SWIFTNESS, ModItems.SAILFISH_FIN.get(), SWIFTNESS_III);
        builder.addRecipe(new FlashlightFishRecipe());
        builder.addMix(Potions.AWKWARD, ModItems.FISH_MAW.get(), MERFOLK);
        builder.addMix(Potions.AWKWARD, ModItems.COELACANTH.get(), MERFOLK);
        builder.addMix(MERFOLK, Items.REDSTONE, LONG_MERFOLK);
    }

    private static void registerRecipes(PotionBrewing.Builder builder, Item ingredient, Holder<Potion> base,
                                        Holder<Potion> extended, Holder<Potion> strengthened) {
        builder.addMix(Potions.AWKWARD, ingredient, base);
        builder.addMix(base, Items.REDSTONE, extended);
        builder.addMix(base, Items.GLOWSTONE_DUST, strengthened);
    }

    private static final class FlashlightFishRecipe implements IBrewingRecipe {
        @Override
        public boolean isInput(ItemStack input) {
            return input.is(Items.POTION) && input.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                    PotionContents.EMPTY).is(Potions.NIGHT_VISION);
        }

        @Override
        public boolean isIngredient(ItemStack ingredient) {
            return ingredient.is(ModItems.FLASHLIGHT_FISH.get());
        }

        @Override
        public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
            return isInput(input) && isIngredient(ingredient)
                    ? PotionContents.createItemStack(Items.POTION, EXTENDED_NIGHT_VISION) : ItemStack.EMPTY;
        }
    }
}
