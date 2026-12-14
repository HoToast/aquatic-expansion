package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.animal.Salmon;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FishBreedingGameTest {
    private static final String TANK = "sea_urchin_contact";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TANK, batch = "feed_alarm")
    public static void singleFrightenedParentInterruptsCourtship(GameTestHelper test) {
        tank(test);
        var type = ModEntityTypes.MACKEREL.get();
        var first = test.spawn(type, 5, 5, 5);
        var second = test.spawn(type, 6, 5, 5);
        first.assignSchool(first.getUUID());
        second.assignSchool(second.getUUID());
        var player = player(test, 2);
        test.startSequence().thenIdle(2).thenExecute(() -> {
            first.interact(player, HAND);
            second.interact(player, HAND);
            var goal = first.aquaticExpansion$breeding();
            test.assertTrue(goal.canUse(), "Pair did not form");
            goal.start();
            for (int i = 0; i < 59; i++) goal.tick();
            var level = test.getLevel();
            SchoolThreats.get(level).alarm(second.schoolId(), player.position(), level.getGameTime(), 100);
            goal.tick();
            test.assertTrue(!goal.canContinueToUse() && age(first) == 0 && age(second) == 0
                    && test.getEntities(type, new BlockPos(6, 5, 5), 8).size() == 2,
                    "Other parent completed breeding during the alarm");
            goal.stop();
            first.discard();
            second.discard();
        }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "feed_mackerel", timeoutTicks = 240)
    public static void mackerelFamily(GameTestHelper test) {
        family(test, ModEntityTypes.MACKEREL.get());
    }

    @GameTest(template = TANK, batch = "feed_tuna", timeoutTicks = 240)
    public static void tunaFamily(GameTestHelper test) {
        family(test, ModEntityTypes.SKIPJACK_TUNA.get());
    }

    @GameTest(template = TANK, batch = "feed_salmon", timeoutTicks = 240)
    public static void originalSalmonFamily(GameTestHelper test) {
        family(test, EntityType.SALMON);
    }

    private static void tank(GameTestHelper test) {
        for (var p : BlockPos.betweenClosed(0, 2, 0, 13, 9, 11)) {
            boolean wall = p.getX() == 0 || p.getX() == 13 || p.getZ() == 0 || p.getZ() == 11;
            test.setBlock(p, p.getY() == 2 || p.getY() == 9 || wall ? Blocks.GLASS : Blocks.WATER);
        }
    }

    private static FakePlayer player(GameTestHelper test, int count) {
        var player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "fish_feeder"));
        player.setItemInHand(HAND, new ItemStack(ModItems.FISH_FOOD.get(), count));
        return player;
    }

    private static int age(PathfinderMob fish) {
        return fish.saveWithoutId(new CompoundTag()).getInt("Age");
    }

    private static <T extends PathfinderMob> void family(GameTestHelper test, EntityType<T> type) {
        tank(test);
        var level = test.getLevel();
        var left = test.spawn(type, 4, 5, 5);
        var right = test.spawn(type, 8, 5, 5);
        if (left instanceof Salmon salmon) {
            var old = salmon.saveWithoutId(new CompoundTag());
            old.remove("Age");
            old.remove("InLove");
            salmon.load(old);
            right.discard();
            right = type.spawn(level, new ItemStack(Items.SALMON_SPAWN_EGG), null,
                    test.absolutePos(new BlockPos(8, 5, 5)), MobSpawnType.SPAWN_EGG, false, false);
            test.assertTrue(right instanceof Salmon && !right.isBaby(), "Vanilla salmon egg must spawn an adult");
            ((Salmon) right).startFollowing(salmon);
        } else {
            ((AbstractSchoolingMarineFish) right).assignSchool(left.getUUID());
        }
        T second = right;
        var owner = player(test, 4);
        var other = player(test, 3);
        var center = new BlockPos(6, 5, 5);
        var area = new AABB(test.absolutePos(center)).inflate(8);
        var released = new PathfinderMob[2];
        test.startSequence().thenIdle(2).thenExecute(() -> {
            test.assertTrue(!left.isBaby() && !second.isBaby() && left.distanceToSqr(second) > 4, "Adult starting pair");
            left.interact(owner, HAND);
            left.interact(other, HAND);
            second.interact(owner, HAND);
            test.assertTrue(owner.getMainHandItem().getCount() == 2 && other.getMainHandItem().getCount() == 3,
                    "One serving per adult despite simultaneous feeding");
        }).thenWaitUntil(() -> {
            // A newborn's cached fluid state is initialized by its first entity tick.
            test.assertTrue(test.getEntities(type, center, 9).stream().anyMatch(f -> f.isBaby() && f.isInWater()),
                    "Fish did not swim together and breed: " + type + " gap=" + left.distanceTo(second));
        }).thenExecute(() -> {
            var family = test.getEntities(type, center, 9);
            test.assertTrue(family.size() == 3 && family.stream().filter(PathfinderMob::isBaby).count() == 1,
                    "Duplicate offspring");
            T young = family.stream().filter(PathfinderMob::isBaby).findFirst().orElseThrow();
            test.assertTrue(age(left) >= 5997 && age(left) <= 6000 && age(second) >= 5997 && age(second) <= 6000,
                    "Parent cooldown " + age(left) + "/" + age(second));
            test.assertTrue(second instanceof Salmon s ? s.isFollower()
                            : ((AbstractSchoolingMarineFish) second).schooling().leader() == left,
                    "Pairing lost the original school leader");
            test.assertTrue(age(young) <= -23997 && age(young) >= -24000 && young.getAgeScale() == 0.5F
                    && young.getBbWidth() == left.getBbWidth() * 0.5F && young.getBbHeight() == left.getBbHeight() * 0.5F,
                    "Wrong baby age or collision dimensions");
            int xp = level.getEntitiesOfClass(ExperienceOrb.class, area).stream().mapToInt(ExperienceOrb::getValue).sum();
            test.assertTrue(xp >= 1 && xp <= 7, "Missing breeding XP " + xp);
            left.interact(other, HAND);
            second.interact(other, HAND);
            test.assertTrue(other.getMainHandItem().getCount() == 3, "Cooldown accepted food");
            int before = age(young);
            young.interact(other, HAND);
            test.assertTrue(other.getMainHandItem().getCount() == 2 && age(young) == before + ((-before / 20) / 10) * 20
                    && young.isBaby() && young.saveWithoutId(new CompoundTag()).getInt("InLove") == 0,
                    "Growth only: " + before + " -> " + age(young) + " food=" + other.getMainHandItem().getCount());
            released[0] = roundTrip(test, left, new BlockPos(2, 4, 2));
            released[1] = roundTrip(test, young, new BlockPos(10, 4, 2));
            released[0].interact(other, HAND);
            test.assertTrue(other.getMainHandItem().getCount() == 2, "Bucket reset breeding cooldown");
            for (var fish : released) {
                var tag = fish.saveWithoutId(new CompoundTag());
                tag.putInt("Age", fish.isBaby() ? -4 : 4);
                fish.readAdditionalSaveData(tag);
            }
        }).thenIdle(8).thenExecute(() -> {
            test.assertTrue(!released[1].isBaby() && released[1].getBbWidth() == second.getBbWidth()
                    && age(released[1]) == 0 && age(released[0]) == 0, "Growth or cooldown never completed");
            released[0].interact(other, HAND);
            test.assertTrue(other.getMainHandItem().getCount() == 1, "Adult cannot breed again");
            for (var mob : test.getEntities(type, center, 9)) mob.discard();
            level.getEntitiesOfClass(ExperienceOrb.class, area).forEach(ExperienceOrb::discard);
        }).thenSucceed();
    }

    private static PathfinderMob roundTrip(GameTestHelper test, PathfinderMob fish, BlockPos at) {
        var type = fish.getType();
        int age = age(fish);
        fish.setCustomName(Component.literal("Reef"));
        var copy = type.create(test.getLevel());
        copy.load(fish.saveWithoutId(new CompoundTag()));
        test.assertTrue(copy instanceof PathfinderMob mob && age(mob) == age && mob.isBaby() == fish.isBaby(),
                "Entity NBT lost age");
        var catcher = player(test, 1);
        catcher.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(fish.interact(catcher, HAND).consumesAction() && fish.isRemoved(), "Pickup failed");
        var bucket = ItemStack.parseOptional(test.getLevel().registryAccess(), (CompoundTag) catcher.getMainHandItem().save(test.getLevel().registryAccess()));
        var p = test.absolutePos(at);
        ((MobBucketItem) bucket.getItem()).checkExtraContent(catcher, test.getLevel(), bucket, p);
        var list = test.getLevel().getEntitiesOfClass(PathfinderMob.class, new AABB(p),
                f -> f.getType() == type && f instanceof Bucketable b && b.fromBucket());
        test.assertTrue(list.size() == 1 && age(list.get(0)) == age && list.get(0).isBaby() == (age < 0)
                && list.get(0).getName().getString().equals("Reef"), "Bucket lost age, cooldown or identity");
        return list.get(0);
    }

    @GameTest(template = TANK, batch = "feed_exclusions", timeoutTicks = 150)
    public static void cannotCrossBreedOrFeedUnrelatedFish(GameTestHelper test) {
        tank(test);
        var owner = player(test, 10);
        var fish = List.of(test.spawn(EntityType.SALMON, 5, 4, 5),
                test.spawn(ModEntityTypes.MACKEREL.get(), 6, 4, 5),
                test.spawn(ModEntityTypes.SKIPJACK_TUNA.get(), 7, 4, 5),
                test.spawn(ModEntityTypes.SEA_BREAM.get(), 8, 4, 5));
        var unrelated = List.of(test.spawn(EntityType.COD, 4, 4, 4), test.spawn(EntityType.TROPICAL_FISH, 7, 4, 4),
                test.spawn(EntityType.PUFFERFISH, 9, 4, 4), test.spawn(ModEntityTypes.HAIRTAIL.get(), 5, 5, 4));
        test.runAtTickTime(3, () -> {
            unrelated.forEach(f -> { f.interact(owner, HAND); f.discard(); });
            test.assertTrue(owner.getMainHandItem().getCount() == 10, "Unexpected species accepted food");
            fish.forEach(f -> f.interact(owner, HAND));
            test.assertTrue(owner.getMainHandItem().getCount() == 6, "Eligible fish rejected food");
        });
        test.runAtTickTime(100, () -> {
            for (var f : fish) {
                test.assertTrue(f.saveWithoutId(new CompoundTag()).getInt("InLove") > 0 && age(f) == 0,
                        "Mixed species bred: " + f);
                f.discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "feed_dry", timeoutTicks = 140)
    public static void drainedTankInterruptsAllThreePairs(GameTestHelper test) {
        tank(test);
        var feeder = player(test, 6);
        var pairs = List.of(test.spawn(EntityType.SALMON, 3, 5, 4), test.spawn(EntityType.SALMON, 4, 5, 4),
                test.spawn(ModEntityTypes.MACKEREL.get(), 6, 5, 4), test.spawn(ModEntityTypes.MACKEREL.get(), 7, 5, 4),
                test.spawn(ModEntityTypes.SKIPJACK_TUNA.get(), 9, 5, 4), test.spawn(ModEntityTypes.SKIPJACK_TUNA.get(), 10, 5, 4));
        test.runAtTickTime(3, () -> {
            pairs.forEach(fish -> fish.interact(feeder, HAND));
            test.assertTrue(feeder.getMainHandItem().isEmpty(), "Could not feed all three pairs");
        });
        test.runAtTickTime(30, () -> {
            for (var p : BlockPos.betweenClosed(1, 3, 1, 12, 8, 10)) test.setBlock(p, Blocks.AIR);
        });
        test.runAtTickTime(100, () -> {
            for (var fish : pairs) {
                test.assertTrue(fish.isAlive() && !fish.isInWater() && age(fish) == 0
                        && fish.saveWithoutId(new CompoundTag()).getInt("InLove") > 0, "Stranded pair bred");
                fish.discard();
            }
            test.succeed();
        });
    }
}
