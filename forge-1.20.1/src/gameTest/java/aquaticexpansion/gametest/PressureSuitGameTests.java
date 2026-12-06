package aquaticexpansion.gametest;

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
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PressureSuitGameTests {
    private static final String TEMPLATE = "sea_platinum_test";

    @GameTest(template = TEMPLATE)
    public static void pressureSuitUsesVanillaChestSlotAndAttributes(GameTestHelper test) {
        var player = test.makeMockSurvivalPlayer();
        var start = test.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 2.5));
        player.setPos(start.x, start.y, start.z);
        player.setNoGravity(true);
        var item = ModItems.PRESSURE_SUIT.get();
        var stack = item.getDefaultInstance();
        test.assertTrue(item.getEquipmentSlot() == EquipmentSlot.CHEST && stack.getMaxDamage() == 756
                        && item.getMaterial().getName().equals("aquatic_expansion:pressure_suit"),
                "Wrong chest slot, maximum durability or texture material");
        var modifiers = stack.getAttributeModifiers(EquipmentSlot.CHEST);
        test.assertTrue(modifiers.size() == 2 && modifiers.get(Attributes.ARMOR).size() == 1
                        && modifiers.get(Attributes.ARMOR_TOUGHNESS).size() == 1
                        && stack.getAttributeModifiers(EquipmentSlot.MAINHAND).isEmpty(),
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
        var player = test.makeMockSurvivalPlayer();
        var level = test.getLevel();
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        for (int slot : new int[]{0, 2, 6, 8}) grid.setItem(slot, Items.LEATHER.getDefaultInstance());
        for (int slot : new int[]{3, 5, 7}) grid.setItem(slot, ModItems.SEA_PLATINUM_INGOT.get().getDefaultInstance());
        grid.setItem(4, Items.CONDUIT.getDefaultInstance());
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var output = recipe.assemble(grid, level.registryAccess());
        test.assertTrue(recipe instanceof ShapedRecipe shape && shape.getWidth() == 3 && shape.getHeight() == 3
                        && recipe.getId().equals(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "pressure_suit"))
                        && output.is(ModItems.PRESSURE_SUIT.get()) && output.getCount() == 1
                        && recipe.getRemainingItems(grid).get(4).isEmpty(),
                "Expected one suit from the ordered recipe, consuming the conduit");
        grid.setItem(4, Items.HEART_OF_THE_SEA.getDefaultInstance());
        test.assertTrue(!recipe.matches(grid, level), "The Heart of the Sea must not replace a conduit");
        grid.setItem(4, Items.CONDUIT.getDefaultInstance());
        grid.setItem(7, Items.IRON_INGOT.getDefaultInstance());
        test.assertTrue(!recipe.matches(grid, level), "Iron must not replace Sea Platinum");
        grid.setItem(7, ModItems.SEA_PLATINUM_INGOT.get().getDefaultInstance());
        grid.setItem(1, Items.LEATHER.getDefaultInstance());
        test.assertTrue(!recipe.matches(grid, level), "The top center must be empty");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pressureSuitAnvilAndVanillaEnchantments(GameTestHelper test) {
        var player = test.makeMockSurvivalPlayer();
        var stack = ModItems.PRESSURE_SUIT.get().getDefaultInstance();
        for (var enchantment : List.of(Enchantments.ALL_DAMAGE_PROTECTION, Enchantments.FIRE_PROTECTION,
                Enchantments.BLAST_PROTECTION, Enchantments.PROJECTILE_PROTECTION, Enchantments.THORNS,
                Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE)) {
            test.assertTrue(enchantment.canEnchant(stack), "Missing armor enchantment " + enchantment);
        }
        test.assertTrue(!Enchantments.ALL_DAMAGE_PROTECTION.isCompatibleWith(Enchantments.FIRE_PROTECTION),
                "Vanilla protection incompatibility is required");
        stack.enchant(Enchantments.MENDING, 1);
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
                        && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.MENDING, repaired) == 1,
                "One ingot must restore 189 durability and preserve the enchantment");
        player.setItemSlot(EquipmentSlot.CHEST, repaired);
        new ExperienceOrb(test.getLevel(), player.getX(), player.getY(), player.getZ(), 5).playerTouch(player);
        test.assertTrue(repaired.getDamageValue() == 201, "Five XP must restore ten durability");

        var ordinary = ModItems.PRESSURE_SUIT.get().getDefaultInstance();
        var unbreaking = ordinary.copy();
        unbreaking.enchant(Enchantments.UNBREAKING, 3);
        var random = RandomSource.create(42);
        for (int hit = 0; hit < 64; hit++) {
            ordinary.hurt(1, random, null);
            unbreaking.hurt(1, random, null);
        }
        test.assertTrue(ordinary.getDamageValue() == 64 && unbreaking.getDamageValue() < 64,
                "Unbreaking must prevent some durability loss");
        test.succeed();
    }
}
