package aquaticexpansion.gametest;

import net.minecraft.world.level.GameType;

import net.minecraft.core.registries.BuiltInRegistries;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HarpoonGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TEMPLATE)
    public static void harpoonRegistrationsAndOrderedCrafting(GameTestHelper test) {
        var materials = List.of(Items.BAMBOO, Items.FLINT, ModItems.SHARK_TOOTH.get(), Items.IRON_INGOT,
                ModItems.SEA_PLATINUM_INGOT.get());
        var grid = new TransientCraftingContainer(new CraftingMenu(0, test.makeMockPlayer(GameType.SURVIVAL).getInventory()),
                3, 3);
        var level = test.getLevel();
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            var id = id(variant.itemId());
            var item = ModItems.harpoon(variant);
            test.assertTrue(item == BuiltInRegistries.ITEM.get(id) && item.getMaxStackSize(new ItemStack(item)) == 16
                    && !new ItemStack(item).isDamageableItem(), "Invalid registration or stack rules for " + id);
            var head = materials.get(variant.ordinal());
            grid.clearContent();
            for (int slot : new int[] {1, 2}) {
                grid.setItem(slot, new ItemStack(head));
            }
            for (int slot : new int[] {4, 5, 6}) {
                grid.setItem(slot, new ItemStack(Items.STICK));
            }
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
            ItemStack result = recipe.value().assemble(grid.asCraftInput(), level.registryAccess());
            test.assertTrue(recipe.id().equals(id) && result.is(item) && result.getCount() == 8,
                    "Incorrect recipe or output for " + id);
            test.assertTrue(!recipe.value().canCraftInDimensions(2, 2), "Harpoons require the workbench grid");

            grid.setItem(2, ItemStack.EMPTY);
            test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "The recipe must consume two heads");
            grid.setItem(0, new ItemStack(head));
            grid.setItem(5, ItemStack.EMPTY);
            grid.setItem(3, new ItemStack(Items.STICK));
            grid.setItem(6, ItemStack.EMPTY);
            grid.setItem(8, new ItemStack(Items.STICK));
            test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "A mirrored pattern should fail for " + id);
        }
        test.assertTrue(BuiltInRegistries.SOUND_EVENT.get(id("item.harpoon.throw")) == ModSoundEvents.HARPOON_THROW.get()
                        && BuiltInRegistries.SOUND_EVENT.get(id("entity.harpoon.hit")) == ModSoundEvents.HARPOON_HIT.get(),
                "Both harpoon sound events must be registered in the mod namespace");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonImmediateThrowAndSharedCooldown(GameTestHelper test) {
        var player = playerAt(test, 1.5, 1.0, 2.5, -90.0F);
        var bamboo = ModItems.harpoon(HarpoonVariant.BAMBOO);
        player.setItemInHand(HAND, new ItemStack(bamboo, 16));
        try (var sounds = new WeaponSounds()) {
            test.assertTrue(bamboo.use(test.getLevel(), player, HAND).getResult().consumesAction()
                            && !player.isUsingItem() && player.getMainHandItem().getCount() == 15,
                    "Right click must throw immediately and consume one harpoon");
            HarpoonProjectile shot = onlyHarpoon(test, player.getEyePosition());
            test.assertTrue(shot.getOwner() == player && shot.variant() == HarpoonVariant.BAMBOO,
                    "The launch must preserve ownership and material");
            sounds.expect(test, ModSoundEvents.HARPOON_THROW.get());
            Vec3 launchVelocity = shot.getDeltaMovement();
            shot.tick();
            Vec3 expected = launchVelocity.scale(0.99F).subtract(0.0, 0.05F, 0.0);
            near(test, shot.getDeltaMovement().distanceTo(expected), 0.0,
                    "Flight after launch must use only the normal drag and gravity");
            shot.discard();
        }
        for (int tick = 0; tick < 24; tick++) {
            for (HarpoonVariant variant : HarpoonVariant.values()) {
                var item = ModItems.harpoon(variant);
                player.setItemInHand(HAND, new ItemStack(item, 16));
                test.assertTrue(player.getCooldowns().isOnCooldown(item)
                                && !item.use(test.getLevel(), player, HAND).getResult().consumesAction()
                                && player.getMainHandItem().getCount() == 16,
                        "Shared cooldown bypassed on tick " + tick + " by " + variant);
            }
            player.getCooldowns().tick();
        }
        var iron = ModItems.harpoon(HarpoonVariant.IRON);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(iron, 2));
        test.assertTrue(iron.use(test.getLevel(), player, InteractionHand.OFF_HAND).getResult().consumesAction()
                        && player.getOffhandItem().getCount() == 1,
                "Off-hand throws should work again after exactly 24 ticks");
        onlyHarpoon(test, player.getEyePosition()).discard();
        test.assertTrue(!player.getCooldowns().isOnCooldown(Items.TRIDENT)
                        && !player.getCooldowns().isOnCooldown(Items.BOW)
                        && !player.getCooldowns().isOnCooldown(Items.CROSSBOW),
                "The harpoon cooldown must be limited to harpoons");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonHandLaunchSpread(GameTestHelper test) {
        var player = playerAt(test, 1.5, 1.0, 2.5, -90.0F);
        Vec3 movement = new Vec3(0.21, 0.15, -0.12);
        player.setDeltaMovement(movement);
        player.setOnGround(true);
        player.setXRot(23.0F);
        assertLaunchSpread(test, "main hand", player.getLookAngle(), variant ->
                throwHarpoon(test, player, HAND, variant).subtract(movement.x, 0.0, movement.z));

        player.setOnGround(false);
        player.setXRot(-90.0F);
        assertLaunchSpread(test, "off hand (straight up)", player.getLookAngle(), variant ->
                throwHarpoon(test, player, InteractionHand.OFF_HAND, variant).subtract(movement));
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonDispenserLaunchSpread(GameTestHelper test) {
        var pos = new BlockPos(1, 2, 2);
        var absolute = test.absolutePos(pos);
        var state = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST);
        test.setBlock(pos, state);
        var level = test.getLevel();
        var dispenser = (DispenserBlockEntity) level.getBlockEntity(absolute);
        assertLaunchSpread(test, "dispenser", new Vec3(1.0, 0.1, 0.0), variant -> {
            dispenser.setItem(0, new ItemStack(ModItems.harpoon(variant)));
            state.tick(level, absolute, level.random);
            return takeLaunchVelocity(test, Vec3.atCenterOf(absolute), variant);
        });
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonWaterFlightMatchesAir(GameTestHelper test) {
        test.setBlock(new BlockPos(1, 2, 2), Blocks.WATER);
        test.setBlock(new BlockPos(1, 2, 3), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3));
        var water = new HarpoonProjectile(test.getLevel(), test.absoluteVec(new Vec3(1.5, 2.25, 3.5)),
                new ItemStack(ModItems.harpoon(HarpoonVariant.IRON)));
        var air = new HarpoonProjectile(test.getLevel(), test.absoluteVec(new Vec3(1.5, 3.25, 3.5)),
                new ItemStack(ModItems.harpoon(HarpoonVariant.IRON)));
        Vec3 velocity = new Vec3(2.5, 0.0, 0.0);
        air.setDeltaMovement(velocity);
        water.setDeltaMovement(velocity);
        air.tick();
        water.tick();
        test.assertTrue(water.isInWater() && !air.isInWater(), "The test must compare actual water with air");
        test.assertTrue(air.getDeltaMovement().distanceTo(water.getDeltaMovement()) < 0.00001
                        && Math.abs(water.getDeltaMovement().x - 2.475) < 0.00001,
                "Water and water currents must not add projectile drag");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonPlayerDamageForBothHands(GameTestHelper test) {
        var player = playerAt(test, 1.5, 1.0, 2.5, -90.0F);
        int[] expected = {4, 5, 6, 7, 9};
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            for (var hand : InteractionHand.values()) {
                var victim = target(test, EntityType.PIG);
                var shot = throwFromHand(test, player, hand, variant);
                test.assertTrue(shot.getOwner() == player, "The actual throwing player must own the shot");
                if (hand == InteractionHand.OFF_HAND) {
                    var saved = shot.saveWithoutId(new CompoundTag());
                    shot.discard();
                    shot = ModEntityTypes.HARPOON.get().create(test.getLevel());
                    shot.load(saved);
                    test.assertTrue(shot.getOwner() == null, "The mock thrower must be unavailable after loading");
                }
                shot.tick();
                near(test, victim.getMaxHealth() - victim.getHealth(), expected[variant.ordinal()],
                        variant + " player damage from " + hand);
                test.assertTrue(shot.isRemoved(), "A player hit must consume the projectile");
                victim.discard();
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "harpoonFishermanDamage")
    public static void harpoonFishermanDamageKeepsExistingDifficultyScaling(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var originalDifficulty = level.getDifficulty();
        var fisherman = ModEntityTypes.DROWNED_FISHERMAN.get().create(level);
        Vec3 start = test.absoluteVec(new Vec3(1.35, 2.0, 2.5));
        fisherman.moveTo(start.x, start.y, start.z, -90.0F, 0.0F);
        fisherman.yBodyRot = -90.0F;
        var difficulties = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
        var variants = List.of(HarpoonVariant.BAMBOO, HarpoonVariant.FLINT, HarpoonVariant.IRON);
        double[] mobLimits = {1.718358002, 1.288937560, 0.716159945};
        double[][] expected = {{2.5, 3, 4}, {3, 4, 6}, {4.5, 6, 9}};
        try {
            for (int difficulty = 0; difficulty < difficulties.size(); difficulty++) {
                server.setDifficulty(difficulties.get(difficulty), true);
                for (int slot = 0; slot < variants.size(); slot++) {
                    var variant = variants.get(slot);
                    fisherman.setItemInHand(HAND, new ItemStack(ModItems.harpoon(variant)));
                    var victim = playerAt(test, 3.35, 2.0, 2.5, 0);
                    test.assertTrue(level.addFreshEntity(victim), "Could not add the survival-player target");
                    try {
                        fisherman.performRangedAttack(victim, 1.0F);
                        var shot = onlyHarpoon(test, fisherman.getEyePosition());
                        test.assertTrue(shot.getOwner() == fisherman && shot.variant() == variant,
                                "The fisherman must throw its assigned harpoon");
                        Vec3 aim = new Vec3(victim.getX(), victim.getY(0.5), victim.getZ()).subtract(shot.position());
                        test.assertTrue(launchAngleDegrees(aim, shot.getDeltaMovement()) <= mobLimits[slot] + 1.0E-6,
                                "The fisherman must keep its previous scatter cone");
                        shot.tick();
                        float actual = victim.getMaxHealth() - victim.getHealth();
                        near(test, actual, expected[difficulty][slot], variant + " damage on " + level.getDifficulty());
                        test.assertTrue(shot.isRemoved(), "The fisherman projectile must be consumed on hit");
                        LogUtils.getLogger().info("HARPOON_FISHERMAN {} {} damage={}", variant, level.getDifficulty(), actual);
                    } finally {
                        victim.discard();
                    }
                }
            }
        } finally {
            server.setDifficulty(originalDifficulty, true);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonDamageConsumesProjectile(GameTestHelper test) {
        int[] damage = {3, 4, 5, 6, 8};
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            Mob target = target(test, variant == HarpoonVariant.BAMBOO ? ModEntityTypes.MACKEREL.get() : EntityType.PIG);
            float health = target.getHealth();
            var shot = shootAt(test, target.getY() + 0.35, variant);
            try (var sounds = new WeaponSounds()) {
                shot.tick();
                test.assertTrue(shot.isRemoved() && target.getHealth() == health - damage[variant.ordinal()],
                        "Incorrect damage or projectile consumption for " + variant);
                shot.tick();
                test.assertTrue(target.getHealth() == health - damage[variant.ordinal()],
                        "The impact should be applied only once");
                sounds.expect(test, ModSoundEvents.HARPOON_HIT.get());
            }
            target.discard();
        }
        var armored = target(test, EntityType.ZOMBIE);
        armored.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        float health = armored.getHealth();
        shootAt(test, armored.getY() + 0.5, HarpoonVariant.SEA_PLATINUM).tick();
        test.assertTrue(armored.getHealth() > health - 8 && armored.getHealth() < health, "Armor must reduce damage");
        armored.discard();
        var immune = target(test, EntityType.PIG);
        immune.setInvulnerable(true);
        var shot = shootAt(test, immune.getY() + 0.35, HarpoonVariant.SEA_PLATINUM);
        shot.tick();
        test.assertTrue(shot.isRemoved() && immune.getHealth() == immune.getMaxHealth(),
                "Damage immunity must be respected without leaving a collectible harpoon");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonBlockPickupAndLifetime(GameTestHelper test) {
        var wall = new BlockPos(3, 2, 2);
        test.setBlock(wall, Blocks.STONE);
        var shot = shootAt(test, test.absolutePos(wall).getY() + 0.5, HarpoonVariant.SHARK_TOOTH);
        try (var sounds = new WeaponSounds()) {
            shot.tick();
            near(test, shot.getX(), test.absolutePos(wall).getX() - 0.05, "The harpoon should stop at the block face");
            for (int tick = 0; tick < 7; tick++) {
                shot.tick();
            }
            near(test, shot.getX(), test.absolutePos(wall).getX() - 0.05, "The harpoon must stay embedded");
            sounds.expect(test, ModSoundEvents.HARPOON_HIT.get());
        }

        CompoundTag data = shot.saveWithoutId(new CompoundTag());
        test.assertTrue(data.getInt("RecoveryTicks") == 7, "Recovery time must count active ticks after impact");
        shot.discard();
        var loaded = ModEntityTypes.HARPOON.get().create(test.getLevel());
        loaded.load(data);
        var first = test.makeMockPlayer(GameType.SURVIVAL);
        var second = test.makeMockPlayer(GameType.SURVIVAL);
        loaded.playerTouch(first);
        loaded.playerTouch(second);
        var item = ModItems.harpoon(HarpoonVariant.SHARK_TOOTH);
        test.assertTrue(loaded.isRemoved() && first.getInventory().countItem(item) == 1
                        && second.getInventory().countItem(item) == 0,
                "Loading a saved harpoon must preserve its material and allow exactly one pickup");

        var expiring = ModEntityTypes.HARPOON.get().create(test.getLevel());
        data.putInt("RecoveryTicks", 23_998);
        expiring.load(data);
        expiring.tick();
        test.assertTrue(!expiring.isRemoved(), "The harpoon should last through tick 23,999");
        expiring.tick();
        test.assertTrue(expiring.isRemoved(), "The harpoon must expire at tick 24,000 after reload");

        var insideBlock = new HarpoonProjectile(test.getLevel(), Vec3.atCenterOf(test.absolutePos(wall)),
                new ItemStack(item));
        insideBlock.tick();
        insideBlock.tick();
        test.assertTrue(insideBlock.saveWithoutId(new CompoundTag()).getInt("RecoveryTicks") == 1,
                "A shot already inside a solid block must start the recovery timer");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonShieldDeflectsAndAllowsPickup(GameTestHelper test) {
        for (int x = 0; x < 5; x++) {
            test.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
        }
        test.setBlock(new BlockPos(0, 2, 2), Blocks.STONE);
        test.setBlock(new BlockPos(0, 3, 2), Blocks.STONE);
        var defender = playerAt(test, 3.5, 2.0, 2.5, 90.0F);
        defender.setItemInHand(HAND, new ItemStack(Items.SHIELD));
        defender.startUsingItem(HAND);
        for (int tick = 0; tick < 5; tick++) {
            defender.tick();
        }
        test.assertTrue(defender.isBlocking() && test.getLevel().addFreshEntity(defender), "Raise the defender's shield");
        var deflected = shootAt(test, defender.getY() + 0.9, HarpoonVariant.IRON);
        try (var sounds = new WeaponSounds()) {
            deflected.tick();
            test.assertTrue(!deflected.isRemoved() && deflected.getDeltaMovement().x < 0
                            && defender.getHealth() == 20.0F && defender.getMainHandItem().getDamageValue() > 0,
                    "A frontal hit must be blocked using the original shield and bounce back");
            near(test, deflected.getYRot(), -90.0, "The tip must turn with the rebound");
            sounds.expect(test);
        }
        defender.setYRot(-90.0F);
        defender.setYHeadRot(-90.0F);
        var rear = shootAt(test, defender.getY() + 0.9, HarpoonVariant.IRON);
        rear.tick();
        test.assertTrue(rear.isRemoved() && defender.getHealth() == 14.0F,
                "An active shield facing away must not block the hit");
        defender.discard();
        var collector = test.makeMockPlayer(GameType.SURVIVAL);
        for (int tick = 0; tick < 35 && !deflected.isRemoved(); tick++) {
            deflected.tick();
            deflected.playerTouch(collector);
        }
        test.assertTrue(deflected.isRemoved() && collector.getInventory().countItem(ModItems.harpoon(HarpoonVariant.IRON)) == 1,
                "A deflected harpoon should be collectible after landing");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonCreativeThrowDoesNotMultiplyItems(GameTestHelper test) {
        var player = playerAt(test, 1.5, 1.0, 2.5, -90.0F);
        player.getAbilities().instabuild = true;
        var item = ModItems.harpoon(HarpoonVariant.SEA_PLATINUM);
        player.setItemInHand(HAND, new ItemStack(item, 16));
        test.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);
        item.use(test.getLevel(), player, HAND);
        var shot = onlyHarpoon(test, player.getEyePosition());
        test.assertTrue(player.getMainHandItem().getCount() == 16, "Creative players should keep their whole stack");
        for (int tick = 0; tick < 10; tick++) {
            shot.tick();
        }
        shot.playerTouch(test.makeMockPlayer(GameType.SURVIVAL));
        test.assertTrue(!shot.isRemoved(), "Survival players should not recover creative ammunition");
        shot.playerTouch(player);
        test.assertTrue(shot.isRemoved() && player.getInventory().countItem(item) == 16,
                "Creative pickup must clean up the projectile without granting an extra harpoon");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonDispenserFiresAllFiveVariants(GameTestHelper test) {
        var pos = new BlockPos(1, 2, 2);
        var absolute = test.absolutePos(pos);
        var state = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST);
        test.setBlock(pos, state);
        var level = test.getLevel();
        var dispenser = (DispenserBlockEntity) level.getBlockEntity(absolute);
        int[] damage = {3, 4, 5, 6, 8};
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            var item = ModItems.harpoon(variant);
            dispenser.setItem(0, new ItemStack(item, 2));
            var target = target(test, EntityType.PIG);
            try (var sounds = new WeaponSounds()) {
                state.tick(level, absolute, level.random);
                var shot = onlyHarpoon(test, Vec3.atCenterOf(absolute));
                test.assertTrue(shot.variant() == variant && dispenser.getItem(0).getCount() == 1
                                && shot.pickup == HarpoonProjectile.Pickup.ALLOWED && shot.getOwner() == null,
                        "The dispenser must fire one collectible projectile of the correct material");
                shot.tick();
                test.assertTrue(shot.isRemoved() && target.getHealth() == target.getMaxHealth() - damage[variant.ordinal()],
                        "Dispenser shots must deal their material's regular damage");
                sounds.expect(test, ModSoundEvents.HARPOON_THROW.get(), ModSoundEvents.HARPOON_HIT.get());
            }
            target.discard();
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harpoonVanillaProjectileRegression(GameTestHelper test) {
        var player = playerAt(test, 1.5, 1.0, 2.5, -90.0F);
        var level = test.getLevel();
        var area = new AABB(player.getEyePosition(), player.getEyePosition()).inflate(1.0);
        var trident = new ItemStack(Items.TRIDENT);
        player.setItemInHand(HAND, trident);
        Items.TRIDENT.releaseUsing(trident, level, player, Items.TRIDENT.getUseDuration(trident, player) - 10);
        var tridents = level.getEntitiesOfClass(ThrownTrident.class, area);
        test.assertTrue(tridents.size() == 1 && tridents.get(0).getOwner() == player, "Vanilla trident did not fire");
        tridents.get(0).discard();

        var bow = new ItemStack(Items.BOW);
        player.setItemInHand(HAND, bow);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 2));
        Items.BOW.releaseUsing(bow, level, player, Items.BOW.getUseDuration(bow, player) - 20);
        var arrows = level.getEntitiesOfClass(Arrow.class, area);
        test.assertTrue(arrows.size() == 1 && player.getOffhandItem().getCount() == 1, "Vanilla bow did not fire");
        arrows.get(0).discard();

        var crossbow = new ItemStack(Items.CROSSBOW);
        player.setItemInHand(HAND, crossbow);
        Items.CROSSBOW.releaseUsing(crossbow, level, player, 0);
        Items.CROSSBOW.use(level, player, HAND);
        arrows = level.getEntitiesOfClass(Arrow.class, area);
        test.assertTrue(arrows.size() == 1 && player.getOffhandItem().isEmpty(), "Vanilla crossbow did not fire");
        arrows.get(0).discard();
        test.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    private static Player playerAt(GameTestHelper test, double x, double y, double z, float yaw) {
        Player player = test.makeMockPlayer(GameType.SURVIVAL);
        Vec3 position = test.absoluteVec(new Vec3(x, y, z));
        player.moveTo(position.x, position.y, position.z, yaw, 0.0F);
        player.setNoGravity(true);
        return player;
    }

    private static Mob target(GameTestHelper test, EntityType<? extends Mob> type) {
        var mob = test.spawn(type, new Vec3(3.35, 2.0, 2.5));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        return mob;
    }

    private static HarpoonProjectile shootAt(GameTestHelper test, double y, HarpoonVariant variant) {
        Vec3 start = test.absoluteVec(new Vec3(1.5, 0.0, 2.5));
        var shot = new HarpoonProjectile(test.getLevel(), new Vec3(start.x, y, start.z),
                new ItemStack(ModItems.harpoon(variant)));
        shot.pickup = HarpoonProjectile.Pickup.ALLOWED;
        shot.shoot(1, 0, 0, 2.5F, 0.0F);
        test.getLevel().addFreshEntity(shot);
        return shot;
    }

    private static HarpoonProjectile onlyHarpoon(GameTestHelper test, Vec3 position) {
        var shots = test.getLevel().getEntitiesOfClass(HarpoonProjectile.class,
                new AABB(position, position).inflate(1.0));
        test.assertTrue(shots.size() == 1, "Expected one harpoon projectile, found " + shots.size());
        return shots.get(0);
    }

    private static Vec3 throwHarpoon(GameTestHelper test, Player player, InteractionHand hand, HarpoonVariant variant) {
        var shot = throwFromHand(test, player, hand, variant);
        Vec3 velocity = shot.getDeltaMovement();
        shot.discard();
        return velocity;
    }

    private static HarpoonProjectile throwFromHand(GameTestHelper test, Player player, InteractionHand hand,
                                                  HarpoonVariant variant) {
        var item = ModItems.harpoon(variant);
        player.getCooldowns().removeCooldown(item);
        player.setItemInHand(hand, new ItemStack(item));
        test.assertTrue(item.use(test.getLevel(), player, hand).getResult().consumesAction(),
                "Expected a throw from " + hand);
        var shot = onlyHarpoon(test, player.getEyePosition());
        test.assertTrue(shot.variant() == variant, "Wrong projectile material for " + variant);
        return shot;
    }

    private static Vec3 takeLaunchVelocity(GameTestHelper test, Vec3 origin, HarpoonVariant variant) {
        var shot = onlyHarpoon(test, origin);
        test.assertTrue(shot.variant() == variant, "Wrong projectile material for " + variant);
        Vec3 velocity = shot.getDeltaMovement();
        shot.discard();
        return velocity;
    }

    private static void assertLaunchSpread(GameTestHelper test, String launcher, Vec3 aim,
                                           Function<HarpoonVariant, Vec3> fire) {
        double[] limits = {3.0, 2.25, 0.25, 1.25, 0.8};
        double[] observedMaxima = new double[limits.length];
        Vec3 axis = aim.normalize();
        Vec3 lateral = new Vec3(0.0, 0.0, 1.0).cross(axis).normalize();
        Vec3 vertical = axis.cross(lateral);
        for (HarpoonVariant variant : HarpoonVariant.values()) {
            String label = launcher + " " + variant;
            double limit = limits[variant.ordinal()];
            double largest = 0.0;
            double smallest = Double.POSITIVE_INFINITY;
            double left = 0.0;
            double right = 0.0;
            double down = 0.0;
            double up = 0.0;
            for (int sample = 0; sample < 96; sample++) {
                Vec3 velocity = fire.apply(variant);
                near(test, velocity.length(), 2.5, label + " launch speed");
                double angle = launchAngleDegrees(axis, velocity);
                test.assertTrue(angle >= 0.0 && angle <= limit + 0.000001,
                        label + " angle " + angle + "° must be in [0, " + limit + "°]");
                largest = Math.max(largest, angle);
                smallest = Math.min(smallest, angle);
                double sideways = velocity.dot(lateral);
                double height = velocity.dot(vertical);
                left = Math.min(left, sideways);
                right = Math.max(right, sideways);
                down = Math.min(down, height);
                up = Math.max(up, height);
            }
            test.assertTrue(largest > 0.85 * limit, label + " should reach its own spread range");
            test.assertTrue(smallest < 0.5 * limit, label + " should also sample close to the aim");
            test.assertTrue(left < 0.0 && right > 0.0 && down < 0.0 && up > 0.0,
                    label + " should spread freely on both sides of the aim axes");
            observedMaxima[variant.ordinal()] = largest;
            LogUtils.getLogger().info("HARPOON_SPREAD {} {} samples=96 observedMaxDeg={} capDeg={}",
                    launcher, variant, largest, limit);
        }
        double previous = 0.0;
        for (HarpoonVariant variant : List.of(HarpoonVariant.SHARK_TOOTH, HarpoonVariant.SEA_PLATINUM,
                HarpoonVariant.IRON, HarpoonVariant.FLINT, HarpoonVariant.BAMBOO)) {
            double largest = observedMaxima[variant.ordinal()];
            test.assertTrue(largest > previous, launcher + " spread ranking is incorrect at " + variant);
            previous = largest;
        }
    }

    private static double launchAngleDegrees(Vec3 aim, Vec3 velocity) {
        return Math.toDegrees(Math.atan2(aim.cross(velocity).length(), aim.dot(velocity)));
    }

    private static void near(GameTestHelper test, double actual, double expected, String message) {
        test.assertTrue(Math.abs(actual - expected) < 0.0001, message + ". Expected " + expected + ", got " + actual);
    }

    public static final class WeaponSounds implements AutoCloseable {
        private final List<SoundEvent> events = new ArrayList<>();

        private WeaponSounds() {
            NeoForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent
        public void onSound(PlayLevelSoundEvent event) {
            if (event.getSound() == null) {
                return;
            }
            SoundEvent sound = event.getSound().value();
            if (sound == ModSoundEvents.HARPOON_THROW.get() || sound == ModSoundEvents.HARPOON_HIT.get()
                    || sound == SoundEvents.TRIDENT_THROW || sound == SoundEvents.TRIDENT_HIT
                    || sound == SoundEvents.TRIDENT_HIT_GROUND || sound == SoundEvents.ARROW_HIT
                    || sound == SoundEvents.ARROW_HIT_PLAYER || sound == SoundEvents.DISPENSER_LAUNCH) {
                events.add(sound);
            }
        }

        private void expect(GameTestHelper test, SoundEvent... expected) {
            test.assertTrue(events.equals(List.of(expected)), "Unexpected projectile sounds: " + events);
        }

        @Override
        public void close() {
            NeoForge.EVENT_BUS.unregister(this);
        }
    }
}


