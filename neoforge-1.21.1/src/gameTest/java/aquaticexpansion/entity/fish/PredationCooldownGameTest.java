package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.worldgen.PelagicBiomes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PredationCooldownGameTest {
    private static final String TANK = "predator_waterway";
    private static final String BATCH = "predation_cooldown";

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 1320)
    public static void grouperWaitsSixtySeconds(GameTestHelper test) {
        check(test, ModEntityTypes.GROUPER.get(), EntityType.COD, 90, 0.75, 1200);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 720)
    public static void giantGrouperWaitsThirtySeconds(GameTestHelper test) {
        check(test, ModEntityTypes.GIANT_GROUPER.get(), EntityType.TROPICAL_FISH, 120, 1.5, 600);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 720)
    public static void anglerfishWaitsThirtySeconds(GameTestHelper test) {
        check(test, ModEntityTypes.ANGLERFISH.get(), ModEntityTypes.FLASHLIGHT_FISH.get(), -20, 2, 600);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 920)
    public static void leopardSharkWaitsFortySeconds(GameTestHelper test) {
        check(test, ModEntityTypes.LEOPARD_SHARK.get(), EntityType.TROPICAL_FISH, 150, 1.25, 800);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 920)
    public static void sleeperSharkWaitsFortySeconds(GameTestHelper test) {
        check(test, ModEntityTypes.SLEEPER_SHARK.get(), ModEntityTypes.COELACANTH.get(), 180, 1.8, 800);
    }

    @GameTest(template = TANK, batch = BATCH, timeoutTicks = 920)
    public static void coelacanthWaitsFortySeconds(GameTestHelper test) {
        check(test, ModEntityTypes.COELACANTH.get(), ModEntityTypes.FLASHLIGHT_FISH.get(), 210, 1.25, 800);
    }

    private static void check(GameTestHelper test, EntityType<? extends Mob> hunterType,
                              EntityType<? extends Mob> food, int y, double distance, int ticks) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO));
        if (y < 0) {
            var midnight = level.registryAccess().registryOrThrow(Registries.BIOME)
                    .getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
            var upper = level.registryAccess().registryOrThrow(Registries.BIOME)
                    .getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
            chunk.fillBiomesFromNoise((x, by, z, sampler) -> by < 0 ? midnight : upper,
                    level.getChunkSource().randomState().sampler());
        }
        var base = chunk.getPos().getMiddleBlockPosition(y);
        for (var pos : BlockPos.betweenClosed(base.offset(-4, -2, -4), base.offset(5, 3, 4))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        var start = Vec3.atBottomCenterOf(base);
        var hunter = hunterType.create(level);
        hunter.moveTo(start.x, start.y, start.z, -90, 0);
        hunter.setPersistenceRequired();
        hunter.setNoGravity(true);
        if (hunter instanceof Grouper grouper) {
            var tag = new CompoundTag();
            tag.putInt("HuntCooldown", 0);
            grouper.loadFromBucketTag(tag);
        }
        int priority = hunter instanceof Grouper ? 2 : 1;
        var hunt = hunter.goalSelector.getAvailableGoals().stream().filter(g -> g.getPriority() == priority)
                .findFirst().orElseThrow().getGoal();
        hunter.goalSelector.removeAllGoals(goal -> goal != hunt);
        var prey = food.create(level);
        prey.moveTo(start.x + distance, start.y, start.z, -90, 0);
        prey.setHealth(1);
        prey.setNoAi(true);
        prey.setNoGravity(true);
        level.addFreshEntity(prey);
        level.addFreshEntity(hunter);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(prey.isDeadOrDying()
                        && prey.getLastHurtByMob() == hunter, "Expected a lethal bite by " + hunterType))
                .thenExecute(() -> {
                    long kill = level.getGameTime();
                    prey.discard();
                    var next = food.create(level);
                    next.setNoAi(true);
                    next.setNoGravity(true);
                    next.setPersistenceRequired();
                    next.moveTo(start.x + distance, start.y, start.z, -90, 0);
                    level.addFreshEntity(next);
                    // Let the original goal stop before probing the next hunt with a stationary target.
                    test.runAfterDelay(20, () -> {
                        hunter.setNoAi(true);
                        hunter.setDeltaMovement(Vec3.ZERO);
                        hunter.moveTo(start.x, start.y, start.z, -90, 0);
                    });
                    test.runAfterDelay(ticks - 2, () -> test.assertTrue(!hunt.canUse(),
                            "Early reacquisition by " + hunterType + " after " + (level.getGameTime() - kill)));
                    test.runAfterDelay(ticks + 1, () -> {
                        test.assertTrue(hunt.canUse(), "No new hunt by " + hunterType + " after "
                                + (level.getGameTime() - kill) + " ticks, wet=" + hunter.isInWater() + "/" + next.isInWater());
                        hunter.discard();
                        next.discard();
                        test.succeed();
                    });
                });
    }
}
