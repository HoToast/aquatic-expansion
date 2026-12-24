package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HumpheadWrasseGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK)
    public static void wrasseSpawnsInWarmAndLukewarmOceansAndDropsNothing(GameTestHelper test) {
        fillTank(test);
        var level = test.getLevel();
        var type = ModEntityTypes.HUMPHEAD_WRASSE.get();
        var fish = type.create(level);
        test.assertTrue(fish.getMaxHealth() == 26 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.4
                && type.getCategory() == MobCategory.WATER_AMBIENT, "Incorrect wrasse attributes");
        for (var biome : level.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
            var entries = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            if (biome.is(Biomes.WARM_OCEAN) || biome.is(Biomes.LUKEWARM_OCEAN)
                    || biome.is(Biomes.DEEP_LUKEWARM_OCEAN)) {
                test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == 1
                        && entries.get(0).minCount == 1 && entries.get(0).maxCount == 1,
                        "Incorrect wrasse spawn in " + biome.key().location());
            } else {
                test.assertTrue(entries.isEmpty(), "Unexpected wrasse spawn in " + biome.key().location());
            }
        }
        BlockPos pos = test.absolutePos(new BlockPos(5, 4, 4));
        test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                "A submerged position should be spawnable");
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                "A blocked position should not be spawnable");

        fish.moveTo(Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(fish);
        test.assertTrue(fish.hurt(level.damageSources().generic(), 40) && fish.isDeadOrDying(), "Expected lethal hit");
        test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(),
                "Wrasse should not drop items");
        fish.discard();
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 1330)
    public static void wrasseApproachesUrchinAndBitesOnceWithNormalLoot(GameTestHelper test) {
        fillTank(test);
        var level = test.getLevel();
        var fish = spawnWrasse(test);
        var cod = test.spawnWithNoFreeWill(EntityType.COD, 4.9F, 4, 4.5F);
        cod.setNoGravity(true);
        var prey = test.spawnWithNoFreeWill(ModEntityTypes.SEA_URCHIN.get(), 9.5F, 4, 4.5F);
        prey.setNoGravity(true);
        var next = ModEntityTypes.SEA_URCHIN.get().create(level);
        next.setPersistenceRequired();
        next.setNoAi(true);
        next.setNoGravity(true);
        Goal hunt = goal(fish, 1);
        test.runAtTickTime(2, () -> test.assertTrue(!hunt.canUse(), "Expected existing initial search delay"));
        test.runAtTickTime(102, () -> {
            prey.setPos(fish.position().add(5, 0, 0));
            test.assertTrue(hunt.canUse(), "Expected an accessible urchin");
            hunt.start();
            test.assertTrue(fish.getTarget() == prey && !fish.getNavigation().isDone(),
                    "Wrasse should approach the urchin and ignore the closer cod");
        });
        test.runAtTickTime(103, () -> {
            prey.setPos(fish.position().add(1.4, 0, 0));
            hunt.tick();
            test.assertTrue(prey.isAlive() && prey.getHealth() == 4, "The opening animation must precede damage");
        });
        test.runAtTickTime(107, () -> {
            prey.setPos(fish.position().add(1.4, 0, 0));
            hunt.tick();
            test.assertTrue(prey.isAlive(), "The hit should not land before the fifth tick");
        });
        test.runAtTickTime(108, () -> {
            prey.setPos(fish.position().add(1.4, 0, 0));
            hunt.tick();
            test.assertTrue(prey.isDeadOrDying() && !hunt.canContinueToUse(), "One bite must kill a full-health urchin");
            var drops = level.getEntitiesOfClass(ItemEntity.class, prey.getBoundingBox().inflate(1));
            test.assertTrue(drops.stream().filter(drop -> drop.getItem().is(ModItems.RAW_SEA_URCHIN.get()))
                    .mapToInt(drop -> drop.getItem().getCount()).sum() == 1, "Predation must preserve urchin loot");
            drops.forEach(ItemEntity::discard);
        });
        test.runAtTickTime(109, () -> {
            hunt.stop();
            test.assertTrue(fish.getTarget() == null && fish.motion() == HumpheadWrasse.Motion.SWIM,
                    "Wrasse should free its target and resume swimming");
            next.setPos(fish.position().add(1.4, 0, 0));
            level.addFreshEntity(next);
        });
        test.runAtTickTime(1307, () -> test.assertTrue(!hunt.canUse(), "Cooldown must still block hunting at 1199 ticks"));
        test.runAtTickTime(1308, () -> {
            next.setPos(fish.position().add(1.4, 0, 0));
            test.assertTrue(hunt.canUse(), "Cooldown must end at 1200 ticks; wrasse water=" + fish.isInWater() + " prey water=" + next.isInWater()
                    + " prey removal=" + next.getRemovalReason() + " prey alive=" + next.isAlive() + " target=" + fish.getTarget());
            hunt.start();
            test.assertTrue(fish.getTarget() == next, "Wrasse should acquire a new urchin once cooled down");
            hunt.stop();
            fish.discard();
            prey.discard();
            next.discard();
            cod.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 130)
    public static void wrasseIgnoresOnlyItsPreysContactSpinesAndFleesFromHits(GameTestHelper test) {
        fillTank(test);
        var level = test.getLevel();
        var fish = spawnWrasse(test);
        var target = test.spawnWithNoFreeWill(ModEntityTypes.SEA_URCHIN.get(), 6.5F, 4, 4.5F);
        var other = test.spawnWithNoFreeWill(ModEntityTypes.SEA_URCHIN.get(), 10.5F, 4, 4.5F);
        target.setNoGravity(true);
        other.setNoGravity(true);
        Goal hunt = goal(fish, 1);
        Goal flee = goal(fish, 0);
        test.runAtTickTime(2, () -> hunt.canUse());
        test.runAtTickTime(102, () -> {
            target.setPos(fish.position().add(1.4, 0, 0));
            test.assertTrue(hunt.canUse(), "Expected a valid prey target");
            hunt.start();
            test.assertTrue(fish.getTarget() == target, "Fixture should select the nearest urchin");
            target.setPos(fish.position());
            target.aiStep();
            test.assertTrue(fish.getHealth() == 26, "Contact from the current prey should be exempt");
            other.setPos(fish.position());
            other.aiStep();
            test.assertTrue(fish.getHealth() == 25, "Contact from a different urchin should still do damage");
            var attacker = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            attacker.setPos(fish.position().add(-1.4, 0, 0));
            fish.invulnerableTime = 0;
            test.assertTrue(fish.hurt(level.damageSources().playerAttack(attacker), 2) && fish.getHealth() == 23
                    && fish.getTarget() == null && !hunt.canContinueToUse() && flee.canUse(),
                    "Player hits must clear the prey and trigger escape");
            hunt.stop();
            flee.start();
            test.assertTrue(fish.motion() == HumpheadWrasse.Motion.FLEE, "Expected escape animation state");
            flee.stop();
            fish.invulnerableTime = 0;
            target.setPos(fish.position());
            target.aiStep();
            test.assertTrue(fish.getHealth() == 22, "Contact from former prey should be damaging again");
            fish.discard();
            target.discard();
            other.discard();
            attacker.discard();
            test.succeed();
        });
    }

    private static HumpheadWrasse spawnWrasse(GameTestHelper test) {
        var fish = test.spawn(ModEntityTypes.HUMPHEAD_WRASSE.get(), 3.5F, 4, 4.5F);
        fish.setNoAi(true);
        fish.setNoGravity(true);
        return fish;
    }

    private static Goal goal(HumpheadWrasse fish, int priority) {
        return fish.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == priority)
                .findFirst().orElseThrow().getGoal();
    }

    private static void fillTank(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(22, 7, 7))) {
            test.setBlock(pos, Blocks.WATER);
        }
    }
}
