package aquaticexpansion.entity.fish;

import net.minecraft.world.level.GameType;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaUrchinContactGameTest {
    private static final int CONTACT_TEST_TICKS = 45;

    @GameTest(template = "sea_urchin_contact", timeoutTicks = 60)
    public static void sustainedContactBetweenSeaUrchinsDoesNotDamageEither(GameTestHelper test) {
        var type = ModEntityTypes.SEA_URCHIN.get();
        SeaUrchin first = test.spawnWithNoFreeWill(type, 5.5F, 3, 4.5F);
        SeaUrchin second = test.spawnWithNoFreeWill(type, 5.7F, 3, 4.5F);
        Vec3 firstPosition = first.position();
        Vec3 secondPosition = second.position();
        first.setNoAi(true);
        second.setNoAi(true);
        first.setNoGravity(true);
        second.setNoGravity(true);

        test.onEachTick(() -> {
            if (test.getTick() >= CONTACT_TEST_TICKS) {
                return;
            }
            hold(first, firstPosition);
            hold(second, secondPosition);
            test.assertTrue(first.getBoundingBox().intersects(second.getBoundingBox()), "Sea urchins did not overlap");
            test.assertTrue(first.getHealth() == first.getMaxHealth() && second.getHealth() == second.getMaxHealth(),
                    "Sea urchin contact reduced health");
        });

        test.runAtTickTime(CONTACT_TEST_TICKS, () -> {
            test.assertTrue(first.getHealth() == first.getMaxHealth() && second.getHealth() == second.getMaxHealth(),
                    "Sea urchin contact reduced health");
            var damage = test.getLevel().damageSources();
            var attacker = test.makeMockPlayer(GameType.SURVIVAL);
            test.assertTrue(first.hurt(damage.playerAttack(attacker), 1.0F)
                    && first.getHealth() == first.getMaxHealth() - 1.0F, "Player attack did not damage sea urchin");
            test.assertTrue(second.hurt(damage.explosion(null, null), 1.0F)
                    && second.getHealth() == second.getMaxHealth() - 1.0F, "Explosion did not damage sea urchin");
            test.succeed();
        });
    }

    private static void hold(SeaUrchin urchin, Vec3 position) {
        urchin.setPos(position.x, position.y, position.z);
        urchin.setDeltaMovement(Vec3.ZERO);
    }
}
