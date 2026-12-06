package aquaticexpansion.entity.projectile;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GlydeFlintlockIntegrationGameTest {
    @GameTest(template = "sea_platinum_test", batch = "glyde_flintlock")
    public static void jellyfishHitCancelsReloadWithoutSpendingAmmo(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var difficulty = level.getDifficulty();
        server.setDifficulty(Difficulty.NORMAL, true);
        try {
            var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            var dry = test.absoluteVec(new Vec3(2.5, 4, 2.5));
            player.moveTo(dry.x, dry.y, dry.z, 0, 0);
            var gun = ModItems.BLUNDERBUSS.get();
            var weapon = new ItemStack(gun);
            var ammo = new ItemStack(ModItems.GRAPESHOT.get(), 8);
            player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
            player.getInventory().add(ammo);
            test.assertTrue(gun.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                    && FlintlockItem.isReloading(player), "The dry survival player must start reloading");
            int ammoBefore = player.getInventory().countItem(ModItems.GRAPESHOT.get());
            test.assertTrue(ammoBefore == 8, "Reload start must leave all eight rounds available");

            var source = ModEntityTypes.GLYDE.get().create(level);
            var projectile = ModEntityTypes.GLYDE_JELLYFISH.get().create(level);
            test.assertTrue(source != null && projectile != null, "The Glyde and its projectile must be registered");
            projectile.setOwner(source);
            projectile.setPos(dry.x, dry.y + 1, dry.z - 0.5);
            projectile.setDeltaMovement(0, 0, 1);
            projectile.onHitEntity(new EntityHitResult(player));

            var effect = player.getEffect(ModEffects.PARALYSIS);
            test.assertTrue(player.getHealth() == 15.0F && effect != null && effect.getAmplifier() == 1
                    && effect.getDuration() == 160 && Paralysis.isActive(player),
                    "A normal-difficulty Glyde hit must deal 5 HP and immediately start Paralysis II");
            test.assertTrue(!player.isUsingItem() && !FlintlockItem.isLoaded(weapon)
                    && player.getInventory().countItem(ModItems.GRAPESHOT.get()) == ammoBefore,
                    "The interrupted reload must keep the gun unloaded and preserve all ammunition");
            test.succeed();
        } finally {
            server.setDifficulty(difficulty, true);
        }
    }
}
