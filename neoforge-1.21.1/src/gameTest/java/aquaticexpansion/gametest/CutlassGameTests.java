package aquaticexpansion.gametest;

import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CutlassGameTests {
    private static final String TEMPLATE = SeaPlatinumGameTests.TEMPLATE;

    @GameTest(template = TEMPLATE)
    public static void cutlassAttributesAndTiers(GameTestHelper test) {
        for (CutlassSpec spec : cutlasses()) {
            var stack = new ItemStack(spec.item());
            var player = playerWith(test, stack, false);
            test.assertTrue(BuiltInRegistries.ITEM.get(id(spec.path())) == spec.item(), "Wrong registry ID for " + spec.path());
            near(test, player.getAttributeValue(Attributes.ATTACK_DAMAGE), spec.damage(), spec.path() + " attack damage");
            near(test, player.getAttributeValue(Attributes.ATTACK_SPEED), 1.8, spec.path() + " attack speed");
            near(test, player.getCurrentItemAttackStrengthDelay(), 20.0 / 1.8, spec.path() + " cooldown ticks");
            test.assertTrue(stack.getMaxDamage() == spec.durability() && stack.getMaxStackSize() == 1
                            && spec.item().getTier() == spec.sword().getTier()
                            && spec.item().getEnchantmentValue() == spec.sword().getEnchantmentValue()
                            && stack.canPerformAction(ItemAbilities.SWORD_SWEEP)
                            && !TestSupport.hasModifiers(stack, EquipmentSlot.OFFHAND),
                    "Wrong durability, sword tier, enchantment value, action or offhand attributes for " + spec.path());
            if (spec.repair() != null) {
                test.assertTrue(spec.item().isValidRepairItem(stack, new ItemStack(spec.repair())), "Wrong repair material for " + spec.path());
            }
        }
        test.assertTrue(new ItemStack(ModItems.NETHERITE_CUTLASS.get()).has(DataComponents.FIRE_RESISTANT), "Netherite retains fire resistance");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void cutlassVanillaSweepAndEnchantmentStacking(GameTestHelper test) {
        for (CutlassSpec spec : cutlasses()) {
            checkHit(test, new ItemStack(spec.item()), true, false, true, spec.damage(), 1 + spec.damage() * 0.15);
        }
        for (int level = 1; level <= 3; level++) {
            var cutlass = new ItemStack(ModItems.IRON_CUTLASS.get());
            cutlass.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), level);
            double vanillaRatio = 1.0 - 1.0 / (level + 1);
            checkHit(test, cutlass, true, false, true, 5.5, Math.min(5.5, 1 + 5.5 * (0.15 + vanillaRatio)));
            var vanilla = new ItemStack(Items.IRON_SWORD);
            vanilla.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), level);
            checkHit(test, vanilla, true, false, true, 6.0, 1 + 6 * vanillaRatio);
        }
        checkHit(test, new ItemStack(Items.IRON_SWORD), true, false, true, 6.0, 1.0);
        checkHit(test, new ItemStack(Items.IRON_AXE), true, false, true, 9.0, 0.0);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void cutlassSweepCapIgnoresTargetHealthAndDefenses(GameTestHelper test) {
        var weapon = ironCutlassWithSweepingIII(test);
        var player = playerWith(test, weapon, true);
        player.setOnGround(true);
        var primary = pig(test, 2.5);
        var chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
        primary.setItemSlot(EquipmentSlot.CHEST, chestplate);
        TestSupport.applyEquipment(primary, chestplate, EquipmentSlot.CHEST);
        primary.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200));
        var nearby = pig(test, 3.25);
        var resistant = pig(test, 1.75);
        resistant.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200));
        player.attack(primary);
        test.assertTrue(loss(primary) > 0.0F && loss(primary) < 4.4F, "Primary armor and Resistance reduce the main strike");
        near(test, loss(nearby), 5.5, "Primary armor and Resistance do not reduce the sweep cap");
        near(test, loss(resistant), 4.4, "The secondary target applies its own Resistance to the capped damage");
        primary.discard();
        nearby.discard();
        resistant.discard();

        player = playerWith(test, ironCutlassWithSweepingIII(test), true);
        player.setOnGround(true);
        var lowHealth = pig(test, 2.5);
        lowHealth.setHealth(1.0F);
        nearby = pig(test, 3.25);
        player.attack(lowHealth);
        near(test, lowHealth.getHealth(), 0, "Direct hit still defeats the main target");
        near(test, loss(nearby), 5.5, "A finishing blow uses the full direct damage as the sweep cap");
        lowHealth.discard();
        nearby.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void cutlassSweepCapUsesPlayerPotionEffects(GameTestHelper test) {
        checkPotionSweep(test, MobEffects.DAMAGE_BOOST, 8.5);
        checkPotionSweep(test, MobEffects.WEAKNESS, 1.5);
        test.succeed();
    }

    private static void checkPotionSweep(GameTestHelper test, net.minecraft.core.Holder<MobEffect> effect, double damage) {
        var player = playerWith(test, ironCutlassWithSweepingIII(test), true);
        player.addEffect(new MobEffectInstance(effect, 200));
        player.setOnGround(true);
        var primary = pig(test, 2.5);
        var nearby = pig(test, 3.25);
        player.attack(primary);
        near(test, loss(primary), damage, effect.value().getDescriptionId() + " direct damage");
        near(test, loss(nearby), damage, effect.value().getDescriptionId() + " sweep cap");
        primary.discard();
        nearby.discard();
    }

    private static ItemStack ironCutlassWithSweepingIII(GameTestHelper test) {
        var weapon = new ItemStack(ModItems.IRON_CUTLASS.get());
        weapon.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), 3);
        return weapon;
    }

    @GameTest(template = TEMPLATE)
    public static void cutlassSweepKeepsVanillaConditionsAndMobAttacks(GameTestHelper test) {
        Item iron = ModItems.IRON_CUTLASS.get();
        checkHit(test, new ItemStack(iron), true, true, true, 5.5, 0.0);
        checkHit(test, new ItemStack(iron), false, false, true, Double.NaN, 0.0);
        checkHit(test, new ItemStack(iron), true, false, false, 5.5, 0.0);

        var drowned = test.spawn(EntityType.DROWNED, new Vec3(1.5, 2.0, 2.5));
        drowned.setNoAi(true);
        double baseDamage = drowned.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
        var cutlass = new ItemStack(ModItems.RUSTED_CUTLASS.get());
        cutlass.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), 3);
        drowned.setItemInHand(InteractionHand.MAIN_HAND, cutlass);
        TestSupport.applyEquipment(drowned, cutlass, EquipmentSlot.MAINHAND);
        var primary = pig(test, 2.5);
        var nearby = pig(test, 3.25);
        test.assertTrue(drowned.doHurtTarget(primary) && primary.getHealth() < primary.getMaxHealth(), "Mob melee must hit the main target");
        near(test, loss(nearby), 0.0, "Mob melee has no sweep");
        near(test, drowned.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue(), baseDamage, "Mob retains its own base damage");
        primary.discard();
        nearby.discard();
        drowned.discard();
        test.succeed();
    }

    private static void checkHit(GameTestHelper test, ItemStack weapon, boolean charged, boolean sprinting, boolean grounded,
                                 double direct, double sweep) {
        var player = playerWith(test, weapon, charged);
        player.setSprinting(sprinting);
        player.setOnGround(grounded);
        var primary = pig(test, 2.5);
        var nearby = pig(test, 3.25);
        player.attack(primary);
        if (!Double.isNaN(direct)) {
            near(test, loss(primary), direct, weapon.getItem() + " direct damage");
        } else {
            test.assertTrue(loss(primary) > 0 && loss(primary) < 5.5F, "An uncharged hit should still deal reduced direct damage");
        }
        near(test, loss(nearby), sweep, weapon.getItem() + " secondary damage");
        int wear = weapon.getItem() instanceof SwordItem ? 1 : 2;
        test.assertTrue(weapon.getDamageValue() == wear, "Sweep must preserve standard durability costs");
        primary.discard();
        nearby.discard();
    }

    private static Player playerWith(GameTestHelper test, ItemStack weapon, boolean charge) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 at = test.absoluteVec(new Vec3(1.5, 2.0, 2.5));
        player.moveTo(at.x, at.y, at.z, -90.0F, 0.0F);
        player.setNoGravity(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        TestSupport.applyEquipment(player, weapon, EquipmentSlot.MAINHAND);
        player.resetAttackStrengthTicker();
        if (charge) {
            int cooldown = (int) Math.ceil(player.getCurrentItemAttackStrengthDelay());
            for (int tick = 0; tick <= cooldown; tick++) {
                player.tick();
            }
            test.assertTrue(player.getAttackStrengthScale(0) == 1.0F, "Test must reach full attack charge");
        }
        return player;
    }

    private static LivingEntity pig(GameTestHelper test, double z) {
        var pig = test.spawn(EntityType.PIG, new Vec3(2.5, 2.0, z));
        pig.setNoAi(true);
        pig.setNoGravity(true);
        return pig;
    }

    private static float loss(LivingEntity entity) {
        return entity.getMaxHealth() - entity.getHealth();
    }

    @GameTest(template = TEMPLATE)
    public static void cutlassCraftingAndSmithing(GameTestHelper test) {
        var level = test.getLevel();
        var recipes = level.getRecipeManager();
        var menu = new CraftingMenu(0, test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory());
        for (CutlassSpec spec : cutlasses().subList(0, 6)) {
            var recipe = recipes.byKey(id(spec.path())).orElseThrow().value();
            test.assertTrue(recipe instanceof ShapedRecipe shaped && shaped.getWidth() == 3 && shaped.getHeight() == 3,
                    "Expected a standard 3x3 crafting recipe for " + spec.path());
            List<Item> materials = switch (spec.path()) {
                case "wooden_cutlass" -> List.of(Items.OAK_PLANKS, Items.CHERRY_PLANKS);
                case "stone_cutlass" -> List.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.BLACKSTONE);
                default -> List.of(spec.repair());
            };
            for (Item material : materials) {
                for (boolean mirror : new boolean[] {false, true}) {
                    var grid = new TransientCraftingContainer(menu, 3, 3);
                    grid.setItem(mirror ? 0 : 2, new ItemStack(material));
                    grid.setItem(4, new ItemStack(material));
                    grid.setItem(mirror ? 8 : 6, new ItemStack(Items.STICK));
                    grid.setItem(7, new ItemStack(Items.COPPER_INGOT));
                    var matched = recipes.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow().value();
                    var result = matched.assemble(grid.asCraftInput(), level.registryAccess());
                    test.assertTrue(matched == recipe && result.is(spec.item()) && result.getCount() == 1,
                            "Expected the cutlass via the same recipe in either direction: " + spec.path());
                    grid.setItem(7, new ItemStack(Items.GOLD_INGOT));
                    test.assertTrue(!matched.matches(grid.asCraftInput(), level), "Copper guard is mandatory");
                }
            }
        }
        var diamond = new ItemStack(ModItems.DIAMOND_CUTLASS.get());
        diamond.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), 3);
        diamond.setDamageValue(17);
        CustomData.update(DataComponents.CUSTOM_DATA, diamond, data -> data.putString("CutlassProbe", "retained"));
        var slots = new SimpleContainer(ItemStack.EMPTY, diamond, new ItemStack(Items.NETHERITE_INGOT));
        test.assertTrue(recipes.getRecipeFor(RecipeType.SMITHING, new net.minecraft.world.item.crafting.SmithingRecipeInput(slots.getItem(0), slots.getItem(1), slots.getItem(2)), level).isEmpty(), "Upgrade requires a template");
        slots.setItem(0, new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
        var upgrade = recipes.getRecipeFor(RecipeType.SMITHING, new net.minecraft.world.item.crafting.SmithingRecipeInput(slots.getItem(0), slots.getItem(1), slots.getItem(2)), level).orElseThrow();
        var result = upgrade.value().assemble(new net.minecraft.world.item.crafting.SmithingRecipeInput(slots.getItem(0), slots.getItem(1), slots.getItem(2)), level.registryAccess());
        test.assertTrue(upgrade.value() instanceof SmithingTransformRecipe && upgrade.id().equals(id("netherite_cutlass_smithing"))
                        && result.is(ModItems.NETHERITE_CUTLASS.get()) && result.getCount() == 1
                        && diamond.get(DataComponents.CUSTOM_DATA).equals(result.get(DataComponents.CUSTOM_DATA)) && diamond.getDamageValue() == result.getDamageValue()
                        && diamond.getEnchantments().equals(result.getEnchantments()),
                "Netherite upgrade must copy enchantments, wear and NBT from the diamond cutlass");
        test.assertTrue(recipes.getRecipes().stream().noneMatch(recipe -> {
            var output = recipe.value().getResultItem(level.registryAccess());
            return output.is(ModItems.RUSTED_CUTLASS.get())
                    || output.is(ModItems.NETHERITE_CUTLASS.get()) && recipe != upgrade;
        }), "Rust is unavailable via recipes and Netherite is available only by upgrading");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void cutlassEnchantingDurabilityAndMending(GameTestHelper test) {
        // Inventory and XP only. A logged-in player changes despawn checks for later batches.
        var player = TestSupport.survivalPlayer(test.getLevel());
        test.assertTrue(!test.getLevel().players().contains(player), "Cutlass fixture must stay out of the player list");
        for (CutlassSpec spec : cutlasses()) {
            var stack = new ItemStack(spec.item());
            test.assertTrue(TestSupport.enchantment(test.getLevel(), Enchantments.SHARPNESS).value().isPrimaryItem(stack)
                            && TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE).value().isPrimaryItem(stack)
                            && TestSupport.enchantment(test.getLevel(), Enchantments.UNBREAKING).value().isPrimaryItem(stack) && TestSupport.enchantment(test.getLevel(), Enchantments.MENDING).value().isSupportedItem(stack),
                    "Sword enchantment categories on " + spec.path());
            var anvil = new AnvilMenu(0, player.getInventory());
            anvil.getSlot(0).set(stack);
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), 3)));
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), anvil.getSlot(2).getItem()) == 3,
                    "Anvil must accept Sweeping Edge III");
        }

        var rusted = new ItemStack(ModItems.RUSTED_CUTLASS.get());
        test.assertTrue(!rusted.getItem().isValidRepairItem(rusted, new ItemStack(Items.IRON_INGOT)), "Rust has no registered repair material");
        rusted.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.UNBREAKING), 3);
        for (int hit = 0; hit < 80; hit++) {
            rusted.hurtAndBreak(1, test.getLevel(), null, item -> {});
        }
        test.assertTrue(rusted.getDamageValue() > 0 && rusted.getDamageValue() < 80, "Unbreaking must prevent some durability loss");
        rusted.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.MENDING), 1);
        rusted.setDamageValue(40);
        player.setItemInHand(InteractionHand.MAIN_HAND, rusted);
        var orb = new ExperienceOrb(test.getLevel(), player.getX(), player.getY(), player.getZ(), 3);
        orb.playerTouch(player);
        test.assertTrue(orb.isRemoved() && rusted.getDamageValue() == 34, "Three experience must repair six points with Mending");
        test.succeed();
    }

    private static void near(GameTestHelper test, double actual, double expected, String description) {
        test.assertTrue(Math.abs(actual - expected) < 0.0001, description + ": expected " + expected + ", got " + actual);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    private static List<CutlassSpec> cutlasses() {
        return List.of(
                new CutlassSpec("wooden_cutlass", ModItems.WOODEN_CUTLASS.get(), (SwordItem) Items.WOODEN_SWORD, Items.OAK_PLANKS, 3.5, 59),
                new CutlassSpec("stone_cutlass", ModItems.STONE_CUTLASS.get(), (SwordItem) Items.STONE_SWORD, Items.COBBLESTONE, 4.5, 131),
                new CutlassSpec("iron_cutlass", ModItems.IRON_CUTLASS.get(), (SwordItem) Items.IRON_SWORD, Items.IRON_INGOT, 5.5, 250),
                new CutlassSpec("golden_cutlass", ModItems.GOLDEN_CUTLASS.get(), (SwordItem) Items.GOLDEN_SWORD, Items.GOLD_INGOT, 3.5, 32),
                new CutlassSpec("diamond_cutlass", ModItems.DIAMOND_CUTLASS.get(), (SwordItem) Items.DIAMOND_SWORD, Items.DIAMOND, 6.5, 1561),
                new CutlassSpec("sea_platinum_cutlass", ModItems.SEA_PLATINUM_CUTLASS.get(), ModItems.SEA_PLATINUM_SWORD.get(),
                        ModItems.SEA_PLATINUM_INGOT.get(), 7.5, 1327),
                new CutlassSpec("netherite_cutlass", ModItems.NETHERITE_CUTLASS.get(), (SwordItem) Items.NETHERITE_SWORD,
                        Items.NETHERITE_INGOT, 7.5, 2031),
                new CutlassSpec("rusted_cutlass", ModItems.RUSTED_CUTLASS.get(), (SwordItem) Items.IRON_SWORD, null, 4.5, 83));
    }

    private record CutlassSpec(String path, SwordItem item, SwordItem sword, Item repair, double damage, int durability) {
    }
}
