package aquaticexpansion.entity.fish;

import net.minecraft.world.level.GameType;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BarracudaEquipmentGameTests {
    @GameTest(template = "sea_platinum_test")
    public static void seaPlatinumAndGoldAttraction(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (Item item : List.of(ModItems.SEA_PLATINUM_SWORD.get(), ModItems.SEA_PLATINUM_PICKAXE.get(),
                ModItems.SEA_PLATINUM_AXE.get(), ModItems.SEA_PLATINUM_SHOVEL.get(), ModItems.SEA_PLATINUM_HOE.get(),
                ModItems.SEA_PLATINUM_HELMET.get(), ModItems.SEA_PLATINUM_CHESTPLATE.get(),
                ModItems.SEA_PLATINUM_LEGGINGS.get(), ModItems.SEA_PLATINUM_BOOTS.get(), Items.GOLDEN_SWORD,
                Items.GOLDEN_PICKAXE, Items.GOLDEN_AXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_HOE, Items.GOLDEN_HELMET,
                Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS)) {
            player.getInventory().setItem(9, new ItemStack(item));
            helper.assertTrue(Barracuda.attractionChancePoints(player) == 0, "Backpack must not count " + item);
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
            helper.assertTrue(Barracuda.attractionChancePoints(player) == 75,
                    "Only the equipped copy of " + item + " should count");
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        var equipped = Map.of(EquipmentSlot.MAINHAND, ModItems.SEA_PLATINUM_SWORD.get(),
                EquipmentSlot.OFFHAND, Items.GOLDEN_PICKAXE, EquipmentSlot.HEAD, ModItems.SEA_PLATINUM_HELMET.get(),
                EquipmentSlot.CHEST, ModItems.SEA_PLATINUM_CHESTPLATE.get(),
                EquipmentSlot.LEGS, ModItems.SEA_PLATINUM_LEGGINGS.get(),
                EquipmentSlot.FEET, ModItems.SEA_PLATINUM_BOOTS.get());
        int expected = 0;
        for (var entry : equipped.entrySet()) {
            player.setItemSlot(entry.getKey(), new ItemStack(entry.getValue()));
            expected += 75;
            helper.assertTrue(Barracuda.attractionChancePoints(player) == expected,
                    "Each of the six equipment slots should add 7.5 percentage points");
        }
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100));
        helper.assertTrue(Barracuda.attractionChancePoints(player) == 1000, "Glowing should retain its existing override");
        helper.succeed();
    }
}
