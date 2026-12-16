package aquaticexpansion.gametest;

import aquaticexpansion.gametest.TestSupport;

import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.projectile.FlintlockCombat;
import aquaticexpansion.entity.projectile.FlintlockCombat.DrowningMode;
import aquaticexpansion.entity.projectile.FlintlockPellet;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.FlintlockType;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForgeMod;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FlintlockGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    @GameTest(template = TEMPLATE)
    public static void flintlockAmmunitionAndEnchanting(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        checkRecipe(test, grid, "grapeshot_iron", 6, false);
        checkRecipe(test, grid, "grapeshot_sea_platinum", 3, true);
        test.assertTrue(new ItemStack(ModItems.GRAPESHOT.get()).getMaxStackSize() == 64, "Ammunition stack size");
        for (var gun : guns()) {
            var stack = new ItemStack(gun);
            var book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(TestSupport.enchantment(test.getLevel(), Enchantments.QUICK_CHARGE), 3));
            test.assertTrue(!stack.isDamageableItem() && !stack.isEnchantable()
                            && !gun.supportsEnchantment(stack, TestSupport.enchantment(test.getLevel(), Enchantments.QUICK_CHARGE))
                            && !gun.isBookEnchantable(stack, book),
                    "A flintlock must not have durability or accept enchantments");
            var anvil = new AnvilMenu(0, player.getInventory());
            anvil.setItem(0, 0, stack);
            anvil.setItem(1, 0, book);
            test.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Anvil must reject the enchantment");
        }
        test.succeed();
    }

    private static void checkRecipe(GameTestHelper test, TransientCraftingContainer grid, String name,
                                    int iron, boolean platinum) {
        grid.clearContent();
        grid.setItem(8, new ItemStack(Items.GUNPOWDER));
        for (int i = 0; i < iron; i++) {
            grid.setItem(i, new ItemStack(Items.IRON_NUGGET));
        }
        if (platinum) {
            grid.setItem(6, new ItemStack(ModItems.SEA_PLATINUM_NUGGET.get()));
        }
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name);
        var level = test.getLevel();
        var recipe = level.getRecipeManager().byKey(id).orElseThrow().value();
        test.assertTrue(recipe instanceof ShapelessRecipe, name + " should be a vanilla shapeless recipe");
        var shapeless = (ShapelessRecipe) recipe;
        ItemStack output = shapeless.assemble(grid.asCraftInput(), level.registryAccess());
        test.assertTrue(shapeless.matches(grid.asCraftInput(), level) && output.is(ModItems.GRAPESHOT.get()) && output.getCount() == 12,
                name + " should produce twelve grapeshot");
        grid.setItem(0, ItemStack.EMPTY);
        test.assertTrue(!shapeless.matches(grid.asCraftInput(), level), name + " must require the full ingredients");
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockReloadAndMainHandPriority(GameTestHelper test) {
        Player player = tester(test);
        var pistol = ModItems.FLINTLOCK_PISTOL.get();
        var blunderbuss = ModItems.BLUNDERBUSS.get();
        var main = new ItemStack(pistol);
        var off = new ItemStack(blunderbuss);
        player.setItemInHand(MAIN, main);
        player.setItemInHand(OFF, off);
        player.getInventory().setItem(10, new ItemStack(ModItems.GRAPESHOT.get(), 3));
        test.assertTrue(!pistol.use(test.getLevel(), player, MAIN).getResult().consumesAction()
                && !player.isUsingItem(), "Use must pass through to the offhand without reloading");
        reload(test, player, MAIN, pistol);
        test.assertTrue(ammo(player) == 2, "Pistol consumes one round on completion");

        reload(test, player, OFF, blunderbuss);
        test.assertTrue(!FlintlockItem.toggleReload(player), "Two loaded guns must ignore reload");
        test.assertTrue(ammo(player) == 0, "Blunderbuss consumes two rounds on completion");
        var restored = ItemStack.parse(test.getLevel().registryAccess(), main.save(test.getLevel().registryAccess())).orElseThrow();
        player.setItemInHand(MAIN, restored);
        test.assertTrue(FlintlockItem.isLoaded(main) && FlintlockItem.isLoaded(restored)
                && FlintlockItem.isLoaded(off), "Both loaded states should persist independently in NBT");

        test.assertTrue(FlintlockItem.fireSelected(player), "Fire input should fire a loaded gun");
        var blasts = nearby(test, player.getEyePosition());
        test.assertTrue(blasts.size() == 4 && !FlintlockItem.isLoaded(restored)
                        && FlintlockItem.isLoaded(off) && ammo(player) == 0,
                "One click must fire the main pistol while the offhand gun retains its ammo");
        checkMuzzleSide(test, player, MAIN, blasts);
        blasts.forEach(FlintlockPellet::discard);
        test.assertTrue(FlintlockItem.fireSelected(player), "The next click should fire the loaded offhand gun");
        var secondBlast = nearby(test, player.getEyePosition());
        test.assertTrue(secondBlast.size() == 8 && !FlintlockItem.isLoaded(off) && ammo(player) == 0,
                "The offhand blunderbuss alone should fire eight pellets");
        checkMuzzleSide(test, player, OFF, secondBlast);
        secondBlast.forEach(FlintlockPellet::discard);
        test.assertTrue(!FlintlockItem.fireSelected(player) && nearby(test, player.getEyePosition()).isEmpty(),
                "Both unloaded guns must produce no projectiles");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockOffhandFiresDuringBarnacleRegeneration(GameTestHelper test) {
        var player = tester(test);
        var pistol = ModItems.FLINTLOCK_PISTOL.get();
        player.getInventory().setItem(10, new ItemStack(ModItems.GRAPESHOT.get()));
        player.setItemInHand(OFF, new ItemStack(pistol));
        reload(test, player, OFF, pistol);
        var barnacle = ModItems.BARNACLE_FLINTLOCK.get();
        player.setItemInHand(MAIN, new ItemStack(barnacle));

        test.assertTrue(FlintlockItem.fireSelected(player), "Ready main-hand Barnacle should fire first");
        var initial = nearby(test, player.getEyePosition());
        test.assertTrue(initial.size() == 4 && initial.stream().allMatch(shot -> shot.getType() == ModEntityTypes.BARNACLE_SHOT.get())
                        && FlintlockItem.isLoaded(player.getOffhandItem()), "The first click only fires the Barnacle");
        initial.forEach(FlintlockPellet::discard);

        test.assertTrue(FlintlockItem.fireSelected(player), "The cooling main-hand Barnacle should defer to a loaded pistol");
        var fallback = nearby(test, player.getEyePosition());
        test.assertTrue(fallback.size() == 4 && fallback.stream().allMatch(shot -> shot.getType() == ModEntityTypes.GRAPESHOT_PROJECTILE.get())
                        && !FlintlockItem.isLoaded(player.getOffhandItem()) && player.getCooldowns().isOnCooldown(barnacle),
                "The second click only fires the pistol without altering the Barnacle cooldown");
        checkMuzzleSide(test, player, OFF, fallback);
        fallback.forEach(FlintlockPellet::discard);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockReloadInterruptionsAndCreative(GameTestHelper test) {
        var player = tester(test);
        var pistol = ModItems.FLINTLOCK_PISTOL.get();
        var first = new ItemStack(pistol);
        player.setItemInHand(OFF, first);
        test.assertTrue(!FlintlockItem.toggleReload(player) && !player.isUsingItem(),
                "Empty ammunition must reject reload");
        player.getInventory().add(new ItemStack(ModItems.GRAPESHOT.get(), 4));
        FlintlockItem.toggleReload(player);
        advance(player, 59);
        player.releaseUsingItem();
        assertInterrupted(test, player, first);
        FlintlockItem.toggleReload(player);
        advance(player, 11);
        player.hurt(test.getLevel().damageSources().generic(), 5.0F);
        assertInterrupted(test, player, first);
        FlintlockItem.toggleReload(player);
        advance(player, 10);
        var second = new ItemStack(pistol);
        player.setItemInHand(OFF, second);
        advance(player, 1);
        assertInterrupted(test, player, second);
        FlintlockItem.toggleReload(player);
        advance(player, 20);
        var eye = BlockPos.containing(player.getEyePosition());
        test.getLevel().setBlockAndUpdate(eye, Blocks.WATER.defaultBlockState());
        advance(player, 1);
        assertInterrupted(test, player, second);
        test.assertTrue(!FlintlockItem.toggleReload(player),
                "Submerged eyes must reject starting a reload");
        test.getLevel().setBlockAndUpdate(eye, Blocks.AIR.defaultBlockState());
        player.getInventory().clearContent();
        player.getAbilities().instabuild = true;
        player.setItemInHand(OFF, second);
        reload(test, player, OFF, pistol);
        test.assertTrue(ammo(player) == 0 && FlintlockItem.isLoaded(second),
                "Creative reload should still take the full duration but needs no ammunition");
        test.getLevel().setBlockAndUpdate(eye, Blocks.WATER.defaultBlockState());
        FlintlockItem.fireSelected(player);
        test.assertTrue(FlintlockItem.isLoaded(second) && nearby(test, player.getEyePosition()).isEmpty(),
                "A wet misfire must preserve a loaded round and generate no pellet");
        test.getLevel().setBlockAndUpdate(eye, Blocks.AIR.defaultBlockState());
        FlintlockItem.fireSelected(player);
        var shots = nearby(test, player.getEyePosition());
        test.assertTrue(shots.size() == 4 && !FlintlockItem.isLoaded(second) && ammo(player) == 0,
                "A previously submerged weapon can fire after surfacing");
        shots.forEach(FlintlockPellet::discard);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockReloadDamageThresholds(GameTestHelper test) {
        var guns = List.of(ModItems.FLINTLOCK_PISTOL.get(), ModItems.BLUNDERBUSS.get(),
                ModItems.FLINTLOCK_RIFLE.get(), ModItems.SPYGLASS_FLINTLOCK_RIFLE.get(),
                ModItems.BAYONET_FLINTLOCK_RIFLE.get());
        for (var gun : guns) {
            var player = tester(test);
            boolean rifle = gun.type().rifle();
            float threshold = rifle ? 3.0F : 5.0F;
            var ammunition = rifle ? ModItems.SLUG.get() : ModItems.GRAPESHOT.get();
            var stack = new ItemStack(gun);
            player.setItemInHand(MAIN, stack);
            player.getInventory().setItem(2, new ItemStack(ammunition, 4));
            FlintlockItem.toggleReload(player);
            advance(player, 10);

            for (int hit = 0; hit < 3; hit++) {
                near(test, reloadHit(player, threshold - 0.25F), threshold - 0.25F);
                test.assertTrue(FlintlockItem.isReloading(player) && player.getTicksUsingItem() == 10 + hit,
                        gun.type() + " should retain its progress through multiple sub-threshold hits");
                advance(player, 1);
            }

            player.getAttribute(Attributes.ARMOR).setBaseValue(10.0);
            float armoredDamage = reloadHit(player, threshold + 0.25F);
            test.assertTrue(armoredDamage > 0 && armoredDamage < threshold && FlintlockItem.isReloading(player)
                            && player.getTicksUsingItem() == 13,
                    gun.type() + " should keep reloading when armor reduces a hit below its threshold");
            player.getAttribute(Attributes.ARMOR).setBaseValue(0.0);

            near(test, reloadHit(player, threshold), threshold);
            test.assertTrue(!FlintlockItem.isReloading(player) && !player.isUsingItem()
                            && player.getUseItemRemainingTicks() == 0 && !FlintlockItem.isLoaded(stack)
                            && player.getInventory().countItem(ammunition) == 4,
                    gun.type() + " should stop and clear progress at the exact threshold without consuming ammunition");
            FlintlockItem.toggleReload(player);
            advance(player, 1);
            test.assertTrue(FlintlockItem.isReloading(player) && player.getTicksUsingItem() == 1,
                    gun.type() + " should start a new reload at tick one");
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockReloadDamageRequiresHealthLoss(GameTestHelper test) {
        var player = tester(test);
        var rifle = ModItems.FLINTLOCK_RIFLE.get();
        player.setItemInHand(MAIN, new ItemStack(rifle));
        player.getInventory().setItem(2, new ItemStack(ModItems.SLUG.get()));
        FlintlockItem.toggleReload(player);
        advance(player, 10);

        player.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(6);
            player.setAbsorptionAmount(6.0F);
        near(test, reloadHit(player, 3.0F), 0);
        test.assertTrue(FlintlockItem.isReloading(player), "Fully absorbed damage must not stop reload");
        player.setAbsorptionAmount(0.0F);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 4));
        near(test, reloadHit(player, 3.0F), 0);
        test.assertTrue(FlintlockItem.isReloading(player) && player.getTicksUsingItem() == 10,
                "Damage fully prevented by Resistance must not stop reload");

        player.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200));
        var helmet = new ItemStack(Items.DIAMOND_HELMET);
        helmet.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.PROTECTION), 4);
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        player.setAbsorptionAmount(1.0F);
        float healthLost = reloadHit(player, 4.0F);
        test.assertTrue(healthLost > 0 && healthLost < 3.0F && !FlintlockItem.isReloading(player),
                "Damage above the threshold after armor must interrupt even if Protection, Resistance and absorption reduce health loss");
        test.succeed();
    }

    private static float reloadHit(Player player, float amount) {
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        float before = player.getHealth();
        player.hurt(player.damageSources().cactus(), amount);
        return before - player.getHealth();
    }

    @GameTest(template = TEMPLATE)
    public static void pistolReloadAndOffhandShieldStayExclusive(GameTestHelper test) {
        var level = test.getLevel();
        var player = tester(test);
        player.setItemInHand(OFF, new ItemStack(Items.SHIELD));
        for (var pistol : List.of(ModItems.FLINTLOCK_PISTOL.get(), ModItems.BLUNDERBUSS.get())) {
            var gun = new ItemStack(pistol);
            player.setItemInHand(MAIN, gun);
            player.getInventory().setItem(2, new ItemStack(ModItems.GRAPESHOT.get(), 4));

            Items.SHIELD.use(level, player, OFF);
            advance(player, 5);
            test.assertTrue(player.isBlocking() && !FlintlockItem.isReloading(player), "Shield alone must not start reload");
            test.assertTrue(!FlintlockItem.toggleReload(player) && player.isBlocking()
                            && !FlintlockItem.isReloading(player) && ammo(player) == 4,
                    "Trying to reload during shield use must preserve blocking and ammunition");
            player.releaseUsingItem();

            FlintlockItem.toggleReload(player);
            advance(player, 10);
            Items.SHIELD.use(level, player, OFF);
            test.assertTrue(FlintlockItem.isReloading(player) && !player.isBlocking() && player.getUsedItemHand() == MAIN
                            && player.getTicksUsingItem() == 10,
                    "Trying to raise the shield must not replace a running reload or alter its progress");
            advance(player, 49);
            test.assertTrue(FlintlockItem.isReloading(player) && ammo(player) == 4 && !player.isBlocking(),
                    "No ammunition or blocking before the final tick");
            advance(player, 1);
            test.assertTrue(FlintlockItem.isLoaded(gun) && !FlintlockItem.isReloading(player) && !player.isBlocking()
                            && ammo(player) == 4 - pistol.type().ammo(), "Reload completes normally with no simultaneous block");
            player.releaseUsingItem();
            Items.SHIELD.use(level, player, OFF);
            advance(player, 5);
            test.assertTrue(player.isBlocking(), "The shield works again after reload completes and use is released");
            player.releaseUsingItem();

            var unloaded = new ItemStack(pistol);
            player.setItemInHand(MAIN, unloaded);
            player.getInventory().setItem(2, new ItemStack(ModItems.GRAPESHOT.get(), 4));
            FlintlockItem.toggleReload(player);
            advance(player, 12);
            player.releaseUsingItem();
            Items.SHIELD.use(level, player, OFF);
            advance(player, 5);
            test.assertTrue(player.isBlocking() && !FlintlockItem.isReloading(player)
                            && !FlintlockItem.isLoaded(unloaded) && ammo(player) == 4,
                    "An interrupted reload leaves the shield usable and spends nothing");
            player.releaseUsingItem();
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pistolReloadPoseRejectsStaleUseSnapshots(GameTestHelper test) {
        var level = test.getLevel();
        var player = tester(test);
        for (var pistol : List.of(ModItems.FLINTLOCK_PISTOL.get(), ModItems.BLUNDERBUSS.get())) {
            var gun = new ItemStack(pistol);
            player.setItemInHand(MAIN, gun);
            player.setItemInHand(OFF, new ItemStack(Items.SHIELD));
            player.getInventory().setItem(2, new ItemStack(ModItems.GRAPESHOT.get(), 4));
            FlintlockItem.toggleReload(player);
            advance(player, 12);
            player.setItemInHand(MAIN, new ItemStack(Items.SHIELD));
            test.assertTrue(player.getUseItem() == gun && player.isUsingItem()
                            && !FlintlockItem.isReloading(player) && !player.isBlocking(),
                    "Between a hand change and use-state reconciliation the stale gun is not a real reload");
            advance(player, 1);

            player.setItemInHand(MAIN, gun);
            FlintlockItem.toggleReload(player);
            advance(player, 59);
            player.getInventory().setItem(2, ItemStack.EMPTY);
            advance(player, 1);
            test.assertTrue(!FlintlockItem.isLoaded(gun) && !FlintlockItem.isReloading(player) && !player.isBlocking(),
                    "A failed completion with the button held must not leave an active reload pose");
            player.releaseUsingItem();
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockOffhandFireCoexistsWithMainHandActions(GameTestHelper test) {
        var level = test.getLevel();
        var player = tester(test);
        Vec3 position = test.absoluteVec(new Vec3(1.5, 2, 2.5));
        player.moveTo(position.x, position.y, position.z, -90, 0);
        var gun = ModItems.BARNACLE_FLINTLOCK.get();
        var off = new ItemStack(gun);
        player.setItemInHand(OFF, off);
        player.setItemInHand(MAIN, new ItemStack(Items.IRON_PICKAXE));
        var wall = new BlockPos(3, 3, 2);
        test.setBlock(wall, Blocks.STONE);
        test.assertTrue(FlintlockItem.fireSelected(player) && nearby(test, player.getEyePosition()).size() == 4
                        && player.getMainHandItem().is(Items.IRON_PICKAXE)
                        && level.getBlockState(test.absolutePos(wall)).is(Blocks.STONE),
                "A direct server fire request should use the offhand gun without mining or replacing the pickaxe");
        nearby(test, player.getEyePosition()).forEach(FlintlockPellet::discard);

        test.setBlock(wall, Blocks.AIR);
        var target = test.spawn(EntityType.ZOMBIE, new Vec3(3, 2, 2.5));
        target.setNoAi(true);
        player.setItemInHand(MAIN, new ItemStack(Items.IRON_SWORD));
        float health = target.getHealth();
        player.attack(target);
        test.assertTrue(target.getHealth() < health && nearby(test, player.getEyePosition()).isEmpty(),
                "The main-hand sword should still attack without firing the offhand gun");

        var main = new ItemStack(gun);
        player.setItemInHand(MAIN, main);
        var block = test.absolutePos(wall);
        test.assertTrue(gun.onLeftClickEntity(main, player, target)
                        && !gun.canAttackBlock(Blocks.STONE.defaultBlockState(), level, block, player),
                "A main-hand flintlock must reject vanilla melee and block destruction");

        player.setItemInHand(MAIN, new ItemStack(Items.IRON_SWORD));
        player.getCooldowns().removeCooldown(gun);
        test.assertTrue(FlintlockItem.fireSelected(player), "Fire input should fire the offhand gun at a melee-range target");
        target.discard();
        nearby(test, player.getEyePosition()).forEach(FlintlockPellet::discard);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void barnacleUnderwaterAndSharedRegeneration(GameTestHelper test) {
        var player = tester(test);
        var gun = ModItems.BARNACLE_FLINTLOCK.get();
        player.setItemInHand(OFF, new ItemStack(gun));
        test.getLevel().setBlockAndUpdate(BlockPos.containing(player.getEyePosition()), Blocks.WATER.defaultBlockState());
        test.assertTrue(FlintlockItem.fireSelected(player), "Barnacle fires underwater from the offhand");
        var shots = nearby(test, player.getEyePosition());
        test.assertTrue(shots.size() == 4 && shots.stream().allMatch(shot -> shot.getType() == ModEntityTypes.BARNACLE_SHOT.get()),
                "Barnacle fire creates four barnacle pellets");
        shots.forEach(FlintlockPellet::discard);
        player.setItemInHand(MAIN, new ItemStack(gun));
        for (int i = 0; i < 120; i++) {
            test.assertTrue(!FlintlockItem.fireSelected(player), "Shared main-hand regeneration tick " + i);
            var main = player.getMainHandItem();
            player.setItemInHand(MAIN, ItemStack.EMPTY);
            test.assertTrue(!FlintlockItem.fireSelected(player), "Shared offhand regeneration tick " + i);
            player.setItemInHand(MAIN, main);
            player.getCooldowns().tick();
        }
        test.assertTrue(FlintlockItem.fireSelected(player) && ammo(player) == 0,
                "Both hands are ready immediately when regeneration ends");
        nearby(test, player.getEyePosition()).forEach(FlintlockPellet::discard);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockShotPatternsAndBatchDamage(GameTestHelper test) {
        checkDamage(test, FlintlockType.PISTOL, DrowningMode.NONE, false, false, 28);
        checkDamage(test, FlintlockType.BLUNDERBUSS, DrowningMode.NONE, false, false, 52);
        checkDamage(test, FlintlockType.BARNACLE, DrowningMode.PER_PELLET, false, false, 24);
        checkDamage(test, FlintlockType.BARNACLE, DrowningMode.PER_PELLET, true, false, 16);
        checkDamage(test, FlintlockType.BARNACLE, DrowningMode.PER_PELLET, false, false, 10, 18.88F);
        var level = test.getLevel();
        var server = level.getServer();
        var saved = level.getDifficulty();
        try {
            var difficulties = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
            for (int i = 0; i < difficulties.size(); i++) {
                server.setDifficulty(difficulties.get(i), true);
                checkDamage(test, FlintlockType.BARNACLE, DrowningMode.ONCE_PER_TARGET, false, true, 10 + 4 * i);
                checkDamage(test, FlintlockType.BARNACLE, DrowningMode.ONCE_PER_TARGET, true, true, 8 + 4 * i);
            }
        } finally {
            server.setDifficulty(saved, true);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockScatterUsesThreeDimensionalCone(GameTestHelper test) {
        var level = test.getLevel();
        var shooter = tester(test);
        shooter.getRandom().setSeed(205931L);
        Vec3 muzzle = test.absoluteVec(new Vec3(1.5, 2.4, 2.5));
        var axes = List.of(EAST, new Vec3(1, 1, -1).normalize(), new Vec3(0, 1, 0));
        for (var type : FlintlockType.values()) {
            if (type.rifle()) continue;
            double limit = expectedHalfAngle(type);
            for (var axis : axes) {
                double maximum = 0.0;
                for (int volley = 0; volley < 40; volley++) {
                    var hand = (volley & 1) == 0 ? MAIN : OFF;
                    test.assertTrue(FlintlockCombat.fire(level, shooter, hand, muzzle, axis, type,
                            type.damage(), type.pellets(), DrowningMode.NONE, UUID.randomUUID()), "Shot should spawn");
                    var shots = nearby(test, muzzle);
                    test.assertTrue(shots.size() == type.pellets(), "Wrong pellet count for " + type);
                    test.assertTrue(shots.stream().map(FlintlockPellet::getDeltaMovement).distinct().count() == shots.size(),
                            "Pellets should be sampled independently");
                    for (var shot : shots) {
                        Vec3 velocity = shot.getDeltaMovement();
                        near(test, velocity.length(), 6.3);
                        double angle = angleTo(axis, velocity);
                        test.assertTrue(angle <= limit + 1.0E-9, "Pellet escaped " + type + " cone at " + angle);
                        maximum = Math.max(maximum, angle);
                        shot.discard();
                    }
                }
                test.assertTrue(maximum > limit * 0.98, "Spread did not approach the edge of the " + type + " cone");
                LogUtils.getLogger().info("{} axis {} observed maximum {}° / {}°", type, axis, maximum, limit);
            }
        }
        test.succeed();
    }

    private static void checkDamage(GameTestHelper test, FlintlockType type, DrowningMode mode,
                                    boolean waterBreathing, boolean captain, float expected) {
        checkDamage(test, type, mode, waterBreathing, captain, 0, expected);
    }

    private static void checkDamage(GameTestHelper test, FlintlockType type, DrowningMode mode,
                                    boolean waterBreathing, boolean captain, int armor, float expected) {
        var level = test.getLevel();
        var target = test.spawn(EntityType.PIG, new Vec3(3.1, 2.0, 2.5));
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        target.getAttribute(Attributes.ARMOR).setBaseValue(armor);
        target.setHealth(100.0F);
        if (waterBreathing) target.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 200));
        Vec3 muzzle = test.absoluteVec(new Vec3(1.5, 2.4, 2.5));
        var shooter = tester(test);
        UUID batch = UUID.randomUUID();
        if (captain) {
            test.assertTrue(FlintlockCombat.fireCaptain(shooter, OFF, muzzle, EAST)
                            && !FlintlockCombat.fireCaptain(shooter, MAIN, muzzle, EAST),
                    "Captain shares one regeneration timer across weapons and hands");
        } else {
            test.assertTrue(FlintlockCombat.fire(level, shooter, MAIN, muzzle, EAST, type, type.damage(),
                    type.pellets(), mode, batch), "Shot should spawn");
        }
        var shots = nearby(test, muzzle);
        test.assertTrue(shots.size() == type.pellets(), "Wrong pellet count for " + type);
        test.assertTrue(shots.stream().map(FlintlockPellet::getDeltaMovement).distinct().count() == shots.size(),
                "Pellets should have independent spread");
        Vec3 response = null;
        for (FlintlockPellet pellet : shots) {
            var velocity = pellet.getDeltaMovement();
            near(test, velocity.length(), 6.3);
            test.assertTrue(angleTo(EAST, velocity) <= expectedHalfAngle(type), "Pellet escaped " + type + " cone");
            if (!captain) test.assertTrue(pellet.saveWithoutId(new CompoundTag()).getUUID("Batch").equals(batch),
                    "All pellets must share the shot batch");
            pellet.tick();
            test.assertTrue(pellet.isRemoved(), "Pellet must be consumed by a hit");
            if (response == null) response = target.getDeltaMovement();
            else near(test, target.getDeltaMovement().distanceTo(response), 0.0);
        }
        near(test, target.getHealth(), 100.0 - expected);
        test.assertTrue(!target.hurt(level.damageSources().generic(), 1.0F),
                "Ordinary damage is still subject to vanilla invulnerability");
        target.discard();
    }

    private static double expectedHalfAngle(FlintlockType type) {
        return switch (type) {
            case PISTOL -> 2.75;
            case BLUNDERBUSS -> 5.5;
            case BARNACLE -> 2.0;
            case RIFLE, SCOPED_RIFLE, BAYONET_RIFLE -> 0.0;
        };
    }

    @GameTest(template = TEMPLATE)
    public static void rifleReloadAimAndOffhand(GameTestHelper test) {
        var level = test.getLevel();
        var player = tester(test);
        var rifle = ModItems.FLINTLOCK_RIFLE.get();
        ItemStack main = new ItemStack(rifle);
        var pistol = new ItemStack(ModItems.FLINTLOCK_PISTOL.get());
        CustomData.update(DataComponents.CUSTOM_DATA, pistol, data -> data.putBoolean("aquatic_expansion:loaded", true));
        player.setItemInHand(MAIN, main);
        player.setItemInHand(OFF, pistol);
        player.getInventory().setItem(2, new ItemStack(ModItems.SLUG.get(), 2));
        test.assertTrue(!FlintlockItem.fireSelected(player) && FlintlockItem.isLoaded(pistol),
                "A rifle in the main hand locks offhand firing");
        test.assertTrue(FlintlockItem.toggleReload(player), "Reload starts in the main hand");
        advance(player, 79);
        test.assertTrue(FlintlockItem.isReloading(player) && !FlintlockItem.isAiming(player)
                        && player.getInventory().countItem(ModItems.SLUG.get()) == 2,
                "No item is spent before tick 80");
        advance(player, 1);
        test.assertTrue(!player.isUsingItem() && player.getInventory().countItem(ModItems.SLUG.get()) == 1,
                "Reload must end without forced aim");
        rifle.use(level, player, MAIN);
        test.assertTrue(FlintlockItem.isAiming(player), "Held use can start aiming after completion");
        test.assertTrue(FlintlockItem.fireSelected(player) && !FlintlockItem.isAiming(player) && !FlintlockItem.isLoaded(main),
                "Aim permits one shot and ends when the rifle becomes unloaded");
        var shots = nearby(test, player.getEyePosition());
        test.assertTrue(shots.size() == 1 && shots.get(0).getType() == ModEntityTypes.SLUG_PROJECTILE.get(), "One slug");
        near(test, shots.get(0).getDeltaMovement().distanceTo(player.getLookAngle().scale(12.6)), 0);
        shots.get(0).discard();
        CustomData.update(DataComponents.CUSTOM_DATA, main, data -> data.putBoolean("aquatic_expansion:loaded", true));
        player.setItemInHand(MAIN, ItemStack.EMPTY);
        player.setItemInHand(OFF, main);
        test.assertTrue(!rifle.use(level, player, OFF).getResult().consumesAction()
                && !FlintlockItem.fireSelected(player) && FlintlockItem.isLoaded(main), "Cannot use or fire a rifle from the offhand");

        var shield = new ItemStack(Items.SHIELD);
        player.setItemInHand(OFF, shield);
        player.startUsingItem(OFF);
        test.assertTrue(player.isUsingItem(), "The shield can be used without a held rifle");
        player.setItemInHand(MAIN, main);
        advance(player, 1);
        test.assertTrue(!player.isUsingItem(), "Equipping a rifle stops existing offhand use");
        player.startUsingItem(OFF);
        test.assertTrue(!player.isUsingItem() && player.getOffhandItem() == shield, "Shield use is blocked and the stack retained");

        rifle.use(level, player, MAIN);
        var eye = BlockPos.containing(player.getEyePosition());
        test.getLevel().setBlockAndUpdate(eye, Blocks.WATER.defaultBlockState());
        advance(player, 1);
        test.assertTrue(!player.isUsingItem() && FlintlockItem.isLoaded(main) && !FlintlockItem.fireSelected(player),
                "Entering water cancels aim and prevents firing without losing the chambered slug");
        test.getLevel().setBlockAndUpdate(eye, Blocks.AIR.defaultBlockState());
        player.setItemInHand(OFF, new ItemStack(Items.TOTEM_OF_UNDYING));
        player.hurt(level.damageSources().generic(), 100);
        test.assertTrue(player.isAlive() && player.getHealth() == 1.0F && player.getOffhandItem().isEmpty(),
                "The passive offhand totem still protects a player holding a rifle");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void allRiflesReloadAtTickEightyAndRestartAfterInterruption(GameTestHelper test) {
        var level = test.getLevel();
        var player = tester(test);
        var ammo = ModItems.SLUG.get();
        for (var rifle : List.of(ModItems.FLINTLOCK_RIFLE.get(), ModItems.SPYGLASS_FLINTLOCK_RIFLE.get(),
                ModItems.BAYONET_FLINTLOCK_RIFLE.get())) {
            ItemStack stack = new ItemStack(rifle);
            player.setItemInHand(MAIN, stack);
            player.getInventory().setItem(2, new ItemStack(ammo, 2));
            rifle.use(level, player, MAIN);
            advance(player, 81);
            test.assertTrue(FlintlockItem.isAiming(player) && !FlintlockItem.isLoaded(stack)
                    && player.getInventory().countItem(ammo) == 2, "Unloaded aim must not reload");
            FlintlockItem.toggleReload(player);
            advance(player, 79);
            FlintlockItem.toggleReload(player);
            test.assertTrue(!FlintlockItem.isLoaded(stack) && !FlintlockItem.isAiming(player)
                    && !player.isUsingItem() && player.getInventory().countItem(ammo) == 2, "Cancel on tick 79 spends no ammo");
            FlintlockItem.toggleReload(player);
            advance(player, 79);
            test.assertTrue(FlintlockItem.isReloading(player) && !FlintlockItem.isLoaded(stack)
                    && player.getInventory().countItem(ammo) == 2, "The next reload must start over");
            advance(player, 1);
            test.assertTrue(!player.isUsingItem() && FlintlockItem.isLoaded(stack)
                    && player.getInventory().countItem(ammo) == 1, "Tick 80 consumes one slug and stops");
            rifle.use(level, player, MAIN);
            test.assertTrue(FlintlockItem.isAiming(player) && !FlintlockItem.toggleReload(player)
                    && FlintlockItem.isAiming(player), "Reload leaves loaded aim alone");
            advance(player, 2);
            test.assertTrue(player.getInventory().countItem(ammo) == 1, "Holding aim must not spend a second slug");
            player.releaseUsingItem();
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rifleBayonetAttackAndAttributes(GameTestHelper test) {
        var player = tester(test);
        var rifle = ModItems.BAYONET_FLINTLOCK_RIFLE.get();
        ItemStack stack = new ItemStack(rifle);
        player.setItemInHand(MAIN, stack);
        advance(player, 1);
        near(test, player.getAttributeValue(Attributes.ATTACK_DAMAGE), 6);
        near(test, player.getAttributeValue(Attributes.ATTACK_SPEED), 1);
        var reach = Attributes.ENTITY_INTERACTION_RANGE;
        near(test, player.getAttributeValue(reach) - player.getAttributeBaseValue(reach), 0.5);
        test.assertTrue(!TestSupport.hasModifiers(stack, EquipmentSlot.OFFHAND),
                "Bayonet attributes apply only to the main hand");
        var target = test.spawn(EntityType.PIG, new Vec3(3.0, 2.0, 2.5));
        target.setNoAi(true);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putBoolean("aquatic_expansion:loaded", true));
        rifle.use(test.getLevel(), player, MAIN);
        advance(player, 20);
        player.attack(target);
        near(test, target.getHealth(), target.getMaxHealth() - 6);
        test.assertTrue(!player.isUsingItem() && FlintlockItem.isLoaded(stack), "Bayonet stops aim and keeps the loaded slug");
        target.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rifleRecipesPreserveChamberAndOrder(GameTestHelper test) {
        var player = tester(test);
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        for (String id : List.of("slug_iron", "slug_copper", "spyglass_flintlock_rifle", "bayonet_flintlock_rifle")) {
            var level = test.getLevel();
            var recipe = level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, id))
                    .orElseThrow().value();
            if (!(recipe instanceof net.minecraft.world.item.crafting.CraftingRecipe crafting)) {
                throw new IllegalStateException(id + " is not a crafting recipe");
            }
            grid.clearContent();
            if (id.startsWith("slug")) {
                grid.setItem(4, new ItemStack(Items.GUNPOWDER));
                grid.setItem(0, new ItemStack(id.endsWith("iron") ? Items.IRON_INGOT : Items.COPPER_INGOT));
                ItemStack result = crafting.assemble(grid.asCraftInput(), level.registryAccess());
                test.assertTrue(crafting.matches(grid.asCraftInput(), level) && result.is(ModItems.SLUG.get())
                                && result.getCount() == 6 && result.getMaxStackSize() == 64, "Six stackable slugs");
            } else {
                boolean scope = id.startsWith("spyglass");
                var input = new ItemStack(ModItems.FLINTLOCK_RIFLE.get());
                CustomData.update(DataComponents.CUSTOM_DATA, input, data -> data.putBoolean("aquatic_expansion:loaded", true));
                CustomData.update(DataComponents.CUSTOM_DATA, input, data -> data.putInt("custom_data", 7));
                ItemStack second = new ItemStack(scope ? Items.SPYGLASS : Items.STICK);
                grid.setItem(3, input);
                grid.setItem(4, second);
                if (!scope) grid.setItem(5, new ItemStack(Items.IRON_INGOT));
                test.assertTrue(crafting.matches(grid.asCraftInput(), level) && !crafting.canCraftInDimensions(2, 2),
                        "Upgrades require the crafting table and the right order");
                var upgraded = crafting.assemble(grid.asCraftInput(), level.registryAccess());
                test.assertTrue(upgraded.is(scope ? ModItems.SPYGLASS_FLINTLOCK_RIFLE.get()
                        : ModItems.BAYONET_FLINTLOCK_RIFLE.get()) && upgraded.get(DataComponents.CUSTOM_DATA).equals(input.get(DataComponents.CUSTOM_DATA))
                        , "Variant and loaded data");
                grid.setItem(3, second);
                grid.setItem(4, input);
                test.assertTrue(!crafting.matches(grid.asCraftInput(), level), "Reverse layouts are rejected");
                grid.setItem(3, upgraded);
                grid.setItem(4, second);
                test.assertTrue(!crafting.matches(grid.asCraftInput(), level), "A modified rifle cannot be upgraded again");
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rifleSlugPiercesFourEntities(GameTestHelper test) {
        var level = test.getLevel();
        var player = tester(test);
        Vec3 origin = test.absoluteVec(new Vec3(1.0, 12, 2.5));
        var targets = new java.util.ArrayList<net.minecraft.world.entity.animal.Pig>();
        for (int index = 0; index < 5; index++) {
            var pig = test.spawn(EntityType.PIG, new Vec3(2.4 + 2 * index, 11.6, 2.5));
            pig.setNoAi(true);
            pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            pig.setHealth(100);
            targets.add(pig);
        }
        try {
            for (var type : List.of(FlintlockType.RIFLE, FlintlockType.SCOPED_RIFLE, FlintlockType.BAYONET_RIFLE)) {
                test.assertTrue(FlintlockCombat.fire(level, player, MAIN, origin, EAST, type, type.damage(),
                        type.pellets(), DrowningMode.NONE, UUID.randomUUID()), "Rifle shot must spawn");
                var shots = nearby(test, origin);
                test.assertTrue(shots.size() == 1, "Only one projectile per rifle shot");
                var slug = shots.get(0);
                near(test, slug.getDeltaMovement().distanceTo(EAST.scale(12.6)), 0);
                slug.tick();
                test.assertTrue(slug.isRemoved(), "The slug expires on its fourth damaging hit");
                for (int index = 0; index < targets.size(); index++) {
                    var target = targets.get(index);
                    near(test, target.getHealth(), 60 + 10 * index);
                    target.invulnerableTime = 0;
                    target.setHealth(100);
                }
            }
        } finally {
            targets.forEach(net.minecraft.world.entity.Entity::discard);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockHeadshotsUseSweptHeadRegionPerPellet(GameTestHelper test) {
        var level = test.getLevel();
        var shooter = tester(test);
        var zombie = test.spawn(EntityType.ZOMBIE, new Vec3(3.5, 2, 2.5));
        zombie.setBaby(false);
        zombie.setNoAi(true);
        zombie.setItemInHand(MAIN, ItemStack.EMPTY);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(10);
        zombie.setHealth(100);
        Vec3 head = new Vec3(zombie.getX() - 2, zombie.getEyeY(), zombie.getZ());
        Vec3 torso = head.add(0, -0.8, 0);
        Vec3 graze = head.add(0, 0, 0.27);
        var type = FlintlockType.BLUNDERBUSS;
        test.assertTrue(FlintlockCombat.fire(level, shooter, MAIN, head, EAST, type, type.damage(),
                type.pellets(), DrowningMode.NONE, UUID.randomUUID()), "The blunderbuss fires");
        var volley = nearby(test, head);
        test.assertTrue(volley.size() == 8, "The blunderbuss still spawns eight pellets");
        double expectedHealth = 100;
        var origins = List.of(head, torso, graze);
        for (int index = 0; index < origins.size(); index++) {
            var pellet = volley.get(index);
            pellet.setPos(origins.get(index));
            pellet.setDeltaMovement(EAST.scale(FlintlockCombat.PELLET_SPEED));
            pellet.tick();
            test.assertTrue(pellet.isRemoved(), "Head, torso and head-side grazing rays are all entity impacts");
            float input = index == 0 ? 9.75F : 6.5F;
            expectedHealth -= net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(zombie, input, level.damageSources().generic(), 10, 0);
            near(test, zombie.getHealth(), expectedHealth);
        }
        volley.forEach(FlintlockPellet::discard);
        zombie.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "rifle_headshot")
    public static void rifleSlugHeadshotsDoNotAmplifyPiercingBase(GameTestHelper test) {
        var level = test.getLevel();
        var shooter = tester(test);
        // The shot is longer than the template. Keep its path above neighboring fixtures.
        Vec3 start = test.absoluteVec(new Vec3(1.0, 12, 2.5));
        Vec3 origin = new Vec3(start.x, level.getMaxBuildHeight() - 16, start.z);
        var targets = new java.util.ArrayList<net.minecraft.world.entity.monster.Zombie>();
        try {
            for (int index = 0; index < 5; index++) {
                var target = test.spawn(EntityType.ZOMBIE, new Vec3(2.4 + 2 * index, 10.5, 2.5));
                target.setNoAi(true);
                target.setBaby(false);
                target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
                target.getAttribute(Attributes.ARMOR).setBaseValue(0);
                target.setHealth(100);
                target.setPos(target.getX(), origin.y - target.getEyeHeight(), target.getZ());
                targets.add(target);
            }
            for (var rifle : List.of(FlintlockType.RIFLE, FlintlockType.SCOPED_RIFLE, FlintlockType.BAYONET_RIFLE)) {
                FlintlockCombat.fire(level, shooter, MAIN, origin, EAST, rifle, rifle.damage(), rifle.pellets(),
                        DrowningMode.NONE, UUID.randomUUID());
                var slug = nearby(test, origin).get(0);
                slug.tick();
                test.assertTrue(slug.isRemoved(), "The fourth hit still removes the slug");
                for (int index = 0; index < targets.size(); index++) {
                    var target = targets.get(index);
                    near(test, target.getHealth(), 40 + 15 * index);
                    target.invulnerableTime = 0;
                    target.setHealth(100);
                }
            }
        } finally {
            targets.forEach(net.minecraft.world.entity.Entity::discard);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rifleSlugHitsDragonHeadOnce(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 origin = test.absoluteVec(new Vec3(1, 15, 2.5));
        var dragon = EntityType.ENDER_DRAGON.create(level);
        test.assertTrue(dragon != null, "Create a dragon with vanilla parts");
        dragon.setPos(origin.add(7, 0, 0));
        for (var part : dragon.getSubEntities()) {
            part.setPos(origin.add(30, 0, 0));
            if (part.name.equals("body")) {
                part.setPos(origin.add(8, -0.5, 0));
            }
        }
        dragon.head.setPos(origin.add(2, -0.5, 0));
        test.assertTrue(level.addFreshEntity(dragon), "The server must register all dragon parts");
        try {
            var shooter = tester(test);
            FlintlockCombat.fire(level, shooter, MAIN, origin, EAST, FlintlockType.RIFLE, 40, 1,
                    DrowningMode.NONE, UUID.randomUUID());
            var slug = nearby(test, origin).get(0);
            slug.tick();
            near(test, dragon.getHealth(), dragon.getMaxHealth() - 60);
            near(test, slug.saveWithoutId(new CompoundTag()).getFloat("Physical"), 30);
            slug.discard();
        } finally {
            dragon.discard();
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rifleSlugRemembersPiercedTargets(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 origin = test.absoluteVec(new Vec3(1.5, 2.45, 2.5));
        var target = test.spawn(EntityType.PIG, new Vec3(2.5, 2, 2.5));
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        target.setHealth(100);
        target.getAttribute(Attributes.ARMOR).setBaseValue(20);
        var shooter = tester(test);
        FlintlockCombat.fire(level, shooter, MAIN, origin, EAST, FlintlockType.RIFLE, 40, 1,
                DrowningMode.NONE, UUID.randomUUID());
        var slug = nearby(test, origin).get(0);
        slug.setDeltaMovement(EAST.scale(1.5));
        slug.tick();
        float health = target.getHealth();
        test.assertTrue(health > 60 && health < 100, "First hit must apply the target's armor");
        var saved = slug.saveWithoutId(new CompoundTag());
        near(test, saved.getFloat("Physical"), 30);
        slug.discard();
        target.invulnerableTime = 0;
        var resumed = ModEntityTypes.SLUG_PROJECTILE.get().create(level);
        resumed.load(saved);
        resumed.setPos(origin);
        var next = test.spawn(EntityType.PIG, new Vec3(3.8, 2, 2.5));
        next.setNoAi(true);
        next.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        next.setHealth(100);
        resumed.setDeltaMovement(EAST.scale(3.0));
        resumed.tick();
        near(test, target.getHealth(), health);
        near(test, next.getHealth(), 70);
        resumed.discard();
        next.discard();
        target.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rifleSlugRangeGravityAndWater(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 origin = test.absoluteVec(new Vec3(1.5, 220.3, 2.5));
        var dry = ModEntityTypes.SLUG_PROJECTILE.get().create(level);
        dry.setPos(origin);
        dry.setDeltaMovement(0, 12.6, 0);
        for (int ticks = 0; ticks < 5; ticks++) {
            dry.tick();
            near(test, dry.getDeltaMovement().y, 12.6);
        }
        near(test, dry.getY() - origin.y, 63);
        dry.tick();
        test.assertTrue(dry.getDeltaMovement().y < 12.6, "Gravity takes effect when the shot crosses 64 blocks");
        for (int ticks = 0; !dry.isRemoved() && ticks < 30; ticks++) dry.tick();
        test.assertTrue(dry.isRemoved(), "Slug expires at its range");
        near(test, dry.getY() - origin.y, 256);

        var water = BlockPos.containing(origin.add(2, 0, 0));
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        var wet = ModEntityTypes.SLUG_PROJECTILE.get().create(level);
        wet.setPos(origin);
        wet.setDeltaMovement(EAST.scale(12.6));
        wet.tick();
        near(test, wet.getDeltaMovement().x, 10.08);
        near(test, wet.getDeltaMovement().y, -FlintlockCombat.PELLET_GRAVITY);
        var reloaded = ModEntityTypes.SLUG_PROJECTILE.get().create(level);
        reloaded.load(wet.saveWithoutId(new CompoundTag()));
        reloaded.tick();
        near(test, reloaded.getDeltaMovement().x, 10.08);
        near(test, reloaded.getDeltaMovement().y, -2 * FlintlockCombat.PELLET_GRAVITY);
        level.setBlockAndUpdate(water, Blocks.AIR.defaultBlockState());
        test.succeed();
    }

    private static double angleTo(Vec3 axis, Vec3 velocity) {
        return Math.toDegrees(Math.atan2(axis.cross(velocity).length(), axis.dot(velocity)));
    }

    @GameTest(template = TEMPLATE)
    public static void captainCutlassDisablesOnlyAnEffectiveShieldBlock(GameTestHelper test) {
        var captain = test.spawn(ModEntityTypes.DROWNED_CAPTAIN.get(), new Vec3(1.5, 2, 2.5));
        var defender = tester(test);
        var position = test.absoluteVec(new Vec3(3.5, 2, 2.5));
        defender.moveTo(position.x, position.y, position.z, -90, 0);
        defender.setYHeadRot(-90);
        defender.setItemInHand(OFF, new ItemStack(Items.SHIELD));
        defender.startUsingItem(OFF);
        advance(defender, 5);
        test.assertTrue(captain.doHurtTarget(defender) && !defender.getCooldowns().isOnCooldown(Items.SHIELD),
                "An attack from behind a raised shield must not disable it");
        defender.setYRot(90);
        defender.setYHeadRot(90);
        defender.invulnerableTime = 0;
        float health = defender.getHealth();
        test.assertTrue(!captain.doHurtTarget(defender) && defender.getHealth() == health,
                "The front-facing shield must still block the cutlass damage");
        test.assertTrue(!defender.isUsingItem() && defender.getOffhandItem().is(Items.SHIELD),
                "Disable should lower the shield while retaining it");
        for (int tick = 0; tick < 99; tick++) defender.getCooldowns().tick();
        test.assertTrue(defender.getCooldowns().isOnCooldown(Items.SHIELD), "Cooldown ended before 100 ticks");
        defender.getCooldowns().tick();
        test.assertTrue(!defender.getCooldowns().isOnCooldown(Items.SHIELD), "Cooldown did not end at 100 ticks");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void captainScattershotBlocksAllPelletsBeforeDisablingShield(GameTestHelper test) {
        var level = test.getLevel();
        var captain = test.spawn(ModEntityTypes.DROWNED_CAPTAIN.get(), new Vec3(1.5, 2, 2.5));
        var defender = tester(test);
        var position = test.absoluteVec(new Vec3(3.5, 2, 2.5));
        defender.moveTo(position.x, position.y, position.z, 90, 0);
        defender.setYHeadRot(90);
        defender.setItemInHand(OFF, new ItemStack(Items.SHIELD));
        defender.startUsingItem(OFF);
        advance(defender, 5);
        test.assertTrue(defender.isBlocking() && level.addFreshEntity(defender), "Expected a blocking survival player");
        float health = defender.getHealth();
        var muzzle = test.absoluteVec(new Vec3(1.5, 2.8, 2.5));
        test.assertTrue(FlintlockCombat.fireCaptain(captain, MAIN, muzzle, EAST), "Expected a captain volley");
        var shots = nearby(test, muzzle);
        int count = FlintlockType.BARNACLE.pellets();
        test.assertTrue(shots.size() == count, "Unexpected pellet count");
        for (int i = 0; i < count; i++) {
            var shot = shots.get(i);
            shot.setDeltaMovement(EAST.scale(FlintlockCombat.PELLET_SPEED));
            test.assertTrue(!defender.getCooldowns().isOnCooldown(Items.SHIELD), "Shield disabled before the volley resolved");
            shot.tick();
            test.assertTrue(shot.isRemoved() && defender.getHealth() == health, "Each pellet must still be blocked");
        }
        test.assertTrue(!defender.isUsingItem() && defender.getOffhandItem().is(Items.SHIELD), "Volley did not lower the shield");
        near(test, defender.getCooldowns().getCooldownPercent(Items.SHIELD, 0), 1.0);
        defender.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockShieldStopsBothDamageTypes(GameTestHelper test) {
        var shield = tester(test);
        var position = test.absoluteVec(new Vec3(3.5, 2, 2.5));
        shield.moveTo(position.x, position.y, position.z, 90, 0);
        shield.setYHeadRot(90);
        shield.setItemInHand(MAIN, new ItemStack(Items.SHIELD));
        shield.startUsingItem(MAIN);
        advance(shield, 5);
        test.assertTrue(shield.isBlocking() && test.getLevel().addFreshEntity(shield), "A shield must be raised");
        var muzzle = test.absoluteVec(new Vec3(1.5, 2.8, 2.5));
        FlintlockCombat.fire(test.getLevel(), tester(test), MAIN, muzzle, EAST, FlintlockType.BARNACLE,
                3.0F, 4, DrowningMode.PER_PELLET, UUID.randomUUID());
        for (var shot : nearby(test, muzzle)) {
            shot.tick();
            test.assertTrue(shot.isRemoved(), "Blocked pellets should disappear");
        }
        near(test, shield.getHealth(), 20);
        Vec3 eyeHeight = new Vec3(muzzle.x, shield.getEyeY(), muzzle.z);
        FlintlockCombat.fire(test.getLevel(), tester(test), MAIN, eyeHeight, EAST, FlintlockType.RIFLE,
                40.0F, 1, DrowningMode.NONE, UUID.randomUUID());
        var slug = nearby(test, eyeHeight).get(0);
        slug.tick();
        test.assertTrue(slug.isRemoved(), "A shield must stop a slug");
        near(test, shield.getHealth(), 20);
        shield.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void flintlockSweptCollisionGravityWaterAndRange(GameTestHelper test) {
        var level = test.getLevel();
        var wall = new BlockPos(2, 2, 2);
        test.setBlock(wall, Blocks.GLASS_PANE);
        Vec3 origin = test.absoluteVec(new Vec3(1.5, 2.3, 2.5));
        var blocked = pellet(test, origin);
        blocked.tick();
        test.assertTrue(blocked.isEmbedded() && blocked.getX() < test.absolutePos(wall).getX() + 1.0,
                "Swept trace should stop at a thin pane");
        blocked.discard();
        test.setBlock(wall, Blocks.AIR);
        var chunk = level.getChunkAt(BlockPos.containing(origin)).getPos();
        Vec3 wetStart = new Vec3(chunk.getMiddleBlockX() + 0.5, 220.3, chunk.getMiddleBlockZ() + 0.5);
        Vec3 dryStart = wetStart.add(3, 0, 0);
        var wetBlock = BlockPos.containing(wetStart);
        var dryBlock = BlockPos.containing(dryStart);
        for (int height = 0; height <= 65; height++) {
            level.setBlock(wetBlock.above(height), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(dryBlock.above(height), Blocks.AIR.defaultBlockState(), 2);
        }
        for (int offset = -2; offset <= 4; offset++) {
            level.setBlock(wetBlock.offset(offset, 0, 0), Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(wetBlock, Blocks.WATER.defaultBlockState(), 2);
        var wet = pellet(test, wetStart);
        var dry = pellet(test, dryStart);
        var barnacle = ModEntityTypes.BARNACLE_SHOT.get().create(level);
        barnacle.setPos(wetStart.x, wetStart.y, wetStart.z);
        wet.setDeltaMovement(0, 6.3, 0);
        dry.setDeltaMovement(0, 6.3, 0);
        barnacle.setDeltaMovement(0, 6.3, 0);
        wet.tick();
        dry.tick();
        barnacle.tick();
        test.assertTrue(wet.isInWater() && !dry.isInWater(), "Test requires one submerged projectile, wet="
                + wet.isInWater() + ", dry=" + dry.isInWater());
        test.assertTrue(!wet.isRemoved() && !dry.isRemoved(), "Unexpected obstruction in flight corridor: wet="
                + wet.isRemoved() + " at " + wet.position() + ", dry=" + dry.isRemoved() + " at " + dry.position());
        near(test, wet.getY() - wetStart.y, 3.78);
        near(test, wet.getDeltaMovement().y, 3.755);
        test.assertTrue(barnacle.isInWater(), "Barnacle pellet must start in water");
        near(test, barnacle.getY() - wetStart.y, 6.3);
        near(test, barnacle.getDeltaMovement().distanceTo(dry.getDeltaMovement()), 0.0);
        near(test, dry.getDeltaMovement().y, 6.275);
        near(test, dry.getDeltaMovement().x, 0.0);

        var airStart = wetStart.add(-2.5, 0, 0);
        var entering = pellet(test, airStart);
        entering.tick();
        near(test, entering.getX() - airStart.x, 4.58);
        near(test, entering.getDeltaMovement().x, 3.78);

        double path = 6.3;
        while (!dry.isRemoved() && path < 80.0) {
            var before = dry.position();
            dry.tick();
            path += before.distanceTo(dry.position());
        }
        test.assertTrue(dry.isRemoved(), "A pellet should expire without hitting");
        near(test, path, 64.0);
        test.assertTrue(level.getBlockState(test.absolutePos(wall)).isAir(), "The test corridor is clear");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 245)
    public static void flintlockBlockImpactsEmbedAndFade(GameTestHelper test) {
        var wallPos = new BlockPos(2, 2, 2);
        test.setBlock(wallPos, Blocks.STONE);
        var wall = pellet(test, test.absoluteVec(new Vec3(1.5, 2.3, 2.5)));
        wall.tick();
        Vec3 wallContact = test.absoluteVec(new Vec3(2, 2.3, 2.5));

        var floorPos = new BlockPos(4, 1, 4);
        test.setBlock(floorPos, Blocks.STONE_SLAB);
        var floor = ModEntityTypes.BARNACLE_SHOT.get().create(test.getLevel());
        var origin = test.absoluteVec(new Vec3(4.5, 3.3, 4.5));
        floor.setPos(origin.x, origin.y, origin.z);
        floor.setDeltaMovement(0, -6.3, 0);
        floor.tick();
        Vec3 floorContact = test.absoluteVec(new Vec3(4.5, 1.5, 4.5));
        var slug = ModEntityTypes.SLUG_PROJECTILE.get().create(test.getLevel());
        slug.setPos(test.absoluteVec(new Vec3(1.5, 2.3, 2.5)));
        slug.setDeltaMovement(EAST.scale(12.6));
        slug.tick();

        test.assertTrue(wall.isEmbedded() && floor.isEmbedded() && slug.isEmbedded(), "All projectile types embed");
        near(test, wall.position().distanceTo(wallContact), 0.0);
        near(test, floor.position().distanceTo(floorContact), 0.0);
        near(test, slug.position().distanceTo(wallContact), 0.0);
        near(test, wall.getDeltaMovement().length() + floor.getDeltaMovement().length(), 0.0);
        near(test, wall.getYRot(), 90.0);
        near(test, floor.getXRot(), -90.0);

        test.runAfterDelay(199, () -> {
            wall.tick();
            floor.tick();
            near(test, wall.position().distanceTo(wallContact), 0.0);
            near(test, floor.position().distanceTo(floorContact), 0.0);
            near(test, wall.opacity(0.5F), 1.0);
            near(test, floor.opacity(0.5F), 1.0);
        });
        test.runAfterDelay(200, () -> {
            near(test, wall.opacity(0.0F), 1.0);
            near(test, wall.opacity(0.5F), 0.975);
        });
        test.runAfterDelay(210, () -> {
            near(test, wall.opacity(0.0F), 0.5);
            near(test, slug.opacity(0.0F), 0.5);
            var loaded = ModEntityTypes.BARNACLE_SHOT.get().create(test.getLevel());
            loaded.load(floor.saveWithoutId(new CompoundTag()));
            test.assertTrue(loaded.isEmbedded(), "Saving and loading must preserve the floor impact");
            near(test, loaded.position().distanceTo(floorContact), 0.0);
            near(test, loaded.getXRot(), -90.0);
            near(test, loaded.opacity(0.0F), 0.5);
            loaded.discard();
        });
        test.runAfterDelay(219, () -> {
            wall.tick();
            floor.tick();
            test.assertTrue(!wall.isRemoved() && !floor.isRemoved(), "Pellets should last until the end of the fade");
            near(test, wall.opacity(0.0F), 0.05);
        });
        test.runAfterDelay(220, () -> {
            wall.tick();
            floor.tick();
            slug.tick();
            test.assertTrue(wall.isRemoved() && floor.isRemoved() && slug.isRemoved(),
                    "All projectile types disappear after one second of fading");
            test.succeed();
        });
    }

    private static FlintlockPellet pellet(GameTestHelper test, Vec3 position) {
        var pellet = ModEntityTypes.GRAPESHOT_PROJECTILE.get().create(test.getLevel());
        pellet.setPos(position.x, position.y, position.z);
        pellet.setDeltaMovement(EAST.scale(6.3));
        return pellet;
    }

    private static void reload(GameTestHelper test, Player player, InteractionHand hand, FlintlockItem gun) {
        int before = ammo(player);
        test.assertTrue(FlintlockItem.toggleReload(player)
                        && player.getUsedItemHand() == hand, "The chosen hand should start reloading");
        advance(player, 59);
        test.assertTrue(player.isUsingItem() && !FlintlockItem.isLoaded(player.getItemInHand(hand)) && ammo(player) == before,
                "Tick 59 must still be reloading with untouched ammo");
        advance(player, 1);
        test.assertTrue(!FlintlockItem.isReloading(player) && FlintlockItem.isLoaded(player.getItemInHand(hand)),
                "Tick 60 must complete the reload");
        test.assertTrue(!player.isUsingItem() && nearby(test, player.getEyePosition()).isEmpty(),
                "Completing reload releases the hand without firing");
    }

    private static void assertInterrupted(GameTestHelper test, Player player, ItemStack item) {
        test.assertTrue(!player.isUsingItem() && !FlintlockItem.isLoaded(item) && ammo(player) == 4,
                "Interrupted reload must discard progress and preserve ammunition");
    }

    private static int ammo(Player player) {
        return player.getInventory().countItem(ModItems.GRAPESHOT.get());
    }

    private static List<FlintlockItem> guns() {
        return List.of(ModItems.FLINTLOCK_PISTOL.get(), ModItems.BLUNDERBUSS.get(), ModItems.BARNACLE_FLINTLOCK.get());
    }

    private static Player tester(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var position = test.absoluteVec(new Vec3(1.2, 2, 2.5));
        player.moveTo(position.x, position.y, position.z, -90, 0);
        player.setNoGravity(true);
        return player;
    }

    private static void advance(Player player, int ticks) {
        for (int tick = 0; tick < ticks; tick++) player.tick();
    }

    private static List<FlintlockPellet> nearby(GameTestHelper test, Vec3 position) {
        return test.getLevel().getEntitiesOfClass(FlintlockPellet.class, new AABB(position, position).inflate(1.0));
    }

    private static void checkMuzzleSide(GameTestHelper test, Player player, InteractionHand hand,
                                        List<FlintlockPellet> pellets) {
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == MAIN);
        test.assertTrue(!pellets.isEmpty() && pellets.stream().allMatch(pellet ->
                (pellet.getZ() > player.getZ()) == right && pellet.getDeltaMovement().x > 0.0),
                "Pellets must originate from the actual firing side and keep the same aiming direction");
    }

    private static void near(GameTestHelper test, double value, double expected) {
        test.assertTrue(Math.abs(value - expected) < 0.0001, "Expected " + expected + ", got " + value);
    }
}
