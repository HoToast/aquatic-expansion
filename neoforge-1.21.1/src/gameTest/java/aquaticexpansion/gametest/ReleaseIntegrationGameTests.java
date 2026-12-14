package aquaticexpansion.gametest;

import net.minecraft.world.level.GameType;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.config.WaterAmbientCapConfig;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;


import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReleaseIntegrationGameTests {
    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void waterAmbientCapConfiguration(GameTestHelper test) {
        ModConfigSpec.BooleanValue enabled = WaterAmbientCapConfig.SPEC.getValues().get("enableWaterAmbientCapPatch");
        ModConfigSpec.IntValue cap = WaterAmbientCapConfig.SPEC.getValues().get("waterAmbientCap");
        boolean originalEnabled = enabled.get();
        int originalCap = cap.get();
        try {
            enabled.set(true);
            cap.set(cap.getDefault());
            test.assertTrue(MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk() == 50,
                    "WATER_AMBIENT must use the default cap of 50");
            test.assertTrue(MobCategory.WATER_CREATURE.getMaxInstancesPerChunk() == 5
                    && MobCategory.UNDERGROUND_WATER_CREATURE.getMaxInstancesPerChunk() == 5
                    && MobCategory.AXOLOTLS.getMaxInstancesPerChunk() == 5
                    && MobCategory.CREATURE.getMaxInstancesPerChunk() == 10
                    && MobCategory.AMBIENT.getMaxInstancesPerChunk() == 15
                    && MobCategory.MONSTER.getMaxInstancesPerChunk() == 70
                    && MobCategory.MISC.getMaxInstancesPerChunk() == -1, "Other spawn categories must retain vanilla caps");
            test.assertTrue(WaterAmbientCapConfig.applyTo(27) == 27, "An altered original cap must be preserved");

            for (int configuredCap : List.of(32, 35, 42)) {
                cap.set(configuredCap);
                test.assertTrue(MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk() == configuredCap,
                        "An explicitly configured cap of " + configuredCap + " must still apply");
            }

            enabled.set(false);
            test.assertTrue(MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk() == 20,
                    "Disabling the cap override must restore the vanilla cap");
        } finally {
            enabled.set(originalEnabled);
            cap.set(originalCap);
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void creativeTabContainsEveryAquaticPotionAndTippedArrow(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        var tabId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID);
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
        var forms = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW);
        var stacks = tab.getDisplayItems().stream().filter(stack -> forms.contains(stack.getItem())).toList();
        var potions = BuiltInRegistries.POTION.entrySet().stream()
                .filter(entry -> AquaticExpansion.MOD_ID.equals(entry.getKey().location().getNamespace()))
                .toList();

        test.assertTrue(stacks.size() == potions.size() * forms.size(), "Incorrect number of creative potion stacks");
        for (var potion : potions) {
            for (Item form : forms) {
                long count = stacks.stream()
                        .filter(stack -> stack.is(form) && potionValue(stack) == potion.getValue())
                        .count();
                test.assertTrue(count == 1, "Expected one " + form + " for " + potion.getKey().location());
            }
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void aquaticIngredientsBrewPotionFamilies(GameTestHelper test) {
        checkBrewing(test, ModItems.CUTTLEBONE.get(), ModPotions.RESISTANCE,
                ModPotions.LONG_RESISTANCE, ModPotions.STRONG_RESISTANCE, 1800, 4800, 900);
        checkBrewing(test, ModItems.ANGLERFISH_LIVER.get(), ModPotions.HASTE,
                ModPotions.LONG_HASTE, ModPotions.STRONG_HASTE, 3600, 9600, 1800);
        checkBrewing(test, ModItems.RAW_LIONFISH.get(), ModPotions.SPINES,
                ModPotions.LONG_SPINES, ModPotions.STRONG_SPINES, 1800, 4800, 900);
        test.succeed();
    }

    private static void checkBrewing(GameTestHelper test, Item reagent, Holder<Potion> base, Holder<Potion> extended, Holder<Potion> strong,
                                     int baseTicks, int extendedTicks, int strongTicks) {
        for (Item bottle : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
            checkBrew(test, bottle, Potions.AWKWARD, reagent, bottle, base, baseTicks, 0);
            checkBrew(test, bottle, base, Items.REDSTONE, bottle, extended, extendedTicks, 0);
            checkBrew(test, bottle, base, Items.GLOWSTONE_DUST, bottle, strong, strongTicks, 1);
        }
        checkBrew(test, Items.POTION, base, Items.GUNPOWDER, Items.SPLASH_POTION, base, baseTicks, 0);
        checkBrew(test, Items.SPLASH_POTION, base, Items.DRAGON_BREATH, Items.LINGERING_POTION, base, baseTicks, 0);
        for (Holder<Potion> potion : List.of(base, extended, strong)) {
            var menu = new CraftingMenu(0, test.makeMockPlayer(GameType.SURVIVAL).getInventory());
            var grid = new TransientCraftingContainer(menu, 3, 3);
            for (int slot = 0; slot < grid.getContainerSize(); slot++) {
                grid.setItem(slot, slot == 4 ? PotionContents.createItemStack(Items.LINGERING_POTION, potion)
                        : new ItemStack(Items.ARROW));
            }
            var level = test.getLevel();
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
            ItemStack arrows = recipe.value().assemble(grid.asCraftInput(), level.registryAccess());
            test.assertTrue(arrows.is(Items.TIPPED_ARROW) && arrows.getCount() == 8
                    && potionValue(arrows) == potion.value(), "Tipped arrows lost their potion variant");
        }
    }

    private static Potion potionValue(ItemStack stack) {
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
                .potion().map(Holder::value).orElse(null);
    }

    private static void checkBrew(GameTestHelper test, Item inputBottle, Holder<Potion> input, Item reagent, Item bottle,
                                  Holder<Potion> expected, int duration, int amplifier) {
        ItemStack result = test.getLevel().potionBrewing().mix(
                new ItemStack(reagent), PotionContents.createItemStack(inputBottle, input));
        var effects = result.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects().iterator();
        var effect = effects.next();
        test.assertTrue(result.is(bottle) && potionValue(result) == expected.value()
                && !effects.hasNext() && effect.getDuration() == duration
                && effect.getAmplifier() == amplifier, "Incorrect brewing output for " + reagent + " / " + inputBottle);
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void aquaticFoodsApplyHungerSaturationAndEffects(GameTestHelper test) {
        var diner = test.makeMockPlayer(GameType.SURVIVAL);
        var food = diner.getFoodData();
        food.setFoodLevel(5);
        food.setSaturation(0);
        new ItemStack(ModItems.RAW_LIONFISH.get()).finishUsingItem(test.getLevel(), diner);
        test.assertTrue(food.getFoodLevel() == 7 && Math.abs(food.getSaturationLevel() - 0.4F) < 0.001F,
                "Raw lionfish nutrition or saturation differs");
        var poison = diner.getEffect(MobEffects.POISON);
        var nausea = diner.getEffect(MobEffects.CONFUSION);
        test.assertTrue(poison != null && poison.getDuration() == 300 && poison.getAmplifier() == 0
                && nausea != null && nausea.getDuration() == 300 && nausea.getAmplifier() == 0,
                "Raw lionfish must apply 15 seconds of Poison I and Nausea I");

        food.setFoodLevel(5);
        food.setSaturation(0);
        new ItemStack(ModItems.COOKED_SEA_URCHIN.get()).finishUsingItem(test.getLevel(), diner);
        test.assertTrue(food.getFoodLevel() == 10 && Math.abs(food.getSaturationLevel() - 8.0F) < 0.001F,
                "Cooked sea urchin nutrition or saturation differs");
        var strength = diner.getEffect(MobEffects.DAMAGE_BOOST);
        test.assertTrue(strength != null && strength.getDuration() == 300 && strength.getAmplifier() == 0,
                "Cooked sea urchin must apply 15 seconds of Strength I");
        for (String retired : List.of("raw_king_crab_body", "cooked_king_crab_body")) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, retired);
            test.assertTrue(!BuiltInRegistries.ITEM.containsKey(id), "Retired crab body still registered: " + retired);
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void spinesDoesNotRecurseAgainstAnotherHolder(GameTestHelper test) {
        var attacker = test.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 2, 2);
        var holder = test.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 2);
        for (var zombie : List.of(attacker, holder)) {
            zombie.setNoGravity(true);
            // Keep daylight and knockback into the fixture wall from adding unrelated damage.
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
            zombie.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            zombie.addEffect(new MobEffectInstance(ModEffects.SPINES, 100));
        }
        float attackHealth = attacker.getHealth();
        float holderHealth = holder.getHealth();
        test.runAtTickTime(2, () -> {
            test.assertTrue(holder.hurt(test.getLevel().damageSources().mobAttack(attacker), 4),
                    "Test melee attack did not hit");
            test.assertTrue(holder.getHealth() < holderHealth, "Test melee attack caused no damage");
        });
        test.runAtTickTime(4, () -> {
            test.assertTrue(attacker.getHealth() < attackHealth, "Melee did not trigger Spines");
            test.assertTrue(!attacker.hasEffect(MobEffects.POISON) && !attacker.hasEffect(MobEffects.CONFUSION),
                    "Spines applied a living-target debuff to an undead mob");
            float attackerAfter = attacker.getHealth();
            float holderAfter = holder.getHealth();
            test.runAtTickTime(18, () -> {
                test.assertTrue(attacker.getHealth() == attackerAfter && holder.getHealth() == holderAfter,
                        "Unexpected damage after first Spines retaliation: attacker " + attackerAfter + " -> "
                                + attacker.getHealth() + ", holder " + holderAfter + " -> " + holder.getHealth()
                                + " (last sources " + attacker.getLastDamageSource() + ", "
                                + holder.getLastDamageSource() + ")");
                test.succeed();
            });
        });
    }
}

