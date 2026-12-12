package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TridentMeleeGameTests {
    @GameTest(template = "sea_platinum_test")
    public static void tridentMeleeUsesOneMainHandModifierAndStopsAtWalls(GameTestHelper test) {
        var start = Vec3.atCenterOf(test.absolutePos(new BlockPos(2, 0, 2)).atY(146));
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(start.x, start.y, start.z, -90, 0);
        player.setNoGravity(true);
        near(test, player.entityInteractionRange(), 3, "Survival base reach");
        double blockReach = player.blockInteractionRange();
        var trident = Items.TRIDENT.getDefaultInstance();
        player.setItemInHand(InteractionHand.OFF_HAND, trident.copy());
        player.tick();
        near(test, player.entityInteractionRange(), 3, "Offhand trident reach");
        player.setItemInHand(InteractionHand.MAIN_HAND, trident);
        player.tick();
        near(test, player.entityInteractionRange(), 4, "Main-hand trident reach");
        near(test, player.blockInteractionRange(), blockReach, "Block reach");
        near(test, player.getAttributeValue(Attributes.ATTACK_DAMAGE), 9, "Attack damage");
        near(test, player.getAttributeValue(Attributes.ATTACK_SPEED), 1.1, "Attack speed");

        var level = test.getLevel();
        var target = EntityType.IRON_GOLEM.create(level);
        double extent = target.getBbWidth() / 2 + target.getPickRadius();
        target.setPos(start.add(3.9 + extent, 0, 0));
        test.assertTrue(TridentMelee.canAttack(player, target), "Visible hitbox inside the extended reach was rejected");
        target.setPos(start.add(4 + extent, 0, 0));
        test.assertTrue(TridentMelee.canAttack(player, target), "Visible hitbox exactly at four blocks was rejected");
        target.setPos(start.add(4.1 + extent, 0, 0));
        test.assertTrue(!TridentMelee.canAttack(player, target), "Hitbox outside four blocks was accepted");
        target.setPos(start.add(3.9 + extent, 0, 0));
        var wall = BlockPos.containing(player.getEyePosition().add(2, 0, 0));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        test.assertTrue(!TridentMelee.canAttack(player, target), "An intervening stone block did not stop melee");
        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());

        for (int i = 0; i < 3; i++) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.tick();
            near(test, player.entityInteractionRange(), 3, "Unequipped trident reach");
            player.setItemInHand(InteractionHand.MAIN_HAND, trident.copy());
            player.tick();
            near(test, player.entityInteractionRange(), 4, "Re-equipped trident reach");
        }
        test.succeed();
    }

    private static void near(GameTestHelper test, double actual, double expected, String label) {
        test.assertTrue(Math.abs(actual - expected) < 1.0E-5, label + ": expected " + expected + ", found " + actual);
    }
}
