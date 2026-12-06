package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MarineStrandingGameTest {
    private static final String ROOM = "sea_urchin_contact";

    @GameTest(template = ROOM, batch = "king_crab_dry_movement", timeoutTicks = 120)
    public static void kingCrabCrawlsAndBreathesOnLand(GameTestHelper test) {
        prepareLand(test);
        // Keep the crab within the prepared dry floor while leaving it room to walk.
        for (int x = 4; x <= 12; x++) {
            for (int z = 0; z <= 8; z++) {
                if (x == 4 || x == 12 || z == 0 || z == 8) {
                    test.setBlock(new BlockPos(x, 2, z), Blocks.GLASS);
                    test.setBlock(new BlockPos(x, 3, z), Blocks.GLASS);
                }
            }
        }
        KingCrab crab = test.spawn(ModEntityTypes.KING_CRAB.get(), 8.5F, 2.01F, 4.5F);
        crab.getRandom().setSeed(42L);
        Vec3 origin = crab.position();
        crab.setAirSupply(0);
        boolean[] walked = {false};
        test.onEachTick(() -> walked[0] |= crab.motion() == KingCrab.Motion.WALK);
        test.runAtTickTime(80, () -> {
            test.assertTrue(!crab.isInWater() && !crab.isStranded() && crab.getHealth() == crab.getMaxHealth()
                            && crab.getAirSupply() == crab.getMaxAirSupply(),
                    "Crab left the dry test conditions at " + crab.position() + " (water=" + crab.isInWater()
                            + ", stranded=" + crab.isStranded() + ", air=" + crab.getAirSupply()
                            + ", health=" + crab.getHealth() + ")");
            test.assertTrue(walked[0] && crab.distanceToSqr(origin) > 0.25, "The crab did not crawl across dry ground");
            test.assertTrue(crab.hurt(test.getLevel().damageSources().generic(), 1.0F)
                            && crab.getHealth() == crab.getMaxHealth() - 1.0F,
                    "The crab did not take ordinary damage");
            crab.discard();
            test.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 60)
    public static void strandedFishHopsWhileSharksStayGrounded(GameTestHelper test) {
        prepareLand(test);
        var fish = test.spawn(ModEntityTypes.MACKEREL.get(), 6.5F, 2.01F, 4.5F);
        var sailfish = test.spawn(ModEntityTypes.SAILFISH.get(), 6.5F, 2.01F, 6.0F);
        var blacktip = test.spawn(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 8.5F, 2.01F, 4.5F);
        var tiger = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 10.5F, 2.01F, 4.5F);
        double floor = test.absolutePos(new BlockPos(8, 2, 4)).getY();
        double[] fishHopHeight = {0.0};
        double[] sailfishHopHeight = {0.0};
        test.onEachTick(() -> {
            if (test.getTick() >= 5 && test.getTick() < 30) {
                if (fish.isStranded()) {
                    fishHopHeight[0] = Math.max(fishHopHeight[0], fish.getY() - floor);
                }
                if (sailfish.isStranded()) {
                    sailfishHopHeight[0] = Math.max(sailfishHopHeight[0], sailfish.getY() - floor);
                }
                test.assertTrue(blacktip.isStranded() && tiger.isStranded()
                                && blacktip.onGround() && tiger.onGround(),
                        "A stranded shark left the ground or did not enter the stranded state");
            }
        });
        test.runAtTickTime(30, () -> {
            test.assertTrue(fishHopHeight[0] > 0.2, "A stranded ordinary fish did not hop");
            test.assertTrue(sailfishHopHeight[0] > 0.05 && sailfishHopHeight[0] < fishHopHeight[0],
                    "A stranded sailfish should make a lower hop than an ordinary fish");
            var fishBlock = fish.blockPosition();
            test.getLevel().setBlockAndUpdate(fishBlock, Blocks.WATER.defaultBlockState());
            test.getLevel().setBlockAndUpdate(fishBlock.above(), Blocks.WATER.defaultBlockState());
            fish.setDeltaMovement(Vec3.ZERO);
        });
        test.runAtTickTime(34, () -> {
            test.assertTrue(fish.isInWater() && !fish.isStranded(), "Water did not clear the stranded state");
            test.succeed();
        });
    }

    private static void prepareLand(GameTestHelper test) {
        for (int x = 5; x <= 11; x++) {
            for (int z = 1; z <= 7; z++) {
                test.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y <= 4; y++) {
                    test.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }
}
