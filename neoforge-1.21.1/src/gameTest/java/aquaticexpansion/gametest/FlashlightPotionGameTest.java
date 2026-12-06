package aquaticexpansion.gametest;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.core.Holder;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.TippedArrowRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FlashlightPotionGameTest {
    @GameTest(template = "sea_platinum_test", batch = "flashlight_items", timeoutTicks = 450)
    public static void flashlightFishBrewsOnlyFromOrdinaryNightVision(GameTestHelper test) {
        var extended = ModPotions.EXTENDED_NIGHT_VISION;
        var effect = extended.value().getEffects().get(0);
        test.assertTrue(extended.value().getEffects().size() == 1 && effect.getEffect() == MobEffects.NIGHT_VISION
                        && effect.getDuration() == 18000 && effect.getAmplifier() == 0, "Incorrect potion definition");
        var wholeFish = ModItems.FLASHLIGHT_FISH.get();
        var drinkable = bottle(Items.POTION, Potions.NIGHT_VISION);
        expectReagent(test, bottle(Items.POTION, Potions.AWKWARD), Items.GOLDEN_CARROT, Items.POTION, Potions.NIGHT_VISION);
        expectReagent(test, drinkable, Items.REDSTONE, Items.POTION, Potions.LONG_NIGHT_VISION);
        test.assertTrue(Potions.NIGHT_VISION.value().getEffects().get(0).getDuration() == 3600
                        && Potions.LONG_NIGHT_VISION.value().getEffects().get(0).getDuration() == 9600,
                "Vanilla night vision durations changed");
        for (ItemStack input : new ItemStack[]{bottle(Items.POTION, Potions.AWKWARD),
                bottle(Items.POTION, Potions.LONG_NIGHT_VISION), bottle(Items.SPLASH_POTION, Potions.NIGHT_VISION),
                bottle(Items.LINGERING_POTION, Potions.NIGHT_VISION)}) {
            test.assertTrue(TestSupport.brew(test.getLevel(), input, new ItemStack(wholeFish)).isEmpty(),
                    "The flashlight fish accepted a non-ordinary night vision potion");
        }
        var brewed = bottle(Items.POTION, extended);
        for (Item reagent : new Item[]{Items.REDSTONE, Items.GLOWSTONE_DUST, Items.FERMENTED_SPIDER_EYE}) {
            test.assertTrue(TestSupport.brew(test.getLevel(), brewed, new ItemStack(reagent)).isEmpty(),
                    "Unexpected additional recipe for extended night vision");
        }

        BlockPos position = new BlockPos(2, 2, 2);
        test.setBlock(position, Blocks.BREWING_STAND);
        var stand = (BrewingStandBlockEntity) test.getBlockEntity(position);
        stand.setItem(0, drinkable);
        stand.setItem(3, new ItemStack(wholeFish));
        stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        test.runAtTickTime(420, () -> {
            test.assertTrue(stand.getItem(0).is(Items.POTION) && TestSupport.potion(stand.getItem(0)) == extended
                            && stand.getItem(3).isEmpty(), "The brewing stand failed to consume one whole fish and finish the potion");
            test.succeed();
        });
    }

    @GameTest(template = "predator_waterway", batch = "flashlight_items", timeoutTicks = 70)
    public static void vanillaSplashCloudAndCraftedArrowsScaleExtendedNightVision(GameTestHelper test) {
        var extended = ModPotions.EXTENDED_NIGHT_VISION;
        var splashStack = expectReagent(test, bottle(Items.POTION, extended), Items.GUNPOWDER, Items.SPLASH_POTION, extended);
        var cloudStack = expectReagent(test, splashStack, Items.DRAGON_BREATH, Items.LINGERING_POTION, extended);
        var crafting = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < 9; i++) {
            crafting.setItem(i, i == 4 ? cloudStack : new ItemStack(Items.ARROW));
        }
        var recipe = new TippedArrowRecipe(CraftingBookCategory.MISC);
        var level = test.getLevel();
        test.assertTrue(recipe.matches(crafting.asCraftInput(), level), "The vanilla arrow recipe rejected the lingering potion");
        var arrows = recipe.assemble(crafting.asCraftInput(), level.registryAccess());
        test.assertTrue(arrows.getCount() == 8 && arrows.is(Items.TIPPED_ARROW) && TestSupport.potion(arrows) == extended,
                "The tipped arrows lost the original 15-minute potion base");

        var splashTarget = test.spawnWithNoFreeWill(EntityType.PIG, 3, 3, 4);
        var cloudTarget = test.spawnWithNoFreeWill(EntityType.PIG, 16, 3, 4);
        var arrowTarget = test.spawnWithNoFreeWill(EntityType.PIG, 29, 3, 4);
        for (var target : new LivingEntity[]{splashTarget, cloudTarget, arrowTarget}) {
            target.setNoGravity(true);
        }
        var splash = new PotionImpact(level, splashTarget);
        splash.setItem(splashStack);
        splash.hit(splashTarget);
        assertDuration(test, splashTarget, 18000, 18000, "direct splash impact");
        var lingering = new PotionImpact(level, cloudTarget);
        lingering.setItem(cloudStack);
        lingering.hit(cloudTarget);
        var arrow = new TippedImpact(level, arrowTarget, arrows);

        arrow.setDeltaMovement(0.5, 0, 0);
        arrow.hit(arrowTarget);
        assertDuration(test, arrowTarget, 2250, 2250, "tipped arrow impact");
        test.succeedWhen(() -> {
            assertDuration(test, cloudTarget, 4498, 4500, "lingering cloud application");
        });
    }

    private static ItemStack bottle(Item bottle, Holder<Potion> effect) {
        return PotionContents.createItemStack(bottle, effect);
    }

    private static ItemStack expectReagent(GameTestHelper test, ItemStack input, Item reagent, Item form, Holder<Potion> result) {
        var output = TestSupport.brew(test.getLevel(), input, new ItemStack(reagent));
        test.assertTrue(output.is(form) && TestSupport.potion(output) == result, "Wrong recipe result for " + reagent);
        return output;
    }

    private static void assertDuration(GameTestHelper test, LivingEntity target, int min, int max, String context) {
        var effect = target.getEffect(MobEffects.NIGHT_VISION);
        test.assertTrue(effect != null && effect.getAmplifier() == 0 && effect.getDuration() >= min
                        && effect.getDuration() <= max, "Bad effect duration for " + context + ": " + effect);
    }

    private static final class PotionImpact extends ThrownPotion {
        PotionImpact(Level level, LivingEntity target) {
            super(level, target.getX(), target.getY(), target.getZ());
        }

        void hit(LivingEntity target) {
            onHit(new EntityHitResult(target));
        }
    }

    private static final class TippedImpact extends Arrow {
        TippedImpact(Level level, LivingEntity target, ItemStack arrows) {
            super(level, target.getX(), target.getY(), target.getZ(), arrows, null);
        }

        void hit(LivingEntity target) {
            onHitEntity(new EntityHitResult(target));
        }
    }
}
