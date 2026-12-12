package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.projectile.FlintlockPellet;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RumGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TEMPLATE)
    public static void rumUsesVanillaDrinkPresentationAndCreativeTabs(GameTestHelper test) {
        var rum = ModItems.RUM.get();
        var stack = rum.getDefaultInstance();
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "rum");
        test.assertTrue(BuiltInRegistries.ITEM.get(id) == rum && stack.getMaxStackSize() == 16
                        && stack.getUseDuration(test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL)) == 32 && stack.getUseAnimation() == UseAnim.DRINK
                        && rum.getDrinkingSound() == SoundEvents.GENERIC_DRINK,
                "Incorrect rum registration or drinking presentation");
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        for (var tabId : new ResourceLocation[]{CreativeModeTabs.FOOD_AND_DRINKS.location(),
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID)}) {
            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
            test.assertTrue(tab.getDisplayItems().stream().filter(item -> item.is(rum)).count() == 1,
                    "Rum missing or duplicated in creative tab " + tabId);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rumAtFullHungerTakes32TicksAndRefreshesEffects(GameTestHelper test) {
        var rum = ModItems.RUM.get();
        var player = diner(test);
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(4.0F);
        player.setItemInHand(HAND, new ItemStack(rum, 2));
        test.assertTrue(rum.use(test.getLevel(), player, HAND).getResult().consumesAction(), "Full hunger blocked drinking");
        tick(player, 31);
        test.assertTrue(player.isUsingItem() && player.getMainHandItem().getCount() == 2 && player.getActiveEffects().isEmpty(),
                "Rum finished before tick 32");
        tick(player, 1);
        test.assertTrue(!player.isUsingItem() && player.getMainHandItem().is(rum)
                        && player.getMainHandItem().getCount() == 1 && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1,
                "Tick 32 did not consume one rum and return one bottle");
        assertEffect(test, player, MobEffects.DAMAGE_BOOST, 2, 599);
        assertEffect(test, player, MobEffects.CONFUSION, 0, 599);
        test.assertTrue(player.getActiveEffects().size() == 2 && player.getFoodData().getFoodLevel() == 20
                && player.getFoodData().getSaturationLevel() == 4.0F, "Changed food or applied extra effects");
        player.getFoodData().setFoodLevel(12);
        tick(player, 20);
        test.assertTrue(rum.use(test.getLevel(), player, HAND).getResult().consumesAction(), "Second drink did not start");
        tick(player, 32);
        test.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE), "Last rum did not leave a bottle in the hand: "
                + player.getMainHandItem() + ", remaining use ticks " + player.getUseItemRemainingTicks());
        test.assertTrue(player.getInventory().countItem(Items.GLASS_BOTTLE) == 2,
                "Wrong empty bottle total: " + player.getInventory().countItem(Items.GLASS_BOTTLE));
        test.assertTrue(player.getFoodData().getFoodLevel() == 12 && player.getFoodData().getSaturationLevel() == 4.0F,
                "Rum restored food or saturation below full hunger");
        assertEffect(test, player, MobEffects.DAMAGE_BOOST, 2, 599);
        assertEffect(test, player, MobEffects.CONFUSION, 0, 599);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rumPreservesCreativeStacksAndStrongerEffects(GameTestHelper test) {
        var rum = ModItems.RUM.get();
        var player = diner(test);
        player.getAbilities().instabuild = true;
        player.setItemInHand(HAND, new ItemStack(rum, 16));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 900, 3));
        rum.use(test.getLevel(), player, HAND);
        tick(player, 32);
        var strength = player.getEffect(MobEffects.DAMAGE_BOOST);
        test.assertTrue(strength != null && strength.getAmplifier() == 3 && strength.getDuration() > 800,
                "Rum replaced a stronger existing effect");
        assertEffect(test, player, MobEffects.CONFUSION, 0, 599);
        test.assertTrue(player.getMainHandItem().is(rum) && player.getMainHandItem().getCount() == 16
                && player.getInventory().countItem(Items.GLASS_BOTTLE) == 0, "Creative drinking changed the inventory");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rumStrengthDoesNotIncreaseHarpoonOrRifleDamage(GameTestHelper test) {
        var player = diner(test);
        boolean[] weapons = {false, true};
        float[] before = new float[weapons.length];
        for (int i = 0; i < weapons.length; i++) {
            before[i] = rangedHit(test, player, weapons[i]);
            test.assertTrue(before[i] > 0, "Baseline projectile missed");
        }
        ModItems.RUM.get().finishUsingItem(ModItems.RUM.get().getDefaultInstance(), test.getLevel(), player);
        assertEffect(test, player, MobEffects.DAMAGE_BOOST, 2, 600);
        for (int i = 0; i < weapons.length; i++) {
            test.assertTrue(rangedHit(test, player, weapons[i]) == before[i], "Strength modified ranged damage");
        }
        test.succeed();
    }

    private static float rangedHit(GameTestHelper test, Player player, boolean rifle) {
        var level = test.getLevel();
        Vec3 start = Vec3.atCenterOf(test.absolutePos(BlockPos.ZERO).atY(164));
        player.moveTo(start.x, start.y, start.z, -90, 0);
        var target = EntityType.PIG.create(level);
        target.setNoAi(true);
        target.setNoGravity(true);
        target.setPos(start.add(2.5, 0.9, 0));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(80);
        target.setHealth(80);
        level.addFreshEntity(target);
        var bounds = new AABB(start, start.add(6, 3, 0)).inflate(2);
        if (rifle) {
            var stack = ModItems.FLINTLOCK_RIFLE.get().getDefaultInstance();
            net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean("aquatic_expansion:loaded", true));
            player.setItemInHand(HAND, stack);
            test.assertTrue(FlintlockItem.fireSelected(player), "Rifle did not fire");
            var bullets = level.getEntitiesOfClass(FlintlockPellet.class, bounds, bullet -> bullet.getOwner() == player);
            test.assertTrue(bullets.size() == 1, "Expected one rifle bullet");
            for (var bullet : bullets) {
                for (int i = 0; i < 4 && !bullet.isRemoved(); i++) bullet.tick();
                bullet.discard();
            }
        } else {
            var harpoon = ModItems.harpoon(HarpoonVariant.BAMBOO);
            player.getCooldowns().removeCooldown(harpoon);
            player.setItemInHand(HAND, harpoon.getDefaultInstance());
            test.assertTrue(harpoon.use(level, player, HAND).getResult().consumesAction(), "Harpoon did not launch");
            var spears = level.getEntitiesOfClass(HarpoonProjectile.class, bounds, shot -> shot.getOwner() == player);
            test.assertTrue(spears.size() == 1, "Expected one harpoon");
            for (var spear : spears) {
                for (int i = 0; i < 4 && !spear.isRemoved(); i++) spear.tick();
                spear.discard();
            }
        }
        float damage = 80 - target.getHealth();
        target.discard();
        return damage;
    }

    private static void tick(Player player, int count) {
        for (int i = 0; i < count; i++) player.tick();
    }

    private static Player diner(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 safe = Vec3.atCenterOf(test.absolutePos(BlockPos.ZERO).atY(146));
        player.setPos(safe);
        player.setNoGravity(true);
        return player;
    }

    private static void assertEffect(GameTestHelper test, Player player, net.minecraft.core.Holder<MobEffect> type, int amplifier, int minTicks) {
        var effect = player.getEffect(type);
        test.assertTrue(effect != null && effect.getAmplifier() == amplifier
                && effect.getDuration() >= minTicks && effect.getDuration() <= 600, "Unexpected effect: " + type);
    }
}
