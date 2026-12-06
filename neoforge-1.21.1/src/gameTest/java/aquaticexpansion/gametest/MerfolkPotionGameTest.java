package aquaticexpansion.gametest;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.core.Holder;
import java.util.List;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MerfolkPotionGameTest {
    @GameTest(template = "sea_platinum_test", batch = "merfolk_brewing", timeoutTicks = 880)
    public static void fishMawAndCoelacanthBrewTheSameMerfolkPotions(GameTestHelper test) {
        var base = ModPotions.MERFOLK;
        var extended = ModPotions.LONG_MERFOLK;
        for (var potion : List.of(base, extended)) {
            var brewed = PotionContents.createItemStack(Items.POTION, potion);
            test.assertTrue(TestSupport.brew(test.getLevel(), brewed, new ItemStack(Items.GLOWSTONE_DUST)).isEmpty(),
                    "Glowstone should not enhance merfolk");
            var splash = TestSupport.brew(test.getLevel(), brewed, new ItemStack(Items.GUNPOWDER));
            test.assertTrue(splash.is(Items.SPLASH_POTION) && TestSupport.potion(splash) == potion,
                    "Vanilla gunpowder conversion lost the merfolk potion");
            var lingering = TestSupport.brew(test.getLevel(), splash, new ItemStack(Items.DRAGON_BREATH));
            test.assertTrue(lingering.is(Items.LINGERING_POTION) && TestSupport.potion(lingering) == potion,
                    "Vanilla dragon breath conversion lost the merfolk potion");
        }
        var stands = new BrewingStandBlockEntity[2];
        var ingredients = new ItemStack[]{new ItemStack(ModItems.FISH_MAW.get()), new ItemStack(ModItems.COELACANTH.get())};
        for (int i = 0; i < stands.length; i++) {
            var position = new BlockPos(1 + i, 2, 2);
            test.setBlock(position, Blocks.BREWING_STAND);
            stands[i] = (BrewingStandBlockEntity) test.getBlockEntity(position);
            stands[i].setItem(0, PotionContents.createItemStack(Items.POTION, Potions.AWKWARD));
            stands[i].setItem(3, ingredients[i]);
            stands[i].setItem(4, new ItemStack(Items.BLAZE_POWDER));
        }
        var water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        test.assertTrue(TestSupport.brew(test.getLevel(), water, new ItemStack(ModItems.COELACANTH.get())).isEmpty(),
                "Coelacanth should require the same awkward base as fish maw");
        test.runAtTickTime(420, () -> {
            for (var stand : stands) {
                assertBrewed(test, stand, base, 9000);
                stand.setItem(3, new ItemStack(Items.REDSTONE));
            }
        });
        test.runAtTickTime(840, () -> {
            for (var stand : stands) {
                assertBrewed(test, stand, extended, 24000);
            }
            test.succeed();
        });
    }

    private static void assertBrewed(GameTestHelper test, BrewingStandBlockEntity stand, Holder<Potion> potion, int ticks) {
        var stack = stand.getItem(0);
        test.assertTrue(stack.is(Items.POTION) && TestSupport.potion(stack) == potion && stand.getItem(3).isEmpty(),
                "The brewing stand did not consume the ingredient and produce the expected potion");
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        stack.copy().finishUsingItem(test.getLevel(), player);
        var effect = player.getEffect(ModEffects.MERFOLK);
        test.assertTrue(effect != null && effect.getDuration() == ticks && effect.getAmplifier() == 0
                        && !player.hasEffect(MobEffects.WATER_BREATHING), "Drinking did not apply only merfolk I");
    }
}
