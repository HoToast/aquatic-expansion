package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.TierSortingRegistry;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaPlatinumEquipmentGameTests {
    private static final String TEMPLATE = SeaPlatinumGameTests.TEMPLATE;

    @GameTest(template = TEMPLATE, batch = "sea_platinum_tool_tier")
    public static void seaPlatinumPickaxeHarvestsNetheriteTierBlocks(GameTestHelper test) {
        var level = test.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        var oldHand = player.getMainHandItem();
        var relativePos = new BlockPos(2, 2, 2);
        var pos = test.absolutePos(relativePos);
        var area = new AABB(pos).inflate(0.5);
        try {
            // Only GameTest resources add this block to the netherite-tier requirement.
            for (Item tool : List.of(Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE,
                    ModItems.SEA_PLATINUM_PICKAXE.get(), ModItems.SEA_PLATINUM_SHOVEL.get())) {
                boolean shouldDrop = tool == Items.NETHERITE_PICKAXE || tool == ModItems.SEA_PLATINUM_PICKAXE.get();
                test.setBlock(relativePos, Blocks.NETHERITE_BLOCK);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                test.assertTrue(player.gameMode.destroyBlock(pos), "Failed to break the test block with " + tool);
                var drops = level.getEntitiesOfClass(ItemEntity.class, area);
                boolean correctDrops = shouldDrop
                        ? drops.size() == 1 && drops.get(0).getItem().is(Items.NETHERITE_BLOCK)
                                && drops.get(0).getItem().getCount() == 1
                        : drops.isEmpty();
                var actual = drops.stream().map(ItemEntity::getItem).toList();
                drops.forEach(Entity::discard);
                test.assertTrue(correctDrops, tool + " should drop " + (shouldDrop ? "one netherite block" : "nothing")
                        + " at " + pos + ", found " + actual);
            }
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, oldHand);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void toolTierAndCombatAttributes(GameTestHelper helper) {
        assertTool(helper, ModItems.SEA_PLATINUM_SWORD.get(), Items.NETHERITE_SWORD, 8.0, 1.6);
        assertTool(helper, ModItems.SEA_PLATINUM_PICKAXE.get(), Items.NETHERITE_PICKAXE, 6.0, 1.2);
        assertTool(helper, ModItems.SEA_PLATINUM_AXE.get(), Items.NETHERITE_AXE, 10.0, 1.0);
        assertTool(helper, ModItems.SEA_PLATINUM_SHOVEL.get(), Items.NETHERITE_SHOVEL, 6.5, 1.0);
        assertTool(helper, ModItems.SEA_PLATINUM_HOE.get(), Items.NETHERITE_HOE, 1.0, 4.0);
        helper.succeed();
    }

    private static void assertTool(GameTestHelper helper, TieredItem tool, Item vanilla, double attack, double speed) {
        var tier = tool.getTier();
        helper.assertTrue(tool.getClass() == vanilla.getClass() && TierSortingRegistry.isTierSorted(tier)
                        && SeaPlatinumGameTests.id("sea_platinum").equals(TierSortingRegistry.getName(tier)),
                "Expected the vanilla tool type and registered Forge tier on " + tool);
        var sortedTiers = TierSortingRegistry.getSortedTiers();
        int tierIndex = sortedTiers.indexOf(tier);
        helper.assertTrue(sortedTiers.indexOf(Tiers.NETHERITE) < tierIndex,
                "Forge must allow netherite harvest tags");
        helper.assertTrue(tier.getLevel() == Tiers.NETHERITE.getLevel()
                        && tier.getSpeed() == 9.0F && tier.getAttackDamageBonus() == 4.0F
                        && tool.getMaxDamage() == 1327 && tool.getEnchantmentValue() == 12,
                "Incorrect tier stats on " + tool);

        var player = helper.makeMockSurvivalPlayer();
        var modifiers = new ItemStack(tool).getAttributeModifiers(EquipmentSlot.MAINHAND);
        player.getAttributes().addTransientAttributeModifiers(modifiers);
        assertAttribute(helper, player, Attributes.ATTACK_DAMAGE, attack, tool.toString());
        assertAttribute(helper, player, Attributes.ATTACK_SPEED, speed, tool.toString());
        helper.assertTrue(modifiers.get(Attributes.ATTACK_DAMAGE).equals(
                        new ItemStack(vanilla).getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE))
                        && modifiers.get(Attributes.ATTACK_SPEED).equals(
                        new ItemStack(vanilla).getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED)),
                "Combat modifiers must match the corresponding netherite tool");
    }

    @GameTest(template = TEMPLATE)
    public static void armorAttributes(GameTestHelper helper) {
        var player = helper.makeMockSurvivalPlayer();
        assertArmor(helper, player, ModItems.SEA_PLATINUM_HELMET.get(), EquipmentSlot.HEAD, 4, 309);
        assertArmor(helper, player, ModItems.SEA_PLATINUM_CHESTPLATE.get(), EquipmentSlot.CHEST, 9, 449);
        assertArmor(helper, player, ModItems.SEA_PLATINUM_LEGGINGS.get(), EquipmentSlot.LEGS, 7, 421);
        assertArmor(helper, player, ModItems.SEA_PLATINUM_BOOTS.get(), EquipmentSlot.FEET, 4, 365);
        helper.assertTrue(player.getArmorValue() == 24, "Full set must supply 24 armor");
        assertAttribute(helper, player, Attributes.ARMOR_TOUGHNESS, 8, "full set");
        assertAttribute(helper, player, Attributes.KNOCKBACK_RESISTANCE, 0, "full set");
        helper.succeed();
    }

    private static void assertArmor(GameTestHelper helper, Player player, ArmorItem armor, EquipmentSlot slot,
            int defense, int durability) {
        helper.assertTrue(armor.getEquipmentSlot() == slot && armor.getDefense() == defense
                        && armor.getMaxDamage() == durability && armor.getToughness() == 2.0F
                        && armor.getEnchantmentValue() == 12 && armor.getEquipSound() == SoundEvents.ARMOR_EQUIP_IRON
                        && armor.getMaterial().getName().equals("aquatic_expansion:sea_platinum"),
                "Incorrect armor, sound, or rendering interface for " + armor);
        var stack = new ItemStack(armor);
        player.setItemSlot(slot, stack);
        player.getAttributes().addTransientAttributeModifiers(stack.getAttributeModifiers(slot));
    }

    private static void assertAttribute(GameTestHelper helper, Player player, Attribute attribute, double value,
            String equipment) {
        helper.assertTrue(Math.abs(player.getAttributeValue(attribute) - value) < 0.001,
                "Expected " + attribute.getDescriptionId() + " of " + value + " on " + equipment);
    }

    @GameTest(template = TEMPLATE)
    public static void craftsFromVanillaLayouts(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var menu = new CraftingMenu(0, helper.makeMockSurvivalPlayer().getInventory());
        Item ingot = ModItems.SEA_PLATINUM_INGOT.get();
        for (String kind : List.of("sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate",
                "leggings", "boots")) {
            var id = SeaPlatinumGameTests.id("sea_platinum_" + kind);
            Item expected = ForgeRegistries.ITEMS.getValue(id);
            helper.assertTrue(expected instanceof TieredItem || expected instanceof ArmorItem,
                    "Expected registered equipment " + id);
            var diamondId = ResourceLocation.withDefaultNamespace("diamond_" + kind);
            var vanilla = (ShapedRecipe) manager.byKey(diamondId).orElseThrow();
            var grid = new TransientCraftingContainer(menu, 3, 3);
            for (int y = 0; y < vanilla.getHeight(); y++) {
                for (int x = 0; x < vanilla.getWidth(); x++) {
                    var ingredient = vanilla.getIngredients().get(y * vanilla.getWidth() + x);
                    if (!ingredient.isEmpty()) {
                        var input = ingredient.test(new ItemStack(Items.DIAMOND)) ? ingot : Items.STICK;
                        grid.setItem(y * 3 + x, new ItemStack(input));
                    }
                }
            }
            var recipe = manager.getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
            var result = recipe.assemble(grid, level.registryAccess());
            helper.assertTrue(recipe.getId().equals(id) && result.is(expected) && result.getCount() == 1,
                    "Expected one " + id + " from the vanilla diamond shape");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void anvilRepairAndEnchantments(GameTestHelper helper) {
        var player = helper.makeMockSurvivalPlayer();
        var ingot = ModItems.SEA_PLATINUM_INGOT.get();
        for (Item item : List.of(ModItems.SEA_PLATINUM_SWORD.get(), ModItems.SEA_PLATINUM_PICKAXE.get(),
                ModItems.SEA_PLATINUM_AXE.get(), ModItems.SEA_PLATINUM_SHOVEL.get(), ModItems.SEA_PLATINUM_HOE.get(),
                ModItems.SEA_PLATINUM_HELMET.get(), ModItems.SEA_PLATINUM_CHESTPLATE.get(),
                ModItems.SEA_PLATINUM_LEGGINGS.get(), ModItems.SEA_PLATINUM_BOOTS.get())) {
            ItemStack damaged = new ItemStack(item);
            damaged.setDamageValue(item.getMaxDamage() / 4);
            helper.assertTrue(!item.isFireResistant() && damaged.canApplyAtEnchantingTable(Enchantments.UNBREAKING),
                    "Expected standard fire and Unbreaking behavior on " + item);
            var anvil = new AnvilMenu(0, player.getInventory());
            anvil.getSlot(0).set(damaged);
            for (Item invalid : List.of(Items.DIAMOND, Items.NETHERITE_INGOT)) {
                anvil.getSlot(1).set(new ItemStack(invalid));
                helper.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Invalid repair material for " + item);
            }
            anvil.getSlot(1).set(new ItemStack(ingot, 2));
            player.experienceLevel = 30;
            anvil.clicked(2, 0, ClickType.PICKUP, player);
            var output = anvil.getCarried();
            helper.assertTrue(output.is(item) && output.getDamageValue() == 0 && player.experienceLevel == 29
                            && anvil.getSlot(0).getItem().isEmpty()
                            && anvil.getSlot(1).getItem().is(ingot) && anvil.getSlot(1).getItem().getCount() == 1,
                    "One ingot and one XP level must repair a quarter durability on " + item);

            var merge = new AnvilMenu(1, player.getInventory());
            var first = new ItemStack(item);
            first.setDamageValue(item.getMaxDamage() / 2);
            var second = first.copy();
            second.enchant(Enchantments.UNBREAKING, 1);
            merge.getSlot(0).set(first);
            merge.getSlot(1).set(second);
            var merged = merge.getSlot(2).getItem();
            helper.assertTrue(merged.is(item) && merged.getDamageValue() == 0
                            && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.UNBREAKING, merged) == 1,
                    "Standard equipment merging must repair and transfer enchantment on " + item);
        }

        ItemStack pickaxe = new ItemStack(ModItems.SEA_PLATINUM_PICKAXE.get());
        helper.assertTrue(pickaxe.canApplyAtEnchantingTable(Enchantments.BLOCK_FORTUNE)
                        && pickaxe.canApplyAtEnchantingTable(Enchantments.SILK_TOUCH)
                        && pickaxe.canApplyAtEnchantingTable(Enchantments.BLOCK_EFFICIENCY)
                        && new ItemStack(ModItems.SEA_PLATINUM_SWORD.get()).canApplyAtEnchantingTable(Enchantments.SHARPNESS)
                        && new ItemStack(ModItems.SEA_PLATINUM_HELMET.get()).canApplyAtEnchantingTable(Enchantments.ALL_DAMAGE_PROTECTION),
                "Expected the corresponding vanilla enchantment categories");
        var bookAnvil = new AnvilMenu(2, player.getInventory());
        bookAnvil.getSlot(0).set(pickaxe);
        bookAnvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.BLOCK_FORTUNE, 3)));
        helper.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_FORTUNE,
                bookAnvil.getSlot(2).getItem()) == 3, "Expected Fortune III from an enchanted book");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void vanillaToolInteractions(GameTestHelper helper) {
        var player = helper.makeMockSurvivalPlayer();
        var pickaxe = new ItemStack(ModItems.SEA_PLATINUM_PICKAXE.get());
        var axe = new ItemStack(ModItems.SEA_PLATINUM_AXE.get());
        var shovel = new ItemStack(ModItems.SEA_PLATINUM_SHOVEL.get());
        var hoe = new ItemStack(ModItems.SEA_PLATINUM_HOE.get());
        var sword = new ItemStack(ModItems.SEA_PLATINUM_SWORD.get());
        helper.assertTrue(pickaxe.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 9.0F
                        && pickaxe.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState())
                        && axe.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) == 9.0F
                        && shovel.getDestroySpeed(Blocks.SAND.defaultBlockState()) == 9.0F
                        && hoe.getDestroySpeed(Blocks.HAY_BLOCK.defaultBlockState()) == 9.0F
                        && sword.getDestroySpeed(Blocks.COBWEB.defaultBlockState()) == 15.0F,
                "Expected vanilla mining categories and Sea Platinum material speed");
        useTool(helper, player, axe, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG);
        useTool(helper, player, shovel, Blocks.GRASS_BLOCK, Blocks.DIRT_PATH);
        useTool(helper, player, hoe, Blocks.DIRT, Blocks.FARMLAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        var target = helper.spawnWithNoFreeWill(EntityType.COW, 1, 1, 1);
        float health = target.getHealth();
        player.getAttributes().addTransientAttributeModifiers(sword.getAttributeModifiers(EquipmentSlot.MAINHAND));
        player.attack(target);
        helper.assertTrue(target.getHealth() < health && sword.getDamageValue() == 1,
                "A normal sword attack must damage the target and consume one durability");
        helper.succeed();
    }

    private static void useTool(GameTestHelper helper, Player player, ItemStack tool, Block input, Block result) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, input);
        helper.setBlock(pos.above(), Blocks.AIR);
        BlockPos absolute = helper.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var hit = new BlockHitResult(Vec3.atCenterOf(absolute).add(0, 0.5, 0), Direction.UP, absolute, false);
        helper.assertTrue(tool.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                && tool.getDamageValue() == 1, "Expected vanilla interaction and one durability on " + tool.getItem());
        helper.assertBlockPresent(result, pos);
    }
}
