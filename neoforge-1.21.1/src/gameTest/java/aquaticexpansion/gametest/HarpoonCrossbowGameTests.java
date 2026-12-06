package aquaticexpansion.gametest;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.item.enchantment.Enchantment;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonCrossbowItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HarpoonCrossbowGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;

    @GameTest(template = TEMPLATE)
    public static void harpoonCrossbowChargeTimingAndIllegalAmmunition(GameTestHelper test) {
        var player = player(test);
        var weapon = ModItems.HARPOON_CROSSBOW.get();
        var stack = new ItemStack(weapon);
        player.setItemInHand(MAIN, stack);
        player.setItemInHand(OFF, new ItemStack(Items.FIREWORK_ROCKET));
        player.getInventory().setItem(9, new ItemStack(Items.ARROW, 4));
        player.getInventory().setItem(10, new ItemStack(Items.TIPPED_ARROW));
        player.getInventory().setItem(11, new ItemStack(Items.SPECTRAL_ARROW));
        test.assertTrue(!weapon.use(test.getLevel(), player, MAIN).getResult().consumesAction(),
                "Vanilla ammunition must not start a survival reload");
        var ammo = ModItems.harpoon(HarpoonVariant.BAMBOO);
        for (int quick = 0; quick <= 3; quick++) {
            stack = new ItemStack(weapon);
            if (quick > 0) stack.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.QUICK_CHARGE), quick);
            player.setItemInHand(MAIN, stack);
            player.getInventory().setItem(12, new ItemStack(ammo, 2));
            int expected = 35 - quick * 5;
            test.assertTrue(CrossbowItem.getChargeDuration(stack, player) == expected, "Incorrect actual draw time");
            reload(test, player, MAIN, expected - 1);
            test.assertTrue(!CrossbowItem.isCharged(stack) && player.getInventory().countItem(ammo) == 2,
                    "Early release charged the weapon or consumed a round");
            reload(test, player, MAIN, expected);
            test.assertTrue(CrossbowItem.isCharged(stack) && player.getInventory().countItem(ammo) == 1,
                    "Exact draw duration must charge and consume one round");
        }
        player.getInventory().setItem(12, ItemStack.EMPTY);
        player.getAbilities().instabuild = true;
        stack = new ItemStack(weapon);
        player.setItemInHand(MAIN, stack);
        reload(test, player, MAIN, 35);
        test.assertTrue(HarpoonCrossbowItem.loadedVariant(stack) == HarpoonVariant.BAMBOO
                        && player.getInventory().countItem(Items.ARROW) == 4,
                "Creative fallback should use synthetic bamboo, not vanilla arrows");
        test.assertTrue(CrossbowItem.getChargeDuration(new ItemStack(Items.CROSSBOW), player) == 25,
                "Vanilla crossbow timing changed");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonCrossbowAllQualitiesAndMultishot(GameTestHelper test) {
        var player = player(test);
        float[] damages = {7.2F, 8.7F, 10.2F, 11.7F, 14.7F};
        for (var variant : HarpoonVariant.values()) {
            var ammo = ModItems.harpoon(variant);
            var other = ModItems.harpoon(variant == HarpoonVariant.BAMBOO ? HarpoonVariant.IRON : HarpoonVariant.BAMBOO);
            for (boolean multishot : new boolean[]{false, true}) {
                var hand = multishot ? OFF : MAIN;
                var ammoHand = multishot ? MAIN : OFF;
                var stack = new ItemStack(ModItems.HARPOON_CROSSBOW.get());
                if (multishot) stack.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.MULTISHOT), 1);
                player.setItemInHand(hand, stack);
                player.setItemInHand(ammoHand, new ItemStack(ammo, 2));
                player.getInventory().setItem(9, new ItemStack(other, 4));
                if (hand == OFF) {
                    test.assertTrue(ammo.use(test.getLevel(), player, MAIN).getResult() == InteractionResult.PASS
                                    && player.getMainHandItem().getCount() == 2,
                            "Main-hand ammunition must let the offhand crossbow handle right-click");
                }
                reload(test, player, hand, 35);
                test.assertTrue(player.getItemInHand(ammoHand).getCount() == 1
                                && player.getInventory().getItem(9).getCount() == 4,
                        "Held ammunition must have priority and Multishot consumes one round");
                stack = ItemStack.parseOptional(test.getLevel().registryAccess(), (CompoundTag) stack.save(test.getLevel().registryAccess()));
                player.setItemInHand(hand, stack);
                player.setItemInHand(ammoHand, new ItemStack(other));
                test.assertTrue(HarpoonCrossbowItem.loadedVariant(stack) == variant, "Saved ammunition quality was lost");
                ModItems.HARPOON_CROSSBOW.get().use(test.getLevel(), player, hand);
                var shots = shots(test, player);
                test.assertTrue(!CrossbowItem.isCharged(stack) && stack.getDamageValue() == (multishot ? 3 : 1)
                                && shots.size() == (multishot ? 3 : 1)
                                && player.getItemInHand(ammoHand).getCount() == 1,
                        "Incorrect shot count, durability or consumption");
                int recoverable = 0;
                for (var shot : shots) {
                    test.assertTrue(shot.variant() == variant && shot.getOwner() == player && shot.shotFromCrossbow(),
                            "Shot did not use the saved ammunition");
                    near(test, shot.getBaseDamage(), damages[variant.ordinal()]);
                    test.assertTrue(Math.abs(shot.getDeltaMovement().length() - 3.15) < 0.1,
                            "Shot must use vanilla crossbow launch power with its vanilla dispersion");
                    if (shot.pickup == HarpoonProjectile.Pickup.ALLOWED) recoverable++;
                    if (!multishot) {
                        var target = test.spawnWithNoFreeWill(EntityType.COW, new Vec3(3.35, 2.0, 2.5));
                        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40.0);
                        target.setHealth(40.0F);
                        shot.tick();
                        near(test, 40.0F - target.getHealth(), damages[variant.ordinal()]);
                        target.discard();
                    }
                    shot.discard();
                }
                test.assertTrue(recoverable == 1, "Multishot must only yield one recoverable harpoon");
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonCrossbowPersistsThroughDropAndPlayerSave(GameTestHelper test) {
        var player = player(test);
        var stack = new ItemStack(ModItems.HARPOON_CROSSBOW.get());
        player.setItemInHand(MAIN, stack);
        player.getInventory().setItem(9, new ItemStack(ModItems.harpoon(HarpoonVariant.SEA_PLATINUM)));
        reload(test, player, MAIN, 35);

        player.setItemInHand(MAIN, ItemStack.EMPTY);
        var drop = player.drop(stack, false);
        test.assertTrue(drop != null, "The charged crossbow did not drop");
        drop.setNoPickUpDelay();
        drop.playerTouch(player);
        test.assertTrue(drop.isRemoved() && HarpoonCrossbowItem.loadedVariant(player.getMainHandItem()) == HarpoonVariant.SEA_PLATINUM,
                "Picking up the crossbow must retain its ammunition");

        player.getInventory().setItem(13, player.getMainHandItem());
        player.setItemInHand(MAIN, ItemStack.EMPTY);
        player.getInventory().selected = 4;
        var restored = player(test);
        restored.load(player.saveWithoutId(new CompoundTag()));
        var savedCrossbow = restored.getInventory().getItem(13);
        test.assertTrue(restored.getInventory().selected == 4
                        && HarpoonCrossbowItem.loadedVariant(savedCrossbow) == HarpoonVariant.SEA_PLATINUM,
                "The player save must retain the selected slot and the stored crossbow's ammunition");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonCrossbowPiercingChecksDamageAndWalls(GameTestHelper test) {
        var player = player(test);
        var level = test.getLevel();
        var ammo = new ItemStack(ModItems.harpoon(HarpoonVariant.BAMBOO));
        var first = test.spawn(EntityType.PIG, new Vec3(2.6, 2.0, 2.5));
        var second = test.spawn(EntityType.PIG, new Vec3(4.2, 2.0, 2.5));
        var behind = test.spawn(EntityType.PIG, new Vec3(6.0, 2.0, 2.5));
        for (var pig : List.of(first, second, behind)) {
            pig.setNoAi(true);
            pig.setNoGravity(true);
        }
        BlockPos wall = test.absolutePos(new BlockPos(5, 2, 2));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        Vec3 start = test.absoluteVec(new Vec3(1.5, 2.3, 2.5));
        var shot = new HarpoonProjectile(level, start, ammo);
        shot.prepareCrossbowShot(player, 1);
        shot.shoot(1, 0, 0, 5.0F, 0);
        level.addFreshEntity(shot);
        shot.tick();
        near(test, first.getMaxHealth() - first.getHealth(), 7.2);
        near(test, second.getMaxHealth() - second.getHealth(), 7.2);
        near(test, behind.getHealth(), behind.getMaxHealth());
        test.assertTrue(shot.getX() < wall.getX() && shot.getX() > wall.getX() - 0.1 && !shot.isRemoved(),
                "A piercing shot must embed immediately at the first solid wall");
        shot.discard();
        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        first.setHealth(first.getMaxHealth());
        second.setHealth(second.getMaxHealth());
        first.invulnerableTime = 0;
        second.invulnerableTime = 0;
        shot = new HarpoonProjectile(level, start, ammo);
        shot.prepareCrossbowShot(player, 1);
        shot.shoot(1, 0, 0, 1.6F, 0);
        level.addFreshEntity(shot);
        shot.tick();
        var stored = shot.saveWithoutId(new CompoundTag());
        shot.discard();
        shot = ModEntityTypes.HARPOON.get().create(level);
        shot.load(stored);
        level.addFreshEntity(shot);
        first.invulnerableTime = 0;
        shot.setPos(start.x, start.y, start.z);
        shot.shoot(1, 0, 0, 5.0F, 0);
        shot.tick();
        near(test, first.getMaxHealth() - first.getHealth(), 7.2);
        near(test, second.getMaxHealth() - second.getHealth(), 7.2);
        near(test, behind.getHealth(), behind.getMaxHealth());
        test.assertTrue(shot.isRemoved(), "Piercing I must stop on the third target without hitting it");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonCrossbowFiresUnderwaterAndRetainsGravity(GameTestHelper test) {
        var player = player(test);
        var level = test.getLevel();
        for (int x = 1; x <= 9; x++) {
            for (int y = 1; y <= 3; y++) {
                level.setBlockAndUpdate(test.absolutePos(new BlockPos(x, y, 2)),
                        (x <= 4 ? Blocks.WATER : Blocks.AIR).defaultBlockState());
            }
        }
        test.assertTrue(level.getFluidState(BlockPos.containing(player.getEyePosition())).is(net.minecraft.tags.FluidTags.WATER),
                "The shooter's eyes should be in the water-filled test lane");
        var weapon = ModItems.HARPOON_CROSSBOW.get();
        player.setItemInHand(MAIN, new ItemStack(weapon));
        player.getInventory().setItem(9, new ItemStack(ModItems.harpoon(HarpoonVariant.FLINT)));
        reload(test, player, MAIN, 35);
        weapon.use(level, player, MAIN);
        var shots = shots(test, player);
        test.assertTrue(shots.size() == 1 && shots.get(0).variant() == HarpoonVariant.FLINT
                        && player.getInventory().getItem(9).isEmpty(),
                "Submerged shooting must use the round charged from the inventory");
        var shot = shots.get(0);
        var start = test.absoluteVec(new Vec3(2.5, 2.3, 2.5));
        shot.setPos(start.x, start.y, start.z);
        shot.setDeltaMovement(1.0, 0.0, 0.0);
        shot.tick();
        test.assertTrue(shot.isInWater() && !shot.isRemoved(), "The fired harpoon must survive while submerged");
        near(test, shot.getDeltaMovement().x, 0.99);
        near(test, shot.getDeltaMovement().y, -0.05);

        start = test.absoluteVec(new Vec3(5.5, 2.3, 2.5));
        shot.setPos(start.x, start.y, start.z);
        shot.setDeltaMovement(-1.5, 0.0, 0.0);
        shot.tick();
        shot.tick();
        test.assertTrue(shot.isInWater() && !shot.isRemoved(), "Air-to-water crossing: water=" + shot.isInWater() + " removed=" + shot.isRemoved()
                + " position=" + shot.position() + " velocity=" + shot.getDeltaMovement());
        near(test, shot.getDeltaMovement().x, -1.5 * 0.99 * 0.99);
        shot.setDeltaMovement(2.0, 0.0, 0.0);
        shot.tick();
        shot.tick();
        shot.tick();
        test.assertTrue(!shot.isInWater() && !shot.isRemoved(), "Water-to-air crossing discarded the shot");
        shot.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonCrossbowDurabilityRecipesAndEnchantments(GameTestHelper test) {
        var player = player(test);
        var item = ModItems.HARPOON_CROSSBOW.get();
        var stack = new ItemStack(item);
        test.assertTrue(stack.getMaxDamage() == 668 && !stack.isStackable(), "Invalid maximum durability");
        for (var enchant : List.of(Enchantments.QUICK_CHARGE, Enchantments.PIERCING, Enchantments.MULTISHOT,
                Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.VANISHING_CURSE)) {
            test.assertTrue(TestSupport.enchantment(test.getLevel(), enchant).value().canEnchant(stack), "Missing enchantment compatibility with " + enchant);
        }
        test.assertTrue(!Enchantment.areCompatible(TestSupport.enchantment(test.getLevel(), Enchantments.PIERCING), TestSupport.enchantment(test.getLevel(), Enchantments.MULTISHOT)), "Piercing and Multishot must conflict");
        stack.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.MENDING), 1);
        stack.setDamageValue(600);
        player.setItemInHand(MAIN, stack);
        test.assertTrue(EnchantmentHelper.getRandomItemWith(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.REPAIR_WITH_XP, player, ItemStack::isDamaged).isPresent(),
                "A worn Harpoon Crossbow must be eligible to receive Mending XP");
        var mendingPlayer = new net.neoforged.neoforge.common.util.FakePlayer(test.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "HarpoonQA"));
        mendingPlayer.setItemInHand(MAIN, stack);
        var orb = new ExperienceOrb(test.getLevel(), player.getX(), player.getY(), player.getZ(), 5);
        orb.playerTouch(mendingPlayer);
        test.assertTrue(stack.getDamageValue() == 590, "Five experience points must restore ten durability through Mending");
        stack.setDamageValue(600);
        player.experienceLevel = 30;
        var anvil = new AnvilMenu(0, player.getInventory());
        anvil.getSlot(0).set(stack);
        for (var material : List.of(Items.CROSSBOW, ModItems.SEA_PLATINUM_INGOT.get(), Items.IRON_INGOT,
                Items.STRING, Items.STICK, Items.TRIPWIRE_HOOK)) {
            anvil.getSlot(1).set(new ItemStack(material));
            test.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Unexpected direct repair material " + material);
        }
        var other = new ItemStack(item);
        other.setDamageValue(500);
        anvil.getSlot(1).set(other);
        var repaired = anvil.getSlot(2).getItem();
        test.assertTrue(repaired.is(item) && repaired.getDamageValue() < 600 && repaired.getDamageValue() >= 0,
                "Anvil must combine two Harpoon Crossbows");

        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        grid.setItem(0, stack);
        grid.setItem(1, other);
        var level = test.getLevel();
        var crafting = grid.asCraftInput();
        var repairRecipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, crafting, level).orElseThrow();
        test.assertTrue(repairRecipe.value().assemble(grid.asCraftInput(), level.registryAccess()).getDamageValue() < 600,
                "The vanilla crafting repair recipe must also work");
        grid.clearContent();
        for (int slot = 0; slot < 3; slot++) grid.setItem(slot, new ItemStack(ModItems.SEA_PLATINUM_INGOT.get()));
        grid.setItem(3, new ItemStack(Items.STRING));
        grid.setItem(4, new ItemStack(Items.CROSSBOW));
        grid.setItem(5, new ItemStack(Items.STRING));
        grid.setItem(7, new ItemStack(Items.TRIPWIRE_HOOK));
        crafting = grid.asCraftInput();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, crafting, level).orElseThrow();
        var crafted = recipe.value().assemble(grid.asCraftInput(), level.registryAccess());
        test.assertTrue(recipe.id().equals(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "harpoon_crossbow"))
                        && crafted.is(item) && crafted.getCount() == 1 && !CrossbowItem.isCharged(crafted),
                "Incorrect crossbow recipe output");
        grid.setItem(4, new ItemStack(Items.BOW));
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "A bow must not substitute for the crossbow");
        grid.setItem(4, crafted);
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "A Harpoon Crossbow must not substitute for the vanilla crossbow");
        grid.setItem(4, new ItemStack(Items.CROSSBOW));
        grid.setItem(7, ItemStack.EMPTY);
        grid.setItem(8, new ItemStack(Items.TRIPWIRE_HOOK));
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "Wrong hook position matched the recipe");

        player.setItemInHand(MAIN, crafted);
        crafted.setDamageValue(667);
        player.setItemInHand(OFF, new ItemStack(ModItems.harpoon(HarpoonVariant.BAMBOO)));
        reload(test, player, MAIN, 35);
        test.assertTrue(crafted.getDamageValue() == 667, "Reload must not damage the weapon");
        item.use(level, player, MAIN);
        test.assertTrue(player.getMainHandItem().isEmpty(), "The final shot must break the weapon");
        shots(test, player).forEach(HarpoonProjectile::discard);
        test.succeed();
    }

    private static Player player(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 start = test.absoluteVec(new Vec3(1.5, 1.0, 2.5));
        player.moveTo(start.x, start.y, start.z, -90.0F, 0.0F);
        player.setNoGravity(true);
        return player;
    }

    private static void reload(GameTestHelper test, Player player, InteractionHand hand, int ticks) {
        test.assertTrue(ModItems.HARPOON_CROSSBOW.get().use(test.getLevel(), player, hand).getResult().consumesAction()
                && player.isUsingItem(), "The requested hand did not begin drawing");
        for (int tick = 0; tick < ticks; tick++) player.tick();
        player.releaseUsingItem();
    }

    private static List<HarpoonProjectile> shots(GameTestHelper test, Player player) {
        Vec3 start = player.getEyePosition();
        return test.getLevel().getEntitiesOfClass(HarpoonProjectile.class, new AABB(start, start).inflate(1));
    }

    private static void near(GameTestHelper test, double actual, double expected) {
        test.assertTrue(Math.abs(actual - expected) < 0.0001, "Expected " + expected + " got " + actual);
    }
}
