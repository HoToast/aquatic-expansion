package aquaticexpansion.gametest;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.item.enchantment.Enchantment;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PressureSuitGameTests {
    private static final String TEMPLATE = "sea_platinum_test";

    @GameTest(template = TEMPLATE)
    public static void pressureSuitUsesVanillaChestSlotAndAttributes(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var start = test.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 2.5));
        player.setPos(start.x, start.y, start.z);
        player.setNoGravity(true);
        var item = ModItems.PRESSURE_SUIT.get();
        var stack = item.getDefaultInstance();
        test.assertTrue(item.getEquipmentSlot() == EquipmentSlot.CHEST && stack.getMaxDamage() == 756
                        && item.getMaterial() == aquaticexpansion.item.PressureSuitArmorMaterial.INSTANCE,
                "Wrong chest slot, maximum durability or texture material");
        var modifiers = item.getDefaultAttributeModifiers().modifiers();
        test.assertTrue(modifiers.stream().filter(mod -> mod.modifier().amount() != 0).count() == 2 && modifiers.stream().filter(mod -> mod.attribute() == Attributes.ARMOR && mod.slot().test(EquipmentSlot.CHEST)).count() == 1
                        && modifiers.stream().filter(mod -> mod.attribute() == Attributes.ARMOR_TOUGHNESS && mod.slot().test(EquipmentSlot.CHEST)).count() == 1
                        && !TestSupport.hasModifiers(stack, EquipmentSlot.MAINHAND),
                "Suit must apply just one armor and one toughness modifier, only in the chest slot");
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        test.assertTrue(item.use(test.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Vanilla right-click failed to equip the suit");
        player.tick();
        var equipped = player.getItemBySlot(EquipmentSlot.CHEST);
        test.assertTrue(equipped.is(item) && player.getMainHandItem().isEmpty()
                        && player.getArmorValue() == 7 && player.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 1
                        && player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0
                        && player.getAttributeValue(Attributes.MAX_HEALTH) == 20
                        && player.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed,
                "Incorrect attributes from the equipped suit");
        player.setItemSlot(EquipmentSlot.HEAD, Items.IRON_HELMET.getDefaultInstance());
        player.tick();
        test.assertTrue(player.getArmorValue() == 9, "Vanilla iron helmet did not stack normally with the suit");
        player.hurt(test.getLevel().damageSources().cactus(), 4);
        test.assertTrue(equipped.getDamageValue() > 0, "Armor must wear on normal hits");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pressureSuitShapedRecipe(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var level = test.getLevel();
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        for (int slot : new int[]{0, 2, 6, 8}) grid.setItem(slot, Items.LEATHER.getDefaultInstance());
        for (int slot : new int[]{3, 5, 7}) grid.setItem(slot, ModItems.SEA_PLATINUM_INGOT.get().getDefaultInstance());
        grid.setItem(4, Items.CONDUIT.getDefaultInstance());
        var crafting = grid.asCraftInput();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, crafting, level).orElseThrow();
        var output = recipe.value().assemble(grid.asCraftInput(), level.registryAccess());
        test.assertTrue(recipe.value() instanceof ShapedRecipe shape && shape.getWidth() == 3 && shape.getHeight() == 3
                        && recipe.id().equals(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "pressure_suit"))
                        && output.is(ModItems.PRESSURE_SUIT.get()) && output.getCount() == 1
                        && recipe.value().getRemainingItems(grid.asCraftInput()).get(4).isEmpty(),
                "Expected one suit from the ordered recipe, consuming the conduit");
        grid.setItem(4, Items.HEART_OF_THE_SEA.getDefaultInstance());
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "The Heart of the Sea must not replace a conduit");
        grid.setItem(4, Items.CONDUIT.getDefaultInstance());
        grid.setItem(7, Items.IRON_INGOT.getDefaultInstance());
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "Iron must not replace Sea Platinum");
        grid.setItem(7, ModItems.SEA_PLATINUM_INGOT.get().getDefaultInstance());
        grid.setItem(1, Items.LEATHER.getDefaultInstance());
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "The top center must be empty");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pressureSuitAnvilAndVanillaEnchantments(GameTestHelper test) {
        var player = new net.neoforged.neoforge.common.util.FakePlayer(test.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "PressureSuitQA"));
        var stack = ModItems.PRESSURE_SUIT.get().getDefaultInstance();
        for (var enchantment : List.of(Enchantments.PROTECTION, Enchantments.FIRE_PROTECTION,
                Enchantments.BLAST_PROTECTION, Enchantments.PROJECTILE_PROTECTION, Enchantments.THORNS,
                Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE)) {
            test.assertTrue(TestSupport.enchantment(test.getLevel(), enchantment).value().canEnchant(stack), "Missing armor enchantment " + enchantment);
        }
        test.assertTrue(!Enchantment.areCompatible(TestSupport.enchantment(test.getLevel(), Enchantments.PROTECTION), TestSupport.enchantment(test.getLevel(), Enchantments.FIRE_PROTECTION)),
                "Vanilla protection incompatibility is required");
        stack.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.MENDING), 1);
        stack.setDamageValue(400);
        player.experienceLevel = 30;
        var anvil = new AnvilMenu(0, player.getInventory());
        anvil.getSlot(0).set(stack);
        for (var item : List.of(Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.LEATHER)) {
            anvil.getSlot(1).set(item.getDefaultInstance());
            test.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Unexpected repair material " + item);
        }
        anvil.getSlot(1).set(ModItems.SEA_PLATINUM_INGOT.get().getDefaultInstance());
        anvil.clicked(2, 0, ClickType.PICKUP, player);
        var repaired = anvil.getCarried();
        test.assertTrue(repaired.is(stack.getItem()) && repaired.getDamageValue() == 211
                        && anvil.getSlot(1).getItem().isEmpty()
                        && EnchantmentHelper.getItemEnchantmentLevel(TestSupport.enchantment(test.getLevel(), Enchantments.MENDING), repaired) == 1,
                "One ingot must restore 189 durability and preserve the enchantment");
        player.setItemSlot(EquipmentSlot.CHEST, repaired);
        new ExperienceOrb(test.getLevel(), player.getX(), player.getY(), player.getZ(), 5).playerTouch(player);
        test.assertTrue(repaired.getDamageValue() == 201, "Five XP must restore ten durability");

        var ordinary = ModItems.PRESSURE_SUIT.get().getDefaultInstance();
        var unbreaking = ordinary.copy();
        unbreaking.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.UNBREAKING), 3);
        for (int hit = 0; hit < 64; hit++) {
            ordinary.hurtAndBreak(1, test.getLevel(), null, item -> {});
            unbreaking.hurtAndBreak(1, test.getLevel(), null, item -> {});
        }
        test.assertTrue(ordinary.getDamageValue() == 64 && unbreaking.getDamageValue() < 64,
                "Unbreaking must prevent some durability loss");
        test.succeed();
    }
}
