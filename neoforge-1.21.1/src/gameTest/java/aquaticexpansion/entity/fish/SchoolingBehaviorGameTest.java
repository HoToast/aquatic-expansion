package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SchoolingBehaviorGameTest {
    private static final String TANK = "predator_waterway";
    private static final String BATCH = "schooling";

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 620)
    public static void tenMackerelSchoolTurnRejoinAndReelect(GameTestHelper test) {
        verifyFormation(test, ModEntityTypes.MACKEREL.get(), 10);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 620)
    public static void sixTunaSchoolTurnRejoinAndReelect(GameTestHelper test) {
        verifyFormation(test, ModEntityTypes.SKIPJACK_TUNA.get(), 6);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 320)
    public static void tenMackerelFleeTogetherThenRegroup(GameTestHelper test) {
        verifyEscape(test, ModEntityTypes.MACKEREL.get(), 10);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 320)
    public static void sixTunaFleeTogetherThenRegroup(GameTestHelper test) {
        verifyEscape(test, ModEntityTypes.SKIPJACK_TUNA.get(), 6);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 400)
    public static void schoolsDoNotFollowIntoMidnight(GameTestHelper test) {
        BlockPos anchor = test.absolutePos(new BlockPos(0, 0, 0)).atY(0);
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var pelagic = biomes.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        var midnight = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(0, -7, 0), anchor.offset(37, 15, 8))) {
            boolean wall = pos.getX() == anchor.getX() || pos.getX() == anchor.getX() + 37
                    || pos.getZ() == anchor.getZ() || pos.getZ() == anchor.getZ() + 8 || pos.getY() == -7;
            level.setBlock(pos, (wall ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
        }
        int minQuartX = QuartPos.fromBlock(anchor.getX());
        int maxQuartX = QuartPos.fromBlock(anchor.getX() + 37);
        int minQuartZ = QuartPos.fromBlock(anchor.getZ());
        int maxQuartZ = QuartPos.fromBlock(anchor.getZ() + 8);
        for (int x = anchor.getX() >> 4; x <= (anchor.getX() + 37) >> 4; x++) {
            for (int z = anchor.getZ() >> 4; z <= (anchor.getZ() + 8) >> 4; z++) {
                var chunk = level.getChunk(x, z);
                // The ordinary swimming tanks can share chunks with this boundary fixture.
                chunk.fillBiomesFromNoise((qx, qy, qz, sampler) -> {
                    boolean insideTank = qx >= minQuartX && qx <= maxQuartX && qz >= minQuartZ && qz <= maxQuartZ
                            && qy >= QuartPos.fromBlock(-7) && qy <= QuartPos.fromBlock(15);
                    if (insideTank) {
                        return qy >= 0 ? pelagic : midnight;
                    }
                    return chunk.getNoiseBiome(qx, qy, qz);
                }, level.getChunkSource().randomState().sampler());
            }
        }
        Vec3 center = Vec3.atBottomCenterOf(anchor.offset(8, 4, 4));
        var mackerel = spawnPack(test, ModEntityTypes.MACKEREL.get(), 10, center);
        var tuna = spawnPack(test, ModEntityTypes.SKIPJACK_TUNA.get(), 6, center.add(19, 0, 0));
        var leaders = List.of(mackerel.get(0), tuna.get(0));
        for (var leader : leaders) {
            leader.setNoAi(true);
            leader.setPos(leader.getX(), -1.5, leader.getZ());
        }
        var followers = new ArrayList<AbstractSchoolingMarineFish>();
        followers.addAll(mackerel.subList(1, mackerel.size()));
        followers.addAll(tuna.subList(1, tuna.size()));
        test.onEachTick(() -> test.assertTrue(followers.stream().allMatch(fish -> fish.getY() >= 0.0),
                "A follower crossed into midnight behind its leader"));
        test.runAtTickTime(28, () -> leaders.forEach(leader -> leader.setNoAi(false)));
        test.startSequence().thenIdle(150).thenWaitUntil(() -> {
            test.assertTrue(leaders.stream().allMatch(leader -> leader.getY() >= 0.0),
                    "The higher-priority depth goal did not bring both leaders back");
            test.assertTrue(compact(mackerel) >= 8 && compact(tuna) >= 5,
                    "The schools failed to rejoin their leaders above midnight: mackerel " + compact(mackerel)
                            + ", tuna " + compact(tuna));
        }).thenExecute(() -> {
            LogUtils.getLogger().info("Schools rejoined above midnight: mackerel {}, tuna {}", compact(mackerel), compact(tuna));
            mackerel.forEach(AbstractSchoolingMarineFish::discard);
            tuna.forEach(AbstractSchoolingMarineFish::discard);
        }).thenSucceed();
    }

    private static void verifyFormation(GameTestHelper test,
                                        EntityType<? extends AbstractSchoolingMarineFish> type, int size) {
        fillTank(test);
        var fish = spawnPack(test, type, size, pos(test, 10.5, 4.0, 4.5));
        var leader = fish.get(0);
        var outsider = spawnPack(test, type, 1, pos(test, 5.5, 4.0, 6.5)).get(0);
        outsider.setNoAi(true);
        var follower = fish.get(size - 1);
        double[] metrics = new double[6]; // samples, compact samples, heading samples, matching headings, travel, obstacle X
        Vec3 start = leader.position();
        Vec3[] previous = {start};
        test.onEachTick(() -> {
            long tick = test.getTick();
            if (tick >= 30 && tick <= 185) {
                if (tick % 5 == 0) {
                    metrics[0]++;
                    if (compact(fish) >= size - 2) {
                        metrics[1]++;
                    }
                    Vec3 heading = horizontal(leader.getDeltaMovement());
                    if (heading.lengthSqr() > 0.0025) {
                        for (var member : fish.subList(1, size)) {
                            Vec3 movement = horizontal(member.getDeltaMovement());
                            if (movement.lengthSqr() > 0.0016) {
                                metrics[2]++;
                                if (heading.normalize().dot(movement.normalize()) > 0.3) {
                                    metrics[3]++;
                                }
                            }
                        }
                    }
                }
                metrics[4] += horizontal(leader.position().subtract(previous[0])).length();
            }
            if (tick >= 210 && tick <= 390) {
                metrics[5] = Math.max(metrics[5], test.relativeVec(leader.position()).x);
            }
            previous[0] = leader.position();
        });
        test.runAtTickTime(190, () -> {
            LogUtils.getLogger().info("Schooling {} open-water samples compact {}/{}, aligned {}/{}, lead travel {}",
                    EntityType.getKey(type), metrics[1], metrics[0], metrics[3], metrics[2], metrics[4]);
            test.assertTrue(metrics[1] >= metrics[0] * 0.70 && metrics[4] > 4.0
                            && metrics[2] > 15 && metrics[3] > metrics[2] * 0.5,
                    "Open-water fish did not maintain a compact, co-moving school");
            for (BlockPos cell : BlockPos.betweenClosed(new BlockPos(19, 2, 3), new BlockPos(20, 5, 5))) {
                test.setBlock(cell, Blocks.STONE);
            }
            for (int i = 0; i < size; i++) {
                move(fish.get(i), pos(test, 13.5 - i / 3, 4.0, 3.2 + (i % 3) * 1.2));
            }
            leader.goalSelector.removeAllGoals(goal -> true);
        });
        test.runAtTickTime(195, () -> pathTo(test, leader, 22, 6, 4));
        test.runAtTickTime(275, () -> pathTo(test, leader, 28, 4, 4));
        // Leaders keep their second target while the last followers clear the obstacle.
        test.runAtTickTime(390, () -> {
            LogUtils.getLogger().info("Schooling {} obstacle: furthest x {}, compact {}",
                    EntityType.getKey(type), metrics[5], compact(fish));
            test.assertTrue(metrics[5] > 22 && compact(fish) >= size - 2,
                    "The school did not navigate together past the raised seabed");
            pathTo(test, leader, 24, 4, 6);
            move(follower, pos(test, 10.5, 4.0, 6.5));
        });
        test.runAtTickTime(540, () -> {
            LogUtils.getLogger().info("Schooling {} detached follower gap after rejoining {}",
                    EntityType.getKey(type), follower.distanceTo(leader));
            test.assertTrue(follower.distanceTo(leader) < 5.5, "The detached follower failed to rejoin after the turn");
            test.assertTrue(!outsider.schoolId().equals(leader.schoolId()), "Separate schools merged");
            leader.kill();
        });
        test.runAtTickTime(585, () -> {
            var survivors = fish.subList(1, size);
            var replacement = survivors.get(0).schooling().leader();
            test.assertTrue(replacement != leader && survivors.stream().allMatch(f -> f.schooling().leader() == replacement),
                    "The remaining school did not elect the same live leader");
            fish.forEach(AbstractSchoolingMarineFish::discard);
            outsider.discard();
            test.succeed();
        });
    }

    private static void verifyEscape(GameTestHelper test,
                                     EntityType<? extends AbstractSchoolingMarineFish> type, int size) {
        fillTank(test);
        var fish = spawnPack(test, type, size, pos(test, 12.5, 4.0, 4.5));
        var predator = test.spawn(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 3.5F, 4, 4.5F);
        predator.setNoAi(true);
        test.runAtTickTime(3, () -> test.assertTrue(fish.get(0).hurt(test.getLevel().damageSources().mobAttack(predator), 1),
                "Predator attack did not land"));
        test.runAtTickTime(24, () -> {
            Vec3 away = pos(test, 12.5, 4.0, 4.5).subtract(predator.position()).normalize();
            long fleeing = fish.stream().filter(SchoolingBehaviorGameTest::fleeing).count();
            long sameHeading = fish.stream().filter(f -> f.getDeltaMovement().dot(away) > 0.025).count();
            LogUtils.getLogger().info("Schooling {} after attack: fleeing {}, heading away {}", EntityType.getKey(type),
                    fleeing, sameHeading);
            test.assertTrue(fleeing == size && sameHeading >= size - 2,
                    "The school did not choose a coherent escape heading");
            predator.discard();
        });
        test.runAtTickTime(290, () -> {
            test.assertTrue(fish.stream().noneMatch(SchoolingBehaviorGameTest::fleeing) && compact(fish) >= size - 2,
                    "The fish did not regroup after the school alarm expired");
            fish.forEach(AbstractSchoolingMarineFish::discard);
            test.succeed();
        });
    }

    private static List<AbstractSchoolingMarineFish> spawnPack(GameTestHelper test,
            EntityType<? extends AbstractSchoolingMarineFish> type, int size, Vec3 center) {
        var level = test.getLevel();
        var fish = new ArrayList<AbstractSchoolingMarineFish>(size);
        SpawnGroupData school = null;
        for (int i = 0; i < size; i++) {
            var member = type.create(level);
            member.setUUID(new UUID(BlockPos.containing(center).asLong(), i + 1L));
            move(member, center.add(-i / 3, i % 2 * 0.3, (i % 3 - 1) * 0.9));
            member.getRandom().setSeed(861 + i);
            member.setPersistenceRequired();
            school = member.finalizeSpawn(level, level.getCurrentDifficultyAt(member.blockPosition()),
                    MobSpawnType.NATURAL, school);
            level.addFreshEntity(member);
            fish.add(member);
        }
        return fish;
    }

    private static void pathTo(GameTestHelper test, AbstractSchoolingMarineFish fish, int x, int y, int z) {
        var path = fish.getNavigation().createPath(test.absolutePos(new BlockPos(x, y, z)), 0);
        test.assertTrue(path != null && path.canReach() && fish.getNavigation().moveTo(path, 1.0),
                "The leader's controlled route must be passable from " + test.relativeVec(fish.position())
                        + " to " + new BlockPos(x, y, z));
    }

    private static long compact(List<AbstractSchoolingMarineFish> fish) {
        return fish.stream().filter(member -> member.distanceToSqr(fish.get(0)) <= 4.5 * 4.5).count();
    }

    private static boolean fleeing(AbstractSchoolingMarineFish fish) {
        return fish.goalSelector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning).anyMatch(entry -> entry.getGoal() instanceof SchoolFleeGoal);
    }

    private static void move(AbstractSchoolingMarineFish fish, Vec3 point) {
        fish.getNavigation().stop();
        fish.moveTo(point.x, point.y, point.z, -90, 0);
        fish.setDeltaMovement(Vec3.ZERO);
    }

    private static Vec3 pos(GameTestHelper test, double x, double y, double z) {
        return test.absoluteVec(new Vec3(x, y, z));
    }

    private static Vec3 horizontal(Vec3 vector) {
        return new Vec3(vector.x, 0.0, vector.z);
    }

    private static void fillTank(GameTestHelper test) {
        // Catch falling gravel above the fixture. Leave the surface and the air gap at y=9 intact.
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 10, 1), new BlockPos(37, 10, 7))) {
            test.setBlock(pos, Blocks.GLASS);
        }
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(38, 8, 8))) {
            boolean solid = pos.getX() == 0 || pos.getX() == 38 || pos.getZ() == 0 || pos.getZ() == 8 || pos.getY() == 1;
            test.setBlock(pos, solid ? Blocks.STONE : Blocks.WATER);
        }
    }
}
