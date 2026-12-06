package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MarineMovementGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TANK = "sea_urchin_contact";

    @GameTest(template = TANK)
    public static void openWaterPropulsionScalesLinearly(GameTestHelper test) {
        fillTank(test);
        boolean enoughCruiseMotion = true;
        for (var type : List.of(ModEntityTypes.TIGER_SHARK.get(), ModEntityTypes.BLACKTIP_REEF_SHARK.get(),
                ModEntityTypes.MACKEREL.get(), ModEntityTypes.HAIRTAIL.get(), ModEntityTypes.MARINE_ANGELFISH.get(),
                ModEntityTypes.GROUPER.get(), ModEntityTypes.CUTTLEFISH.get(), ModEntityTypes.ANGLERFISH.get(),
                ModEntityTypes.LIONFISH.get(), ModEntityTypes.BARRACUDA.get())) {
            double cruise = type == ModEntityTypes.GROUPER.get() ? 0.65 : 1.0;
            AbstractMarineFish fish = test.spawn(type, 2.5F, 4, 4.5F);
            double movementAttribute = fish.getAttributeValue(Attributes.MOVEMENT_SPEED);
            double speed = measureSpeed(test, fish, cruise);
            LOGGER.info("Marine cruise {}: {} blocks per tick", EntityType.getKey(type), speed);
            enoughCruiseMotion &= speed >= movementAttribute * cruise * 0.15
                    && speed <= movementAttribute * cruise * 0.22;
            fish.discard();
        }
        test.assertTrue(enoughCruiseMotion, "A swimmer failed to translate its speed attribute into forward motion");
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void swimSpeedModifiersRemainLinearAboveUnitSteeringInput(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.CUTTLEFISH.get(), 2.5F, 4, 4.5F);
        double cruise = measureSpeed(test, fish, 1.0);
        double boosted = measureSpeed(test, fish, 3.0);
        double resumed = measureSpeed(test, fish, 1.0);
        LOGGER.info("Cuttlefish cruise, triple modifier and restored cruise: {}, {}, {} blocks per tick",
                cruise, boosted, resumed);
        test.assertTrue(Math.abs(boosted / cruise - 3.0) < 0.12, "A swim modifier was multiplied twice or clipped");
        test.assertTrue(Math.abs(resumed / cruise - 1.0) < 0.05, "Cruise retained a boost after the path changed");
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 145)
    public static void idleSwimmersHoldDepthInStillWater(GameTestHelper test) {
        fillTank(test);
        var tiger = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 4.5F, 5, 3.5F);
        var grouper = test.spawn(ModEntityTypes.GROUPER.get(), 8.5F, 3, 5.5F);
        tiger.goalSelector.removeAllGoals(goal -> true);
        grouper.goalSelector.removeAllGoals(goal -> true);
        double tigerDepth = tiger.getY();
        double grouperDepth = grouper.getY();
        test.runAtTickTime(120, () -> {
            LOGGER.info("Still-water idle height shift: tiger {}, grouper {}", tiger.getY() - tigerDepth,
                    grouper.getY() - grouperDepth);
            test.assertTrue(Math.abs(tiger.getY() - tigerDepth) < 0.05
                            && Math.abs(grouper.getY() - grouperDepth) < 0.05,
                    "An idle fish floated away from its depth in still water");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 290)
    public static void normalTigerSharkCruisesWithItsOwnGoal(GameTestHelper test) {
        verifyTigerCruise(test, false);
    }

    @GameTest(template = TANK, timeoutTicks = 290)
    public static void curiousTigerSharkCruisesWithItsOwnGoal(GameTestHelper test) {
        verifyTigerCruise(test, true);
    }

    @GameTest(template = TANK, timeoutTicks = 155)
    public static void schoolingFishCloseTheGapToTheirOwnLeader(GameTestHelper test) {
        fillTank(test);
        var mackerel = test.spawn(ModEntityTypes.MACKEREL.get(), 2.5F, 4, 2.5F);
        var mackerelLeader = test.spawn(ModEntityTypes.MACKEREL.get(), 9.5F, 4, 2.5F);
        var hairtail = test.spawn(ModEntityTypes.HAIRTAIL.get(), 2.5F, 6, 5.5F);
        var hairtailLeader = test.spawn(ModEntityTypes.HAIRTAIL.get(), 9.5F, 6, 5.5F);
        prepareSchool(mackerel, mackerelLeader);
        prepareSchool(hairtail, hairtailLeader);
        Vec3 mackerelAnchor = mackerelLeader.position();
        Vec3 hairtailAnchor = hairtailLeader.position();
        test.onEachTick(() -> {
            mackerelLeader.setPos(mackerelAnchor.x, mackerelAnchor.y, mackerelAnchor.z);
            mackerelLeader.setDeltaMovement(Vec3.ZERO);
            hairtailLeader.setPos(hairtailAnchor.x, hairtailAnchor.y, hairtailAnchor.z);
            hairtailLeader.setDeltaMovement(Vec3.ZERO);
        });
        test.runAtTickTime(125, () -> {
            double mackerelGap = mackerel.distanceTo(mackerelLeader);
            double hairtailGap = hairtail.distanceTo(hairtailLeader);
            LOGGER.info("School gaps from 7 blocks after 125 ticks: mackerel {}, hairtail {}", mackerelGap, hairtailGap);
            test.assertTrue(mackerelGap < 3.0 && hairtailGap < 3.0,
                    "A school follower failed to approach its own leader");
            test.assertTrue(WaterColumn.isDeep(test.getLevel(), hairtail.blockPosition())
                            && Math.abs(hairtail.getY() - hairtailLeader.getY()) < 2.0,
                    "Hairtail left its deep-water level at " + test.relativeVec(hairtail.position())
                            + " with leader at " + test.relativeVec(hairtailLeader.position()));
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 180)
    public static void seabedCrawlersMoveWithoutSwitchingToFreeSwimming(GameTestHelper test) {
        fillTank(test);
        var crab = test.spawn(ModEntityTypes.KING_CRAB.get(), 4.5F, 2, 2.5F);
        var urchin = test.spawn(ModEntityTypes.SEA_URCHIN.get(), 8.5F, 2, 6.5F);
        crab.getRandom().setSeed(205);
        urchin.getRandom().setSeed(55);
        double floor = crab.getY();
        Vec3[] previous = {crab.position(), urchin.position()};
        double[] distance = {0.0, 0.0};
        test.onEachTick(() -> {
            distance[0] += crab.position().subtract(previous[0]).horizontalDistance();
            distance[1] += urchin.position().subtract(previous[1]).horizontalDistance();
            previous[0] = crab.position();
            previous[1] = urchin.position();
            test.assertTrue(Math.abs(crab.getY() - floor) < 0.05 && Math.abs(urchin.getY() - floor) < 0.05,
                    "A crawler left the bottom of the flat tank");
        });
        test.runAtTickTime(150, () -> {
            LOGGER.info("Seabed distance over 150 ticks: king crab {}, sea urchin {}", distance[0], distance[1]);
            test.assertTrue(distance[0] > 1.0 && distance[1] > 0.3, "A seabed crawler did not move on valid seabed");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 320)
    public static void grouperCruisesAtDifferentDepthsInOpenWater(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.GROUPER.get(), 7.5F, 8, 4.5F);
        fish.getRandom().setSeed(451);
        Vec3[] previous = {fish.position()};
        double[] horizontal = {0};
        double[] height = {fish.getY(), fish.getY()};
        boolean[] openWaterPath = {false};
        test.onEachTick(() -> {
            horizontal[0] += fish.position().subtract(previous[0]).horizontalDistance();
            previous[0] = fish.position();
            height[0] = Math.min(height[0], fish.getY());
            height[1] = Math.max(height[1], fish.getY());
            var path = fish.getNavigation().getPath();
            openWaterPath[0] |= path != null && test.relativePos(path.getTarget()).getY() > 7;
        });
        test.runAtTickTime(295, () -> {
            LOGGER.info("Grouper open-water cruise: horizontal distance {}, vertical range {}, open-water path {}",
                    horizontal[0], height[1] - height[0], openWaterPath[0]);
            test.assertTrue(horizontal[0] > 1 && height[1] - height[0] > 1 && openWaterPath[0],
                    "The grouper did not navigate and change depth in open water");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 95)
    public static void grouperFleesAnAttackerInOpenWaterAndResumesSwimming(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.GROUPER.get(), 6.5F, 8, 4.5F);
        var attacker = test.spawn(EntityType.DROWNED, 3.5F, 8, 4.5F);
        attacker.setNoAi(true);
        attacker.setNoGravity(true);
        fish.getRandom().setSeed(451);
        var source = attacker.position();
        double start = fish.distanceToSqr(source);
        test.runAtTickTime(4, () -> test.assertTrue(
                fish.hurt(test.getLevel().damageSources().mobAttack(attacker), 1), "Fixture attack failed"));
        test.runAtTickTime(35, () -> test.assertTrue(
                fish.motion() == AbstractBreedableMarineFish.Motion.FLEE && fish.distanceToSqr(source) > start + 1,
                "The grouper did not swim away from its attacker"));
        test.runAtTickTime(80, () -> {
            test.assertTrue(fish.motion() == AbstractBreedableMarineFish.Motion.SWIM,
                    "The grouper did not return to ordinary swimming after fleeing");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 115)
    public static void tigerSharkTurnsBeforePushingAwayFromItsWaypoint(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 4, 4, 4);
        fish.goalSelector.removeAllGoals(goal -> true);
        double startX = fish.getX();
        BlockPos target = test.absolutePos(new BlockPos(9, 4, 4));
        test.runAtTickTime(3, () -> {
            fish.setYRot(90);
            var path = fish.getNavigation().createPath(target, 1);
            test.assertTrue(path != null && path.canReach() && fish.getNavigation().moveTo(path, 1.0),
                    "The shark could not plan a straight eastward path");
        });
        test.runAtTickTime(8, () -> test.assertTrue(fish.getX() >= startX - 0.01,
                "The shark pushed in the opposite direction before facing its waypoint"));
        test.runAtTickTime(100, () -> {
            test.assertTrue(fish.getX() >= startX + 3.0, "The shark failed to advance after turning");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 160)
    public static void tigerSharkCanFollowASteepUnderwaterPath(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 5, 3, 4);
        fish.goalSelector.removeAllGoals(goal -> true);
        BlockPos target = test.absolutePos(new BlockPos(6, 8, 4));
        double startY = fish.getY();
        test.runAtTickTime(3, () -> {
            var path = fish.getNavigation().createPath(target, 0);
            test.assertTrue(path != null && path.canReach() && fish.getNavigation().moveTo(path, 1.0),
                    "The shark could not plan a path to a higher underwater waypoint");
        });
        test.runAtTickTime(145, () -> {
            LOGGER.info("Tiger shark steep path: rose {} blocks", fish.getY() - startY);
            test.assertTrue(fish.isInWater() && fish.getY() >= startY + 4.0,
                    "The shark could not build up enough pitch to reach the waypoint");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 230)
    public static void tigerSharkNavigatesAroundAReefInShallowWater(GameTestHelper test) {
        fillTank(test, 6);
        for (int y = 2; y <= 6; y++) {
            for (int z = 3; z <= 5; z++) {
                test.setBlock(new BlockPos(6, y, z), Blocks.STONE);
            }
        }
        TigerShark fish = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 3.0F, 4, 4.0F);
        fish.goalSelector.removeAllGoals(goal -> true);
        BlockPos target = test.absolutePos(new BlockPos(9, 4, 4));
        test.runAtTickTime(3, () -> {
            var path = fish.getNavigation().createPath(target, 1);
            test.assertTrue(path != null && path.canReach() && fish.getNavigation().moveTo(path, 1.0),
                    "No reachable path around a rock with an open channel to either side");
        });
        test.onEachTick(() -> {
            if (test.getTick() > 3) {
                test.assertTrue(fish.isInWater(), "The shallow reef diverted a tiger shark out of water");
            }
        });
        test.runAtTickTime(200, () -> {
            Vec3 end = test.relativeVec(fish.position());
            LOGGER.info("Tiger shark reef detour: final relative position {}", end);
            test.assertTrue(end.x >= 8.0, "The shark did not swim around the reef to the other side");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 225)
    public static void blacktipFleesAndThenResumesCruise(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 4, 5, 4);
        fish.getRandom().setSeed(15);
        Vec3 start = fish.position();
        double[] furthest = {0.0};
        boolean[] fled = {false};
        test.runAtTickTime(3, () -> test.assertTrue(fish.hurt(test.getLevel().damageSources().generic(), 1.0F),
                "The blacktip reef shark did not take the test hit"));
        test.onEachTick(() -> {
            if (fish.motion() == AbstractSharkEntity.Motion.FLEE) {
                fled[0] = true;
                furthest[0] = Math.max(furthest[0], fish.position().subtract(start).horizontalDistance());
            }
        });
        test.runAtTickTime(195, () -> {
            LOGGER.info("Blacktip reef shark fleeing horizontal displacement: {} blocks", furthest[0]);
            test.assertTrue(fled[0] && furthest[0] > 1.0 && fish.motion() == AbstractSharkEntity.Motion.SWIM
                            && fish.getTarget() == null,
                    "The shark failed to escape or return to its ordinary cruise state");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 230)
    public static void tigerSharkRetaliatesThenReturnsToCruise(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 3, 5, 4);
        var attacker = test.spawn(EntityType.DROWNED, 8, 5, 4);
        attacker.setNoAi(true);
        attacker.setNoGravity(true);
        double health = attacker.getHealth();
        test.runAtTickTime(3, () -> test.assertTrue(
                fish.hurt(test.getLevel().damageSources().mobAttack(attacker), 1.0F), "Retaliation was not triggered"));
        test.runAtTickTime(105, () -> {
            LOGGER.info("Tiger shark retaliation target health: {} to {}", health, attacker.getHealth());
            test.assertTrue(attacker.getHealth() < health, "The shark did not reach and bite its underwater attacker");
            attacker.discard();
        });
        test.runAtTickTime(200, () -> {
            test.assertTrue(fish.motion() == AbstractSharkEntity.Motion.SWIM && fish.getTarget() == null,
                    "The shark did not return to cruising after losing its attacker");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 220)
    public static void tigerSharkPredationApproachesPreyAndResumesCruise(GameTestHelper test) {
        verifyTigerHunt(test, false);
    }

    @GameTest(template = TANK, timeoutTicks = 220)
    public static void curiousTigerSharkProbesAndResumesCruise(GameTestHelper test) {
        verifyTigerHunt(test, true);
    }

    private static void verifyTigerHunt(GameTestHelper test, boolean probe) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 3, 5, 4);
        var target = probe ? test.spawn(EntityType.DROWNED, 8, 5, 4) : test.spawn(EntityType.COD, 8, 5, 4);
        target.setNoAi(true);
        target.setNoGravity(true);
        float health = target.getHealth();
        var saved = new CompoundTag();
        fish.addAdditionalSaveData(saved);
        saved.putBoolean("Curious", probe);
        if (probe) {
            saved.putLong("NextProbeAt", test.getLevel().getGameTime() + 4);
        }
        fish.readAdditionalSaveData(saved);
        int priority = probe ? 1 : 2;
        var hunt = fish.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == priority)
                .findFirst().orElseThrow();
        var cruise = fish.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == 3)
                .findFirst().orElseThrow();
        fish.goalSelector.removeAllGoals(goal -> true);

        test.runAtTickTime(3, () -> {
            if (!probe) {
                // This seed schedules the first check one tick after initialization.
                fish.getRandom().setSeed(0);
                test.assertTrue(!hunt.canUse(), "First predation search should wait for its scheduled tick");
            }
        });
        test.runAtTickTime(6, () -> {
            // This seed yields a first draw below both real start probabilities.
            fish.getRandom().setSeed(4096);
            test.assertTrue(hunt.canUse(), "The underwater target was rejected by " + hunt.getGoal());
            hunt.start();
        });
        Vec3[] resumedAt = {null};
        test.onEachTick(() -> {
            if (test.getTick() <= 6 || resumedAt[0] != null) {
                return;
            }
            if (hunt.canContinueToUse()) {
                hunt.tick();
            } else {
                hunt.stop();
                resumedAt[0] = fish.position();
                fish.goalSelector.addGoal(cruise.getPriority(), cruise.getGoal());
            }
        });
        test.runAtTickTime(195, () -> {
            LOGGER.info("Tiger shark probe={} target health {} to {}, resumed cruise at {}",
                    probe, health, target.getHealth(), resumedAt[0]);
            test.assertTrue(target.getHealth() < health && resumedAt[0] != null,
                    "The shark did not reach its target, bite and leave the attack state");
            test.assertTrue(fish.motion() == AbstractSharkEntity.Motion.SWIM && fish.getTarget() == null
                            && fish.position().subtract(resumedAt[0]).horizontalDistance() > 0.25,
                    "The shark failed to resume swimming after the encounter");
            test.succeed();
        });
    }

    private static void verifyTigerCruise(GameTestHelper test, boolean curious) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 3.0F, 5, 4.0F);
        var saved = new CompoundTag();
        fish.addAdditionalSaveData(saved);
        saved.putBoolean("Curious", curious);
        fish.readAdditionalSaveData(saved);
        fish.getRandom().setSeed(2935);
        Vec3[] previous = {fish.position()};
        double[] distance = {0.0};
        double[] maximumTick = {0.0};
        test.onEachTick(() -> {
            double step = fish.position().subtract(previous[0]).horizontalDistance();
            distance[0] += step;
            maximumTick[0] = Math.max(maximumTick[0], step);
            previous[0] = fish.position();
            if (test.getTick() > 2) {
                test.assertTrue(fish.isInWater(), "Unprovoked tiger shark left the water");
            }
        });
        test.runAtTickTime(260, () -> {
            LOGGER.info("Tiger shark curious={} over 260 ticks: horizontal path {}, peak per tick {}",
                    curious, distance[0], maximumTick[0]);
            test.assertTrue(fish.isCurious() == curious && fish.getTarget() == null,
                    "The tank did not measure ordinary tiger shark cruise");
            test.assertTrue(distance[0] > 2.0 && maximumTick[0] > 0.045, "Tiger shark cruised too slowly in open water");
            test.succeed();
        });
    }

    private static void prepareSchool(AbstractSchoolingMarineFish follower, AbstractSchoolingMarineFish leader) {
        leader.setNoAi(true);
        leader.setNoGravity(true);
        var identity = new CompoundTag();
        follower.addAdditionalSaveData(identity);
        identity.putUUID("School", leader.getUUID());
        follower.readAdditionalSaveData(identity);
        leader.addAdditionalSaveData(identity);
        identity.putUUID("School", leader.getUUID());
        leader.readAdditionalSaveData(identity);
    }

    private static double measureSpeed(GameTestHelper test, AbstractMarineFish fish, double modifier) {
        fish.goalSelector.removeAllGoals(goal -> true);
        Vec3 start = test.absoluteVec(new Vec3(2.5, 4, 4.5));
        BlockPos target = test.absolutePos(new BlockPos(10, 4, 4));
        fish.getNavigation().stop();
        fish.moveTo(start.x, start.y, start.z, -90, 0);
        fish.setDeltaMovement(Vec3.ZERO);
        fish.baseTick();
        var path = fish.getNavigation().createPath(target, 0);
        test.assertTrue(path != null && path.canReach() && fish.getNavigation().moveTo(path, modifier),
                "Controlled swimming lane must be navigable by " + EntityType.getKey(fish.getType()));
        for (int tick = 0; tick < 20; tick++) {
            fish.tick();
        }
        Vec3 before = fish.position();
        for (int tick = 0; tick < 6; tick++) {
            fish.tick();
        }
        return fish.position().subtract(before).horizontalDistance() / 6.0;
    }

    private static void fillTank(GameTestHelper test) {
        fillTank(test, 11);
    }

    private static void fillTank(GameTestHelper test, int surfaceY) {
        for (int x = 0; x <= 12; x++) {
            for (int z = 0; z <= 8; z++) {
                for (int y = 1; y <= surfaceY; y++) {
                    var block = x == 0 || x == 12 || z == 0 || z == 8 || y == 1 ? Blocks.STONE : Blocks.WATER;
                    test.setBlock(new BlockPos(x, y, z), block);
                }
            }
        }
    }
}
