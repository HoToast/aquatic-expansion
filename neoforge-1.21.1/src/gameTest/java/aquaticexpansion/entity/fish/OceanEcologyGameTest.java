package aquaticexpansion.entity.fish;

import net.minecraft.world.item.component.CustomData;

import net.minecraft.core.component.DataComponents;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OceanEcologyGameTest {
    private static final String TANK = "sea_urchin_contact";

    @GameTest(template = TANK)
    public static void nativeCodBucketKeepsItsFishAndAddsOneDepthGoal(GameTestHelper test) {
        var level = test.getLevel();
        var relative = new BlockPos(4, 3, 4);
        var pos = test.absolutePos(relative);
        test.setBlock(relative, Blocks.AIR);
        var bucket = (MobBucketItem) Items.COD_BUCKET;
        var stack = new ItemStack(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.putFloat("Health", 2));
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        test.assertTrue(bucket.emptyContents(player, level, pos, null, stack), "Cod bucket failed to place water");
        bucket.checkExtraContent(player, level, stack, pos);
        var released = level.getEntitiesOfClass(Cod.class, new AABB(pos).inflate(1), Cod::fromBucket);
        test.assertTrue(released.size() == 1 && released.get(0).getHealth() == 2, "Bucket did not restore vanilla cod");
        var cod = released.get(0);
        PelagicDepth.onJoin(new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(cod, level));
        test.assertTrue(cod.goalSelector.getAvailableGoals().stream()
                .filter(g -> g.getGoal() instanceof PelagicReturnGoal).count() == 1, "Duplicate depth goal on rejoin");
        var salmon = test.spawn(EntityType.SALMON, 6, 3, 4);
        test.assertTrue(salmon.goalSelector.getAvailableGoals().stream()
                .noneMatch(g -> g.getGoal() instanceof PelagicReturnGoal), "Depth goal attached to salmon");
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void oceanSpawnWeightsAndPackSizesMatchV12(GameTestHelper test) {
        var order = List.of(Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN,
                Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.COLD_OCEAN, Biomes.DEEP_COLD_OCEAN,
                Biomes.FROZEN_OCEAN, Biomes.DEEP_FROZEN_OCEAN, Biomes.MANGROVE_SWAMP);
        var rows = List.of(
                new SpawnRow(ModEntityTypes.SEA_BREAM.get(), 3, 5, 3, 6, 6, 8, 8, 3, 3, 0, 0, 4),
                new SpawnRow(ModEntityTypes.MARINE_ANGELFISH.get(), 1, 3, 9, 9, 6, 0, 0, 0, 0, 0, 0, 3),
                new SpawnRow(ModEntityTypes.GROUPER.get(), 1, 3, 3, 5, 6, 0, 0, 0, 0, 0, 0, 3),
                new SpawnRow(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 1, 1, 3, 3, 1, 0, 0, 0, 0, 0, 0, 0),
                new SpawnRow(ModEntityTypes.TIGER_SHARK.get(), 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0),
                new SpawnRow(ModEntityTypes.SHORTFIN_MAKO_SHARK.get(), 1, 1, 0, 0, 1, 0, 1, 0, 1, 0, 0, 0),
                new SpawnRow(ModEntityTypes.BARRACUDA.get(), 1, 1, 3, 2, 2, 0, 0, 0, 0, 0, 0, 0),
                new SpawnRow(ModEntityTypes.MACKEREL.get(), 4, 8, 0, 10, 10, 22, 17, 22, 17, 0, 0, 0),
                new SpawnRow(ModEntityTypes.SKIPJACK_TUNA.get(), 4, 6, 0, 5, 10, 12, 18, 8, 12, 2, 4, 0),
                new SpawnRow(ModEntityTypes.SAILFISH.get(), 1, 2, 0, 1, 2, 3, 5, 2, 4, 0, 0, 0),
                new SpawnRow(ModEntityTypes.TUNA.get(), 1, 2, 0, 1, 2, 1, 2, 1, 2, 0, 0, 0),
                new SpawnRow(ModEntityTypes.ANTARCTIC_TOOTHFISH.get(), 1, 2, 0, 0, 0, 0, 0, 0, 0, 4, 6, 0),
                new SpawnRow(ModEntityTypes.KING_CRAB.get(), 1, 2, 0, 0, 0, 0, 0, 2, 4, 8, 8, 0),
                new SpawnRow(ModEntityTypes.SEA_URCHIN.get(), 4, 8, 12, 12, 12, 12, 12, 12, 12, 0, 0, 0),
                new SpawnRow(ModEntityTypes.CUTTLEFISH.get(), 1, 2, 6, 6, 4, 4, 2, 2, 2, 0, 0, 2),
                new SpawnRow(ModEntityTypes.LIONFISH.get(), 1, 1, 3, 2, 0, 0, 0, 0, 0, 0, 0, 1),
                new SpawnRow(EntityType.PUFFERFISH, 1, 3, 7, 6, 6, 0, 0, 0, 0, 0, 0, 0));
        var vanillaFish = List.of(EntityType.COD, EntityType.SALMON, EntityType.PUFFERFISH, EntityType.TROPICAL_FISH,
                EntityType.GLOW_SQUID, EntityType.DOLPHIN);
        // Only the position-specific Forge pool may spawn hairtail. Fishing reads the regional weight directly.
        var excludedFromStaticOceanPools = List.of(ModEntityTypes.HAIRTAIL.get(), ModEntityTypes.ANGLERFISH.get());
        test.assertTrue(ModEntityTypes.GROUPER.get().getCategory() == MobCategory.WATER_AMBIENT,
                "Grouper left the water ambient category");
        var registry = test.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var holder : registry.holders().toList()) {
            int column = order.indexOf(holder.key());
            var biome = holder.value();
            if (holder.key().location().getNamespace().equals("minecraft") && holder.is(BiomeTags.IS_OCEAN)) {
                for (var type : excludedFromStaticOceanPools) {
                    var spawns = biome.getMobSettings().getMobs(type.getCategory()).unwrap();
                    test.assertTrue(spawns.stream().noneMatch(entry -> entry.type == type),
                            "Unexpected static " + EntityType.getKey(type) + " spawn in " + holder.key().location());
                }
            }
            if (holder.is(PelagicBiomes.PELAGIC_OCEAN)) {
                checkPelagicPool(test, biome.getMobSettings());
                continue;
            }
            for (var row : rows) {
                int expected = column < 0 ? 0 : row.weights[column];
                var spawns = biome.getMobSettings().getMobs(row.type.getCategory()).unwrap().stream()
                        .filter(entry -> entry.type == row.type).toList();
                String description = holder.key().location() + " " + EntityType.getKey(row.type);
                if (expected == 0) {
                    test.assertTrue(spawns.isEmpty(), "Unexpected spawn in " + description);
                } else {
                    test.assertTrue(spawns.size() == 1, "Missing or duplicate spawn in " + description);
                    var spawn = spawns.get(0);
                    test.assertTrue(spawn.getWeight().asInt() == expected && spawn.minCount == row.min
                            && spawn.maxCount == row.max, "Wrong spawn entry in " + description);
                }
            }
            for (var vanilla : vanillaFish) {
                var before = biome.modifiableBiomeInfo().getOriginalBiomeInfo().mobSpawnSettings()
                        .getMobs(vanilla.getCategory()).unwrap().stream().filter(entry -> entry.type == vanilla).toList();
                var after = biome.getMobSettings().getMobs(vanilla.getCategory()).unwrap().stream()
                        .filter(entry -> entry.type == vanilla).toList();
                test.assertTrue(before.size() == after.size(), "Vanilla fish entry count changed");
                if (vanilla == EntityType.COD
                        && (holder.is(Biomes.LUKEWARM_OCEAN) || holder.is(Biomes.DEEP_LUKEWARM_OCEAN))) {
                    int expected = holder.is(Biomes.LUKEWARM_OCEAN) ? 6 : 3;
                    test.assertTrue(after.size() == 1 && after.get(0).getWeight().asInt() == expected
                                    && after.get(0).minCount == 3 && after.get(0).maxCount == 6,
                            "Wrong cod spawn entry in " + holder.key().location());
                    continue;
                }
                if (holder.is(Biomes.MANGROVE_SWAMP) && vanilla == EntityType.TROPICAL_FISH) {
                    test.assertTrue(after.size() == 1 && after.get(0).getWeight().asInt() == 25
                                    && after.get(0).minCount == 8 && after.get(0).maxCount == 8,
                            "Mangrove swamp must retain the vanilla tropical fish entry");
                }
                if (vanilla == EntityType.PUFFERFISH && column >= 0 && column <= 2) {
                    continue; // The production weight changes, while the fishing pool still uses the original.
                }
                if (vanilla == EntityType.TROPICAL_FISH
                        && (holder.is(Biomes.LUKEWARM_OCEAN) || holder.is(Biomes.DEEP_LUKEWARM_OCEAN))) {
                    test.assertTrue(after.size() == 1 && after.get(0).getWeight().asInt() == 25
                                    && after.get(0).minCount == 8 && after.get(0).maxCount == 8,
                            "Wrong tropical fish spawn entry in " + holder.key().location());
                    continue;
                }
                for (int i = 0; i < before.size(); i++) {
                    test.assertTrue(before.get(i).getWeight().asInt() == after.get(i).getWeight().asInt()
                                    && before.get(i).minCount == after.get(i).minCount
                                    && before.get(i).maxCount == after.get(i).maxCount, "Vanilla fish spawn data changed");
                }
            }
        }
        var urchin = ModEntityTypes.SEA_URCHIN.get().create(test.getLevel());
        test.assertTrue(urchin != null && urchin.getMaxSpawnClusterSize() == 8, "Sea urchin packs remain capped at six");
        var mackerel = ModEntityTypes.MACKEREL.get().create(test.getLevel());
        test.assertTrue(mackerel != null && mackerel.getMaxSpawnClusterSize() == 10,
                "The mackerel school limit should remain ten despite the smaller spawn pack");
        test.succeed();
    }

    private static void checkPelagicPool(GameTestHelper test, net.minecraft.world.level.biome.MobSpawnSettings settings) {
        var expected = List.of(
                new SpawnRow(ModEntityTypes.MACKEREL.get(), 7, 10, 22),
                new SpawnRow(ModEntityTypes.SKIPJACK_TUNA.get(), 6, 10, 20),
                new SpawnRow(EntityType.COD, 3, 6, 10),
                new SpawnRow(ModEntityTypes.BARRACUDA.get(), 1, 2, 5),
                new SpawnRow(ModEntityTypes.SAILFISH.get(), 1, 2, 3),
                new SpawnRow(ModEntityTypes.TUNA.get(), 1, 2, 4),
                new SpawnRow(ModEntityTypes.CUTTLEFISH.get(), 1, 2, 1),
                new SpawnRow(ModEntityTypes.SHORTFIN_MAKO_SHARK.get(), 1, 1, 1),
                new SpawnRow(ModEntityTypes.COELACANTH.get(), 1, 2, 1),
                new SpawnRow(ModEntityTypes.CHIMAERA.get(), 1, 2, 1),
                new SpawnRow(EntityType.DOLPHIN, 1, 2, 1),
                new SpawnRow(ModEntityTypes.SKELETON_FISH.get(), 1, 3, 3));
        int count = 0;
        for (var category : MobCategory.values()) {
            count += settings.getMobs(category).unwrap().size();
        }
        test.assertTrue(count == expected.size(), "Unexpected number of pelagic spawn entries: " + count);
        for (var row : expected) {
            var entries = settings.getMobs(row.type.getCategory()).unwrap().stream().filter(e -> e.type == row.type).toList();
            test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == row.weights[0]
                    && entries.get(0).minCount == row.min && entries.get(0).maxCount == row.max,
                    "Incorrect pelagic entry for " + EntityType.getKey(row.type));
        }
    }

    @GameTest(template = TANK)
    public static void squidWeightsPreserveVanillaPacksAndOtherBiomes(GameTestHelper test) {
        var targets = Map.ofEntries(
                Map.entry(Biomes.OCEAN, 4), Map.entry(Biomes.DEEP_OCEAN, 5),
                Map.entry(Biomes.LUKEWARM_OCEAN, 4), Map.entry(Biomes.DEEP_LUKEWARM_OCEAN, 5),
                Map.entry(Biomes.WARM_OCEAN, 3), Map.entry(Biomes.COLD_OCEAN, 5),
                Map.entry(Biomes.DEEP_COLD_OCEAN, 6), Map.entry(Biomes.FROZEN_OCEAN, 3),
                Map.entry(Biomes.DEEP_FROZEN_OCEAN, 4), Map.entry(Biomes.RIVER, 1),
                Map.entry(Biomes.FROZEN_RIVER, 1));
        var category = EntityType.SQUID.getCategory();
        test.assertTrue(category == MobCategory.WATER_CREATURE, "Vanilla squid left the water creature category");
        var registry = test.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var holder : registry.holders().toList()) {
            var biome = holder.value();
            var before = biome.modifiableBiomeInfo().getOriginalBiomeInfo().mobSpawnSettings().getMobs(category)
                    .unwrap().stream().filter(spawn -> spawn.type == EntityType.SQUID).toList();
            var after = biome.getMobSettings().getMobs(category)
                    .unwrap().stream().filter(spawn -> spawn.type == EntityType.SQUID).toList();
            Integer weight = targets.get(holder.key());
            String name = holder.key().location().toString();
            test.assertTrue(weight == null ? before.size() == after.size() : before.size() == 1 && after.size() == 1,
                    "Missing, unexpected or duplicate squid entry in " + name);
            for (var neighbor : List.of(EntityType.DOLPHIN, EntityType.GLOW_SQUID)) {
                var neighborCategory = neighbor.getCategory();
                var originalEntries = biome.modifiableBiomeInfo().getOriginalBiomeInfo().mobSpawnSettings()
                        .getMobs(neighborCategory).unwrap().stream().filter(spawn -> spawn.type == neighbor).toList();
                var adjustedEntries = biome.getMobSettings().getMobs(neighborCategory).unwrap().stream()
                        .filter(spawn -> spawn.type == neighbor).toList();
                test.assertTrue(originalEntries.equals(adjustedEntries),
                        "Unexpected spawn change for " + neighbor + " in " + name);
            }
            for (int i = 0; i < before.size(); i++) {
                var original = before.get(i);
                var adjusted = after.get(i);
                int expected = weight == null ? original.getWeight().asInt() : weight;
                boolean warmOcean = holder.is(Biomes.WARM_OCEAN);
                int expectedMin = warmOcean ? 1 : original.minCount;
                int expectedMax = warmOcean ? 4 : original.maxCount;
                test.assertTrue(adjusted.getWeight().asInt() == expected
                                && adjusted.minCount == expectedMin && adjusted.maxCount == expectedMax,
                        "Unexpected squid weight or pack size in " + name);
            }
        }
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 180)
    public static void vanillaSquidEggSummonSwimmingAndInkStillWork(GameTestHelper test) {
        fillTank(test);
        var level = test.getLevel();
        var floor = test.absolutePos(new BlockPos(5, 1, 4));
        var center = Vec3.atBottomCenterOf(floor.above());
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var egg = new ItemStack(Items.SQUID_SPAWN_EGG);
        player.setItemInHand(InteractionHand.MAIN_HAND, egg);
        var hit = new BlockHitResult(center, Direction.UP, floor, false);
        test.assertTrue(egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                && egg.isEmpty(), "Vanilla squid egg failed to spawn and consume an egg");
        var squid = level.getEntitiesOfClass(Squid.class, new AABB(floor.above()),
                entity -> entity.getType() == EntityType.SQUID);
        test.assertTrue(squid.size() == 1, "Vanilla egg did not spawn exactly one squid");
        var original = squid.get(0);
        original.setPersistenceRequired();
        original.setPos(test.absoluteVec(new Vec3(5.5, 3.1, 4.5)));
        original.getRandom().setSeed(341L);
        original.setNoActionTime(0);
        var start = original.position();
        var server = level.getServer();
        var source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput()
                .withPosition(Vec3.atBottomCenterOf(floor.offset(2, 2, 0)));
        server.getCommands().performPrefixedCommand(source, "summon minecraft:squid ~ ~ ~");
        test.assertTrue(level.getEntitiesOfClass(Squid.class,
                        new AABB(source.getPosition(), source.getPosition()).inflate(1),
                        entity -> entity != original && entity.getType() == EntityType.SQUID).size() == 1,
                "The command did not summon a second vanilla squid");

        test.succeedWhen(() -> {
            test.assertTrue(original.isAlive() && original.isInWater() && original.position().distanceToSqr(start) > 0.04,
                    "The original squid did not swim in water. Alive: " + original.isAlive()
                            + ", removed: " + original.getRemovalReason() + ", position: " + original.position());
            var dropArea = original.getBoundingBox().inflate(1.5);
            test.assertTrue(original.hurt(level.damageSources().playerAttack(player), original.getMaxHealth() * 2),
                    "Squid did not take lethal damage");
            test.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, dropArea,
                            drop -> drop.getItem().is(Items.INK_SAC)).isEmpty(), "Squid did not drop an ink sac");
        });
    }

    @GameTest(template = TANK, timeoutTicks = 850)
    public static void nearbyAngelfishOfDifferentVariantsStillDisplace(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(4, 1, 2), new BlockPos(8, 5, 6))) {
            boolean wall = pos.getY() == 1 || pos.getY() == 5 || pos.getX() == 4 || pos.getX() == 8
                    || pos.getZ() == 2 || pos.getZ() == 6;
            test.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        var first = test.spawn(type, 5.5F, 3, 3.5F);
        var second = test.spawn(type, 7.5F, 3, 5.5F);
        first.setVariant("emperor");
        second.setVariant("blue_ring");

        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(first.motion() == AbstractBreedableMarineFish.Motion.DISPLACE
                                || second.motion() == AbstractBreedableMarineFish.Motion.DISPLACE,
                        "No angelfish engaged an adult from another variant"))
                .thenWaitUntil(() -> test.assertTrue(first.motion() == AbstractBreedableMarineFish.Motion.SWIM
                                && second.motion() == AbstractBreedableMarineFish.Motion.SWIM,
                        "Angelfish did not return to swimming after the display"))
                .thenExecute(() -> test.assertTrue(first.getHealth() == first.getMaxHealth()
                                && second.getHealth() == second.getMaxHealth(),
                        "The displacement display damaged an angelfish"))
                .thenSucceed();
    }

    @GameTest(template = TANK)
    public static void legacyMackerelHealthIsLimitedToThree(GameTestHelper test) {
        var type = ModEntityTypes.MACKEREL.get();
        var old = type.create(test.getLevel());
        var loaded = type.create(test.getLevel());
        test.assertTrue(old != null && loaded != null && old.getMaxHealth() == 3 && old.getHealth() == 3,
                "A new mackerel did not start with three health");
        old.getAttribute(Attributes.MAX_HEALTH).setBaseValue(6);
        old.setHealth(5);
        CompoundTag tag = old.saveWithoutId(new CompoundTag());
        loaded.load(tag);
        test.assertTrue(loaded.getHealth() == 3 && loaded.getMaxHealth() == 3, "Legacy health was not capped");
        tag.putFloat("Health", 0);
        loaded.load(tag);
        test.assertTrue(loaded.getHealth() == 0, "Loading revived a dead fish");
        CompoundTag bucket = new CompoundTag();
        bucket.putFloat("Health", 5);
        var released = type.create(test.getLevel());
        released.loadFromBucketTag(bucket);
        test.assertTrue(released.getHealth() == 3, "A legacy bucket bypassed the new maximum health");
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 170)
    public static void twoAdultCuttlefishBreedWithMixedFoodAndPreserveBaby(GameTestHelper test) {
        fillTank(test);
        var type = ModEntityTypes.CUTTLEFISH.get();
        var parent = test.spawn(type, 5.5F, 3, 4.5F);
        var mate = test.spawn(type, 7.0F, 3, 4.5F);
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD));
        test.assertTrue(!parent.interact(player, InteractionHand.MAIN_HAND).consumesAction() && !parent.isInLove(),
                "Cuttlefish accepted an unlisted food");
        feed(test, player, parent, new ItemStack(ModItems.RAW_MACKEREL.get()));
        test.assertTrue(parent.isInLove() && !mate.isInLove(), "First feeding did not affect only the chosen adult");
        test.runAtTickTime(10, () -> {
            test.assertTrue(cuttlefishInTank(test).size() == 2, "An unattended adult created a baby");
            feed(test, player, mate, new ItemStack(Items.TROPICAL_FISH));
            test.assertTrue(mate.isInLove(), "Second adult did not enter love with tropical fish");
        });
        test.succeedWhen(() -> {
            var fish = cuttlefishInTank(test);
            test.assertTrue(fish.size() == 3, "Expected exactly one offspring");
            Cuttlefish baby = fish.stream().filter(Cuttlefish::isBaby).findFirst().orElse(null);
            test.assertTrue(baby != null && baby.isPersistenceRequired() && baby.getAgeScale() == 0.5F
                            && baby.getBbWidth() == parent.getBbWidth() * 0.5F,
                    "Offspring should be small, young, and persistent");
            var save = baby.saveWithoutId(new CompoundTag());
            var loaded = type.create(level);
            loaded.load(save);
            test.assertTrue(loaded.isBaby() && loaded.isPersistenceRequired(), "Saving lost offspring state");
            ItemStack bucket = baby.getBucketItemStack();
            baby.saveToBucketTag(bucket);
            loaded.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            test.assertTrue(loaded.isBaby(), "Bucket lost the juvenile's age");
            feed(test, player, loaded, new ItemStack(Items.TROPICAL_FISH));
            test.assertTrue(!loaded.isInLove(), "A juvenile entered breeding when fed");
            save.putInt("Age", -1);
            loaded.load(save);
            loaded.aiStep();
            test.assertTrue(!loaded.isBaby(), "The last juvenile tick did not produce an adult");
            test.assertTrue(parent.saveWithoutId(new CompoundTag()).getInt("Age") > 0
                            && mate.saveWithoutId(new CompoundTag()).getInt("Age") > 0,
                    "Parents did not enter a persistent breeding cooldown");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TROPICAL_FISH));
            test.assertTrue(!mate.interact(player, InteractionHand.MAIN_HAND).consumesAction() && !mate.isInLove(),
                    "A parent in cooldown accepted food again");
        });
    }

    @GameTest(template = TANK)
    public static void breedingCuttlefishStillSpraysInkAndFlees(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.CUTTLEFISH.get(), 5.5F, 3, 4.5F);
        var attacker = test.spawnWithNoFreeWill(EntityType.DROWNED, 4.5F, 3, 4.5F);
        attacker.setNoGravity(true);
        test.runAtTickTime(4, () ->
                test.assertTrue(fish.hurt(test.getLevel().damageSources().mobAttack(attacker), 1.0F),
                        "Test attack missed the cuttlefish"));
        test.succeedWhen(() -> test.assertTrue(fish.isFleeing() && attacker.hasEffect(MobEffects.BLINDNESS),
                "Cuttlefish failed to flee or its ink cloud did not blind the attacker"));
    }

    private static void feed(GameTestHelper test, Player player, Cuttlefish fish, ItemStack food) {
        player.setItemInHand(InteractionHand.MAIN_HAND, food);
        test.assertTrue(fish.interact(player, InteractionHand.MAIN_HAND).consumesAction() && food.isEmpty(),
                "Breeding food was not accepted and consumed in survival");
    }

    private static List<Cuttlefish> cuttlefishInTank(GameTestHelper test) {
        return test.getLevel().getEntitiesOfClass(Cuttlefish.class,
                AABB.encapsulatingFullBlocks(test.absolutePos(new BlockPos(1, 2, 1)), test.absolutePos(new BlockPos(11, 5, 7))));
    }

    private static void fillTank(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(12, 5, 8))) {
            boolean wall = pos.getY() == 1 || pos.getX() == 0 || pos.getX() == 12 || pos.getZ() == 0 || pos.getZ() == 8;
            test.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
    }

    private record SpawnRow(EntityType<?> type, int min, int max, int... weights) {
    }
}
