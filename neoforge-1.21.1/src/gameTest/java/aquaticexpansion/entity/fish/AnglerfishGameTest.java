package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.item.component.CustomData;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AnglerfishGameTest {
    @GameTest(template = "sea_platinum_test", batch = "anglerfish_registry")
    public static void anglerfishSpawnsOnlyInMidnightButKeepsManualSpawns(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.ANGLERFISH.get();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : biomes.holders().toList()) {
            var matching = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            test.assertTrue(biome.is(PelagicBiomes.MIDNIGHT_ZONE)
                            ? matching.size() == 1 && matching.get(0).getWeight().asInt() == 5
                                && matching.get(0).minCount == 1 && matching.get(0).maxCount == 1
                            : matching.isEmpty(),
                    "Unexpected anglerfish spawn list in " + biome.key().location());
        }
        BlockPos floor = new BlockPos(2, 1, 2);
        test.setBlock(floor, Blocks.STONE);
        var cell = test.absolutePos(floor.above());
        var egg = ModItems.ANGLERFISH_SPAWN_EGG.get();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "AnglerfishTest"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(egg));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(cell), Direction.UP, cell.below(), false);
        test.assertTrue(egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Anglerfish egg was rejected outside midnight");
        var zone = new AABB(cell).inflate(0.6);
        var fish = level.getEntitiesOfClass(Anglerfish.class, zone);
        test.assertTrue(fish.size() == 1 && fish.get(0).getMaxHealth() == 8
                        && fish.get(0).getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.25,
                "Egg or original attributes changed");
        fish.get(0).discard();
        test.setBlock(floor.above(), Blocks.WATER);
        var bucket = ModItems.ANGLERFISH_BUCKET.get();
        var stack = new ItemStack(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.putFloat("Health", 6));
        bucket.checkExtraContent(player, level, stack, cell);
        var fromBucket = level.getEntitiesOfClass(Anglerfish.class, zone);
        test.assertTrue(fromBucket.size() == 1 && fromBucket.get(0).fromBucket()
                        && fromBucket.get(0).getHealth() == 6, "Bucket failed to restore the anglerfish");
        fromBucket.get(0).discard();
        test.succeed();
    }

    @GameTest(template = "predator_waterway", batch = "anglerfish_hit", timeoutTicks = 150)
    public static void ambushWaitsThenBitesOnceAndRespectsCooldown(GameTestHelper test) {
        var tank = tank(test, 5);
        var fish = tank.predator();
        var prey = tank.prey();
        prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
        prey.setHealth(20);
        test.runAtTickTime(17, () -> {
            test.assertTrue(fish.motion() == Anglerfish.Motion.AMBUSH
                            && fish.position().distanceTo(tank.start()) < 0.75
                            && prey.getHealth() == 20, "Anglerfish chased prey beyond three blocks");
            move(prey, fish.position().add(3.0, 0, 0));
        });
        test.runAtTickTime(20, () -> test.assertTrue(fish.motion() == Anglerfish.Motion.SWALLOW
                        && prey.getHealth() == 20, "The lunge did not lead the bite"));
        test.runAtTickTime(29, () -> test.assertTrue(prey.getHealth() == 12
                        && fish.position().distanceTo(tank.start()) > 1.25
                        && fish.motion() == Anglerfish.Motion.RECOVER,
                "Expected one eight-point bite after a real lunge"));
        test.runAtTickTime(62, () -> {
            test.assertTrue(prey.getHealth() == 12 && fish.motion() != Anglerfish.Motion.SWALLOW,
                    "Anglerfish attacked during its cooldown");
            fish.discard();
            prey.discard();
            test.succeed();
        });
    }

    @GameTest(template = "predator_waterway", batch = "anglerfish_miss")
    public static void escapingPreyTakesNoDamage(GameTestHelper test) {
        var tank = tank(test, 5);
        var fish = tank.predator();
        var prey = tank.prey();
        test.runAtTickTime(15, () -> move(prey, fish.position().add(0, 3.7, 0)));
        test.runAtTickTime(20, () -> {
            test.assertTrue(fish.motion() == Anglerfish.Motion.AMBUSH && prey.getHealth() == 4,
                    "The attack threshold ignored vertical distance");
            move(prey, fish.position().add(2.5, 0, 0));
        });
        test.runAtTickTime(23, () -> {
            test.assertTrue(fish.motion() == Anglerfish.Motion.SWALLOW, "Miss fixture did not launch");
            move(prey, fish.position().add(0, 0, 4));
        });
        test.runAtTickTime(45, () -> {
            test.assertTrue(prey.isAlive() && prey.getHealth() == 4
                            && fish.motion() != Anglerfish.Motion.SWALLOW,
                    "Escaping prey was hurt or the lunge did not terminate");
            var upper = BlockPos.containing(fish.getX(), 1, fish.getZ());
            for (BlockPos pos : BlockPos.betweenClosed(upper.offset(-1, -1, -1), upper.offset(1, 1, 1))) {
                test.getLevel().setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            }
            prey.setNoGravity(true);
            move(prey, Vec3.atBottomCenterOf(upper));
        });
        test.runAtTickTime(60, () -> {
            test.assertTrue(prey.getY() >= 0 && prey.isAlive() && prey.getHealth() == 4
                            && fish.getY() < 0 && fish.motion() != Anglerfish.Motion.SWALLOW,
                    "Anglerfish followed the prey out of its layer");
            fish.discard();
            prey.discard();
            test.succeed();
        });
    }

    @GameTest(template = "predator_waterway", batch = "anglerfish_wall")
    public static void anglerfishDoesNotDashThroughAStoneWall(GameTestHelper test) {
        var tank = tank(test, 2);
        BlockPos wall = BlockPos.containing(tank.start()).east();
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(0, -2, -4), wall.offset(0, 4, 4))) {
            test.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        test.runAtTickTime(38, () -> {
            test.assertTrue(tank.prey().getHealth() == 4 && tank.predator().motion() != Anglerfish.Motion.SWALLOW,
                    "Anglerfish attacked prey through stone");
            tank.predator().discard();
            tank.prey().discard();
            test.succeed();
        });
    }

    @GameTest(template = "predator_waterway", batch = "anglerfish_loot")
    public static void ambushKillsAHealthyFlashlightFishAndKeepsTheDrop(GameTestHelper test) {
        var tank = tank(test, 2);
        test.runAtTickTime(28, () -> {
            test.assertTrue(tank.prey().isDeadOrDying(), "A normal flashlight fish survived the bite");
            var items = test.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(tank.start(), tank.start()).inflate(7),
                    item -> item.getItem().is(ModItems.FLASHLIGHT_FISH.get()));
            test.assertTrue(items.size() == 1 && items.get(0).getItem().getCount() == 1,
                    "Predation suppressed or duplicated the normal flashlight fish drop");
            items.forEach(ItemEntity::discard);
            tank.predator().discard();
            tank.prey().discard();
            test.succeed();
        });
    }

    private static Tank tank(GameTestHelper test, int preyOffset) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO));
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var lower = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        var upper = biomes.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> y < 0 ? lower : upper,
                level.getChunkSource().randomState().sampler());
        BlockPos base = chunk.getPos().getMiddleBlockPosition(-20);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-5, -2, -5), base.offset(6, 4, 5))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        var predator = ModEntityTypes.ANGLERFISH.get().create(level);
        var prey = ModEntityTypes.FLASHLIGHT_FISH.get().create(level);
        var start = Vec3.atBottomCenterOf(base);
        move(predator, start);
        move(prey, start.add(preyOffset, 0, 0));
        predator.setPersistenceRequired();
        prey.setPersistenceRequired();
        prey.setNoAi(true);
        test.assertTrue(SpawnPlacements.checkSpawnRules(predator.getType(), level, MobSpawnType.NATURAL, base, level.random),
                "Anglerfish cannot naturally spawn in the test tank");
        level.addFreshEntity(predator);
        level.addFreshEntity(prey);
        return new Tank(predator, prey, start);
    }

    private static void move(Entity entity, Vec3 to) {
        entity.setDeltaMovement(Vec3.ZERO);
        entity.moveTo(to.x, to.y, to.z, -90, 0);
    }

    private record Tank(Anglerfish predator, FlashlightFish prey, Vec3 start) {}
}
