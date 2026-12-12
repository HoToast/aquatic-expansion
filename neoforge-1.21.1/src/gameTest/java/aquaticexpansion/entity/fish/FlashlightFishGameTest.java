package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FlashlightFishGameTest {
    @GameTest(template = "sea_platinum_test", batch = "flashlight_items")
    public static void flashlightFishSpawnDataAndWholeFishDrop(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.FLASHLIGHT_FISH.get();
        var fish = type.create(level);
        test.assertTrue(fish.getMaxHealth() == 4 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.55
                        && fish.getMaxSpawnClusterSize() == 8, "Incorrect flashlight fish attributes");
        fish.getAttribute(Attributes.MAX_HEALTH).setBaseValue(8);
        fish.setHealth(6);
        var previous = fish.saveWithoutId(new CompoundTag());
        fish.load(previous);
        test.assertTrue(fish.getMaxHealth() == 4 && fish.getHealth() == 4, "Old flashlight fish retained 8 HP");
        for (var biome : level.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
            var entries = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            if (biome.is(PelagicBiomes.MIDNIGHT_ZONE)) {
                test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == 30
                                && entries.get(0).minCount == 6 && entries.get(0).maxCount == 8,
                        "Incorrect midnight spawn entry");
            } else {
                test.assertTrue(entries.isEmpty(), "Flashlight fish registered outside midnight");
            }
        }
        var ingredient = ModItems.FLASHLIGHT_FISH.get().getDefaultInstance();
        var fishMeat = TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "fish_meat_breeding"));
        test.assertTrue(!ingredient.has(DataComponents.FOOD) && !ingredient.is(fishMeat), "Whole fish must not count as food");
        for (var recipe : level.getRecipeManager().getRecipes()) {
            if (recipe.value() instanceof AbstractCookingRecipe cooking) {
                test.assertTrue(cooking.getIngredients().stream().noneMatch(input -> input.test(ingredient)),
                        "Whole fish matched a cooking recipe: " + recipe.id());
            }
        }
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                .create(LootContextParamSets.ENTITY);
        var loot = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable()).getRandomItems(params);
        test.assertTrue(loot.size() == 1 && loot.get(0).is(ingredient.getItem()) && loot.get(0).getCount() == 1,
                "Death must drop a single whole flashlight fish");
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "flashlight_items")
    public static void flashlightEggAndBucketWorkOutsideMidnight(GameTestHelper test) {
        var type = ModEntityTypes.FLASHLIGHT_FISH.get();
        var level = test.getLevel();
        var base = new BlockPos(2, 1, 2);
        test.setBlock(base, Blocks.STONE);
        var cell = test.absolutePos(base.above());
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "FlashlightTest"));
        var egg = ModItems.FLASHLIGHT_FISH_SPAWN_EGG.get();
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(cell), Direction.UP, cell.below(), false);
        player.setItemInHand(InteractionHand.MAIN_HAND, egg.getDefaultInstance());
        test.assertTrue(egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "The egg did not spawn the fish outside midnight");
        var zone = new AABB(cell).inflate(0.4);
        var fish = level.getEntitiesOfClass(FlashlightFish.class, zone);
        test.assertTrue(fish.size() == 1 && fish.get(0).getType() == type, "An egg should create one flashlight fish");
        test.setBlock(base.above(), Blocks.WATER);
        fish.get(0).setHealth(3);
        fish.get(0).setPersistenceRequired();
        fish.get(0).setNoAi(true);
        fish.get(0).setNoGravity(true);
        test.runAtTickTime(3, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(fish.get(0).interact(player, InteractionHand.MAIN_HAND).consumesAction(),
                    "Could not capture the flashlight fish, alive=" + fish.get(0).isAlive() + " removal=" + fish.get(0).getRemovalReason() + " hp=" + fish.get(0).getHealth());
            var bucketStack = player.getItemInHand(InteractionHand.MAIN_HAND);
            var bucket = ModItems.FLASHLIGHT_FISH_BUCKET.get();
            test.assertTrue(bucketStack.is(bucket) && fish.get(0).isRemoved(), "Capture did not produce the fish bucket");
            test.setBlock(base.above(), Blocks.AIR);
            test.assertTrue(bucket.emptyContents(player, level, cell, null, bucketStack), "Bucket failed to place its water");
            bucket.checkExtraContent(player, level, bucketStack, cell);
            var released = level.getEntitiesOfClass(FlashlightFish.class, zone);
            test.assertTrue(released.size() == 1 && released.get(0).fromBucket() && released.get(0).schooling() != null
                            && released.get(0).getHealth() == 3,
                    "The bucket did not release one fish with its health and schooling capability");
            BlockPos otherCell = test.absolutePos(base.above().east());
            var secondBucket = new ItemStack(bucket);
            test.assertTrue(bucket.emptyContents(player, level, otherCell, null, secondBucket), "Second bucket could not place water");
            bucket.checkExtraContent(player, level, secondBucket, otherCell);
            test.runAfterDelay(8, () -> {
                var nearby = level.getEntitiesOfClass(FlashlightFish.class, zone.inflate(2));
                test.assertTrue(nearby.size() == 2 && nearby.get(0).schoolId().equals(nearby.get(1).schoolId()),
                        "Two bucket-released flashlight fish did not form a school");
                nearby.forEach(FlashlightFish::discard);
                test.succeed();
            });
        });
    }

    @GameTest(template = "predator_waterway", batch = "flashlight_predation")
    public static void sailfishAndBarracudaBiteFlashlightFishButMakoIgnoresIt(GameTestHelper test) {
        // Keep this positive-control tank in upper water regardless of the batch's template elevation.
        int offset = 24 - test.absolutePos(BlockPos.ZERO).getY();
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, offset + 1, 0), new BlockPos(12, offset + 7, 8))) {
            boolean wall = pos.getX() == 0 || pos.getX() == 12 || pos.getY() == offset + 1 || pos.getY() == offset + 7
                    || pos.getZ() == 0 || pos.getZ() == 8;
            test.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
        int swimY = offset + 4;
        var prey = test.spawnWithNoFreeWill(ModEntityTypes.FLASHLIGHT_FISH.get(), 6.9F, swimY, 4.5F);
        var sailfish = test.spawn(ModEntityTypes.SAILFISH.get(), 6, swimY, 4);
        sailfish.setNoAi(true);
        test.runAtTickTime(4, () -> {
            test.assertTrue(prey.isInWater(), "The flashlight fish must be inside the test tank");
            var sailHunt = goal(sailfish, "PredationGoal");
            setClock(sailHunt, "nextSearchTick", test.getLevel().getGameTime());
            sailfish.getRandom().setSeed(successfulRollSeed());
            test.assertTrue(sailHunt.canUse(), "The sailfish refused its flashlight fish prey");
            testBite(test, sailfish, sailHunt, prey);
            sailfish.discard();
            prey.discard();
            testBarracudaHunt(test, swimY);
        });
    }

    private static void testBarracudaHunt(GameTestHelper test, int y) {
        var prey = test.spawnWithNoFreeWill(ModEntityTypes.FLASHLIGHT_FISH.get(), 6.9F, y, 4.5F);
        var barracuda = test.spawn(ModEntityTypes.BARRACUDA.get(), 6, y, 4);
        barracuda.setNoAi(true);
        test.runAfterDelay(4, () -> {
            test.assertTrue(prey.isInWater(), "The replacement prey must be inside the test tank");
            var hunt = goal(barracuda, "AttackGoal");
            prepareBarracudaHunt(test, hunt);
            testBite(test, barracuda, hunt, prey);
            barracuda.discard();
            prey.discard();
            testMakoIgnoresFlashlightFish(test, y);
        });
    }

    private static void testMakoIgnoresFlashlightFish(GameTestHelper test, int y) {
        var prey = test.spawnWithNoFreeWill(ModEntityTypes.FLASHLIGHT_FISH.get(), 6.9F, y, 4.5F);
        var cod = test.spawnWithNoFreeWill(EntityType.COD, 7.8F, y, 4.5F);
        var mako = test.spawn(ModEntityTypes.SHORTFIN_MAKO_SHARK.get(), 6, y, 4);
        mako.setNoAi(true);
        test.runAfterDelay(4, () -> {
            test.assertTrue(prey.isInWater() && cod.isInWater()
                            && mako.distanceToSqr(prey) < mako.distanceToSqr(cod)
                            && mako.getSensing().hasLineOfSight(prey),
                    "The flashlight fish must be closer than the control cod and visible to the mako");
            var hunt = goal(mako, "PredationGoal");
            test.assertTrue(readyToHunt(test, mako, hunt), "The mako refused the control cod");
            hunt.start();
            test.assertTrue(mako.getTarget() == cod, "The mako selected an unexpected target instead of the cod");
            hunt.stop();
            prey.discard();
            cod.discard();
            mako.discard();
            test.succeed();
        });
    }

    private static boolean readyToHunt(GameTestHelper test, Mob fish, Goal hunt) {
        setClock(hunt, "nextSearchTick", test.getLevel().getGameTime());
        fish.getRandom().setSeed(successfulRollSeed());
        return hunt.canUse();
    }

    private static void testBite(GameTestHelper test, Mob predator, Goal goal, FlashlightFish prey) {
        float before = prey.getHealth();
        goal.start();
        goal.tick();
        test.assertTrue(predator.getTarget() == prey && prey.getHealth() < before,
                "The predator did not land a normal bite: " + predator.getType());
        goal.stop();
    }

    private static void prepareBarracudaHunt(GameTestHelper test, Goal goal) {
        try {
            var finder = java.util.Arrays.stream(goal.getClass().getDeclaredMethods())
                    .filter(method -> method.getName().equals("findAttack")).findFirst().orElseThrow();
            finder.setAccessible(true);
            var hunt = java.util.Arrays.stream(finder.getParameterTypes()[0].getEnumConstants())
                    .filter(kind -> kind.toString().equals("HUNT")).findFirst().orElseThrow();
            var found = finder.invoke(goal, hunt);
            test.assertTrue(found != null, "Barracuda's ordinary hunt could not select the flashlight fish");
            var attack = goal.getClass().getDeclaredField("attack");
            attack.setAccessible(true);
            attack.set(goal, found);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not prepare the test barracuda hunt", exception);
        }
    }

    private static long successfulRollSeed() {
        long seed = 0;
        while (RandomSource.create(seed).nextFloat() >= 0.03F) {
            seed++;
        }
        return seed;
    }

    private static Goal goal(Mob mob, String name) {
        return mob.goalSelector.getAvailableGoals().stream().map(entry -> entry.getGoal())
                .filter(goal -> goal.getClass().getSimpleName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing " + name + " on " + mob.getType()));
    }

    private static void setClock(Goal goal, String field, long value) {
        try {
            var clock = goal.getClass().getDeclaredField(field);
            clock.setAccessible(true);
            clock.setLong(goal, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not set test hunt clock " + field, exception);
        }
    }

    @GameTest(template = "predator_waterway", batch = "flashlight_migration", timeoutTicks = 1740)
    public static void flashlightSchoolAscendsAtNightAndReturnsAtDawn(GameTestHelper test) {
        var level = test.getLevel();
        long originalTime = level.getDayTime();
        BlockPos anchor = test.absolutePos(BlockPos.ZERO).atY(0);
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var pelagic = biomes.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        var midnight = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        int width = 22;
        for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(0, -29, 0), anchor.offset(width, 47, 8))) {
            boolean wall = pos.getX() == anchor.getX() || pos.getX() == anchor.getX() + width
                    || pos.getZ() == anchor.getZ() || pos.getZ() == anchor.getZ() + 8 || pos.getY() == -29;
            level.setBlock(pos, (wall ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
        }
        for (int x = anchor.getX() >> 4; x <= (anchor.getX() + width) >> 4; x++) {
            for (int z = anchor.getZ() >> 4; z <= (anchor.getZ() + 8) >> 4; z++) {
                level.getChunk(x, z).fillBiomesFromNoise((qx, qy, qz, sampler) -> qy >= 0 ? pelagic : midnight,
                        level.getChunkSource().randomState().sampler());
            }
        }
        level.setDayTime(6000);
        var type = ModEntityTypes.FLASHLIGHT_FISH.get();
        var pack = new ArrayList<FlashlightFish>();
        SpawnGroupData school = null;
        for (int i = 0; i < 8; i++) {
            var fish = type.create(level);
            var cell = anchor.offset(7 + i / 3, -19, 3 + i % 3);
            fish.moveTo(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, 0, 0);
            fish.setPersistenceRequired();
            school = fish.finalizeSpawn(level, level.getCurrentDifficultyAt(cell), MobSpawnType.NATURAL, school);
            level.addFreshEntity(fish);
            pack.add(fish);
        }
        var leader = pack.get(0);
        var origin = leader.blockPosition();
        test.assertTrue(FlashlightFish.checkSpawnRules(type, level, MobSpawnType.NATURAL, origin, level.random)
                        && !FlashlightFish.checkSpawnRules(type, level, MobSpawnType.NATURAL, origin.atY(12), level.random),
                "Spawn placement did not distinguish midnight from upper water");
        test.runAtTickTime(50, () -> {
            test.assertTrue(pack.stream().allMatch(fish -> fish.schoolId().equals(leader.schoolId())
                    && fish.getY() < -8), "The daytime group did not remain in midnight");
            level.setDayTime(13000);
        });
        var nightArrival = new SchoolArrival();
        var dawnArrival = new SchoolArrival();
        for (int tick = 780; tick < 840; tick++) {
            test.runAtTickTime(tick, () -> nightArrival.observe(leader.getY() >= 34
                    && pack.stream().filter(fish -> fish.getY() >= 28 && fish.distanceTo(leader) <= 6).count() >= 7));
        }
        for (int tick = 1650; tick < 1710; tick++) {
            test.runAtTickTime(tick, () -> dawnArrival.observe(leader.getY() <= -14
                    && pack.stream().filter(fish -> fish.getY() <= -8 && fish.distanceTo(leader) <= 6).count() >= 7));
        }
        test.runAtTickTime(840, () -> {
            logDepth("night", pack);
            test.assertTrue(nightArrival.longest >= 5, "The school did not ascend together for five consecutive ticks");
            level.setDayTime(23000);
        });
        test.runAtTickTime(1710, () -> {
            logDepth("dawn", pack);
            test.assertTrue(dawnArrival.longest >= 5, "The school did not descend together for five consecutive ticks");
            pack.forEach(FlashlightFish::discard);
            level.setDayTime(originalTime);
            test.succeed();
        });

        test.assertTrue(inDiet("sailfish_prey") && inDiet("barracuda_prey") && !inDiet("shortfin_mako_shark_prey"),
                "Flashlight fish was assigned to the wrong predators");
        var sailfish = ModEntityTypes.SAILFISH.get().create(level);
        var barracuda = ModEntityTypes.BARRACUDA.get().create(level);
        test.assertTrue(PelagicDepth.unsafeTarget(sailfish, leader) && PelagicDepth.unsafeTarget(barracuda, leader),
                "A predator can target flashlight fish in midnight");
        var below = origin.atY(-1);
        var dip = new Path(List.of(new Node(below.getX(), below.getY(), below.getZ())), origin.atY(3), true);
        test.assertTrue(!PelagicDepth.allowsPursuitPath(leader, dip), "A pursuing path can dip through midnight");
    }

    private static final class SchoolArrival {
        private int consecutive;
        private int longest;

        void observe(boolean arrived) {
            consecutive = arrived ? consecutive + 1 : 0;
            longest = Math.max(longest, consecutive);
        }
    }

    private static boolean inDiet(String id) {
        return ModEntityTypes.FLASHLIGHT_FISH.get().is(TagKey.create(Registries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, id)));
    }

    private static void logDepth(String phase, List<FlashlightFish> pack) {
        LogUtils.getLogger().info("Flashlight fish {} depths {}", phase,
                pack.stream().map(FlashlightFish::getY).toList());
    }
}
