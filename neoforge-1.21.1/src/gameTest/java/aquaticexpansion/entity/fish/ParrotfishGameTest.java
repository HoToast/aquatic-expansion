package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ParrotfishGameTest {
    private static final String TANK = "sea_urchin_contact";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final String COOLDOWN = "ForageCooldown";
    private static final String DIGESTION = "DigestionTicks";

    @GameTest(template = TANK, batch = "parrotfish_registration")
    public static void parrotfishSpawnRegistrationAndDiet(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.PARROTFISH.get();
        var category = MobCategory.WATER_AMBIENT;
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var expectedWeights = Map.of(Biomes.WARM_OCEAN, 4, Biomes.LUKEWARM_OCEAN, 2, Biomes.DEEP_LUKEWARM_OCEAN, 1);
        test.assertTrue(type.getCategory() == category && SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER,
                "Unexpected category or spawn placement");
        for (var biome : registry.holders().toList()) {
            for (var pool : MobCategory.values()) {
                var entries = biome.value().getMobSettings().getMobs(pool).unwrap().stream()
                        .filter(entry -> entry.type == type).toList();
                int weight = pool == category ? expectedWeights.getOrDefault(biome.key(), 0) : 0;
                if (weight == 0) {
                    test.assertTrue(entries.isEmpty(), "Unexpected parrotfish in " + biome.key().location());
                } else {
                    test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == weight
                                    && entries.get(0).minCount == 1 && entries.get(0).maxCount == 2,
                            "Unexpected spawn values in " + biome.key().location());
                }
            }
        }

        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(160, 0, 0));
        var water = chunk.getPos().getMiddleBlockPosition(level.getSeaLevel() - 5);
        var previousBiome = level.getBiome(water);
        var states = List.of(level.getBlockState(water.below()), level.getBlockState(water), level.getBlockState(water.above()));
        var sampler = level.getChunkSource().randomState().sampler();
        try {
            for (var biome : List.of(Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN, Biomes.RIVER)) {
                chunk.fillBiomesFromNoise((x, y, z, climate) -> registry.getHolderOrThrow(biome), sampler);
                for (var pos : List.of(water.below(), water, water.above())) {
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                }
                boolean allowed = expectedWeights.containsKey(biome);
                test.assertTrue(SpawnPlacementTypes.IN_WATER.isSpawnPositionOk(level, water, type)
                                && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, water, level.random) == allowed,
                        "Wrong coral-free spawn predicate for " + biome.location());
            }
            chunk.fillBiomesFromNoise((x, y, z, climate) -> registry.getHolderOrThrow(Biomes.WARM_OCEAN), sampler);
            level.setBlock(water, Blocks.AIR.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, water, level.random),
                    "Parrotfish accepted a dry natural spawn");
        } finally {
            level.setBlock(water.below(), states.get(0), 2);
            level.setBlock(water, states.get(1), 2);
            level.setBlock(water.above(), states.get(2), 2);
            chunk.fillBiomesFromNoise((x, y, z, climate) -> previousBiome, sampler);
        }
        var predators = new HashSet<String>();
        BuiltInRegistries.ENTITY_TYPE.getTags()
                .filter(pair -> pair.getFirst().location().getNamespace().equals(AquaticExpansion.MOD_ID)
                        && pair.getFirst().location().getPath().endsWith("_prey") && type.is(pair.getFirst()))
                .forEach(pair -> predators.add(pair.getFirst().location().getPath()));
        test.assertTrue(predators.equals(Set.of("tiger_shark_prey", "giant_grouper_prey")), "Predator tags: " + predators);

        var floor = test.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        var player = player(test);
        var egg = ModItems.PARROTFISH_SPAWN_EGG.get().getDefaultInstance();
        player.setItemInHand(HAND, egg);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
        test.assertTrue(egg.useOn(new UseOnContext(player, HAND, hit)).consumesAction(), "Spawn egg failed");
        var fish = singleFish(test, new AABB(floor.above()).inflate(1));
        test.assertTrue(fish.getMaxHealth() == 10F && fish.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.30
                && fish.targetSelector.getAvailableGoals().isEmpty(), "Incorrect attributes or nonpassive targeting");
        var observed = new HashSet<String>();
        var difficulty = level.getCurrentDifficultyAt(water);
        for (int i = 0; i < 36; i++) {
            fish.finalizeSpawn(level, difficulty, MobSpawnType.NATURAL, null);
            observed.add(fish.variantId());
        }
        test.assertTrue(observed.equals(Set.copyOf(Parrotfish.VARIANTS)), "Natural initialization variants: " + observed);
        fish.discard();
        test.succeed();
    }

    @GameTest(template = TANK, batch = "parrotfish_natural_spawn")
    public static void naturalSpawnerCreatesParrotfishInAllThreeBiomes(GameTestHelper test) {
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(224, 0, 0));
        BlockPos center = chunk.getPos().getMiddleBlockPosition(level.getSeaLevel() - 7);
        var previousBiome = level.getBiome(center);
        var type = ModEntityTypes.PARROTFISH.get();
        var previousBlocks = new HashMap<BlockPos, BlockState>();
        var spawned = new ArrayList<Parrotfish>();
        var observer = player(test);
        observer.moveTo(Vec3.atBottomCenterOf(center.east(36)));
        level.players().add(observer);
        var sampler = level.getChunkSource().randomState().sampler();
        try {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-6, -1, -6), center.offset(6, 2, 6))) {
                previousBlocks.put(pos.immutable(), level.getBlockState(pos));
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            }
            for (var biome : List.of(Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN)) {
                chunk.fillBiomesFromNoise((x, y, z, climate) -> biomes.getHolderOrThrow(biome), sampler);
                for (int attempt = 0; attempt < 480 && spawned.isEmpty(); attempt++) {
                    NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_AMBIENT, level, chunk, center,
                            (candidate, pos, access) -> candidate == type && level.getBiome(pos).is(biome),
                            (mob, access) -> spawned.add((Parrotfish) mob));
                }
                test.assertTrue(!spawned.isEmpty() && spawned.stream().allMatch(fish -> !fish.fromBucket()
                                && fish.isAddedToLevel() && Parrotfish.VARIANTS.contains(fish.variantId())),
                        "NaturalSpawner produced no parrotfish in " + biome.location());
                spawned.forEach(Parrotfish::discard);
                spawned.clear();
            }
        } finally {
            level.players().remove(observer);
            spawned.forEach(Parrotfish::discard);
            previousBlocks.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, y, z, climate) -> previousBiome, sampler);
        }
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 280, batch = "parrotfish_predators")
    public static void tigerAndGiantGrouperAcquireAParrotfishThroughTheirNormalHuntGoals(GameTestHelper test) {
        tank(test);
        var parrotfish = test.spawn(ModEntityTypes.PARROTFISH.get(), 6.5F, 4, 4.5F);
        var tiger = test.spawn(ModEntityTypes.TIGER_SHARK.get(), 3.5F, 4, 4.5F);
        var grouper = test.spawn(ModEntityTypes.GIANT_GROUPER.get(), 9.0F, 4, 4.5F);
        parrotfish.setNoAi(true);
        tiger.setNoAi(true);
        grouper.setNoAi(true);
        parrotfish.setNoGravity(true);
        tiger.setNoGravity(true);
        grouper.setNoGravity(true);
        var tigerHunt = tiger.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == 2)
                .map(WrappedGoal::getGoal).findFirst().orElseThrow();
        var grouperHunt = grouper.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == 1)
                .map(WrappedGoal::getGoal).findFirst().orElseThrow();
        test.runAtTickTime(4, () -> {
            test.assertTrue(tiger.isInWater() && parrotfish.isInWater() && grouper.isInWater(), "Test fish are not submerged");
            test.assertTrue(!tigerHunt.canUse(), "The tiger shark skipped its initial search delay");
        });
        test.runAtTickTime(250, () -> {
            tiger.getRandom().setSeed(4096L);
            test.assertTrue(tigerHunt.canUse(), "Tiger shark did not select its parrotfish prey");
            tigerHunt.start();
            test.assertTrue(tiger.getTarget() == parrotfish, "Tiger shark chose a different entity");
            tigerHunt.stop();
            test.assertTrue(grouperHunt.canUse(), "Giant grouper did not select its parrotfish prey");
            grouperHunt.start();
            test.assertTrue(grouper.getTarget() == parrotfish, "Giant grouper chose a different entity");
            grouperHunt.stop();
            parrotfish.discard();
            tiger.discard();
            grouper.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "parrotfish_buckets")
    public static void parrotfishBucketsPreserveTheThreeVariantsAndOnePendingDrop(GameTestHelper test) {
        var level = test.getLevel();
        var bucket = ModItems.PARROTFISH_BUCKET.get();
        var player = player(test);
        BlockPos floor = test.absolutePos(new BlockPos(4, 2, 4));
        AABB area = new AABB(floor.above()).inflate(1.0);
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        for (String variant : Parrotfish.VARIANTS) {
            level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
            Parrotfish fish = test.spawn(ModEntityTypes.PARROTFISH.get(), 4.5F, 3F, 4.5F);
            fish.setVariant(variant);
            boolean baby = variant.equals("dusky");
            fish.setBaby(baby);
            fish.setCustomName(Component.literal("Reef " + variant));
            fish.setHealth(7.0F);
            setTimers(fish, 1234, 432);
            player.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(fish.interact(player, HAND).consumesAction() && fish.isRemoved(),
                    "Capture failed for " + variant);
            var captured = ItemStack.parseOptional(player.registryAccess(), (CompoundTag) player.getMainHandItem().save(player.registryAccess()));
            test.assertTrue(captured.is(bucket) && captured.getCount() == 1 && captured.has(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA)
                    && captured.getOrDefault(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getString("Variant").equals(variant) && captured.getOrDefault(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getInt(DIGESTION) == 432,
                    "Bucket did not save the variant and timer");
            var tooltip = captured.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(player.level()), player, TooltipFlag.Default.NORMAL);
            test.assertTrue(tooltip.size() == 2 && tooltip.get(1).getContents() instanceof TranslatableContents key
                            && key.getKey().equals(bucket.getDescriptionId() + ".variant." + variant)
                            && tooltip.get(1).getStyle().isItalic()
                            && tooltip.get(1).getStyle().getColor().getValue() == ChatFormatting.GRAY.getColor(),
                    "Variant's bucket tooltip was lost after serialization: " + variant);
            player.setItemInHand(HAND, captured);
            player.moveTo(floor.getX() + 0.5, floor.getY() + 1.0, floor.getZ() + 0.5, 0, 90);
            var placed = captured.use(level, player, HAND);
            test.assertTrue(placed.getResult().consumesAction() && placed.getObject().is(Items.BUCKET)
                    && level.getBlockState(floor.above()).is(Blocks.WATER) && !captured.getOrDefault(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().contains(DIGESTION),
                    "Survival bucket did not place water/item or transfer its pending drop");
            var released = singleFish(test, area);
            test.assertTrue(released.variantId().equals(variant) && released.isBaby() == baby && released.fromBucket()
                    && released.requiresCustomPersistence() && released.getHealth() == 7.0F
                    && released.getCustomName().getString().equals("Reef " + variant)
                    && timers(released).getInt(DIGESTION) == 432 && timers(released).getInt(COOLDOWN) == 1234,
                    "Release changed identity, state or timers: " + variant);
            var save = released.saveWithoutId(new CompoundTag());
            var restored = ModEntityTypes.PARROTFISH.get().create(level);
            restored.load(save);
            test.assertTrue(restored.variantId().equals(variant) && restored.isBaby() == baby
                    && restored.fromBucket() && timers(restored).getInt(DIGESTION) == 432,
                    "Entity save/reload lost state");
            released.discard();
        }
        var creativeBucket = bucket.getDefaultInstance();
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, creativeBucket, tag -> tag.putInt("Variant", 99));
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, creativeBucket, tag -> tag.putInt(DIGESTION, 301));
        player.getAbilities().instabuild = true;
        test.assertTrue(creativeBucket.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(player.level()), player, TooltipFlag.Default.NORMAL).size() == 1,
                "Invalid variant shows a misleading tooltip");
        player.setItemInHand(HAND, creativeBucket);
        for (int attempt = 0; attempt < 2; attempt++) {
            var placed = creativeBucket.use(level, player, HAND);
            var released = singleFish(test, area);
            test.assertTrue(placed.getResult().consumesAction() && placed.getObject() == creativeBucket
                            && Parrotfish.VARIANTS.contains(released.variantId())
                            && timers(released).getInt(DIGESTION) == (attempt == 0 ? 301 : 0),
                    "Repeated use of the retained creative bucket copied the pending drop");
            released.discard();
        }
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 1370, batch = "parrotfish_forage")
    public static void parrotfishApproachesCoralAndMakesOneDelayedCollectibleDrop(GameTestHelper test) {
        tank(test);
        var level = test.getLevel();
        var coral = test.absolutePos(new BlockPos(8, 4, 4));
        level.setBlockAndUpdate(coral, Blocks.BUBBLE_CORAL_BLOCK.defaultBlockState());
        var fish = test.spawn(ModEntityTypes.PARROTFISH.get(), 4.0F, 4.1F, 4.5F);
        fish.setPersistenceRequired();
        setTimers(fish, 1, 0);
        var center = Vec3.atCenterOf(coral);
        var origin = fish.position();
        var area = new AABB(coral).inflate(9);
        var observer = player(test);
        observer.moveTo(center.add(-2.0, 1.0, 0.0));
        var pulses = new ArrayList<Long>();
        var invalidParticle = new boolean[1];
        observer.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), observer, net.minecraft.server.network.CommonListenerCookie.createInitial(observer.getGameProfile(), false)) {
            @Override
            public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
                if (packet instanceof ClientboundLevelParticlesPacket particles
                        && particles.getParticle() instanceof BlockParticleOption block) {
                    Vec3 point = new Vec3(particles.getX(), particles.getY(), particles.getZ());
                    if (point.distanceToSqr(center) < 1) {
                        invalidParticle[0] |= !block.getState().is(Blocks.BUBBLE_CORAL_BLOCK)
                                || particles.getCount() < 4 || particles.getCount() > 6;
                        pulses.add(level.getGameTime());
                    }
                }
            }
        };
        level.players().add(observer);
        var schedule = new long[3];
        test.runAtTickTime(1360, () -> level.players().remove(observer));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(fish.motion() == AbstractBreedableMarineFish.Motion.FORAGE, "Waiting for coral approach"))
                .thenExecute(() -> {
                    schedule[0] = level.getGameTime();
                    test.assertTrue(fish.distanceToSqr(origin) > 1 && fish.getNavigation().isDone(),
                            "Biting started before reaching the coral or after navigation failed");
                })
                .thenWaitUntil(() -> test.assertTrue(timers(fish).getInt(DIGESTION) > 0, "Waiting for completed foraging"))
                .thenExecute(() -> {
                    level.players().remove(observer);
                    long duration = level.getGameTime() - schedule[0];
                    int delay = timers(fish).getInt(DIGESTION);
                    int cooldown = timers(fish).getInt(COOLDOWN);
                    test.assertTrue(duration >= 59 && duration <= 101 && delay >= 299 && delay <= 900
                                    && cooldown >= 1199 && cooldown <= 2400,
                            "Unexpected forage duration, delay or cooldown: " + duration + ", " + delay + ", " + cooldown);
                    test.assertTrue(!invalidParticle[0] && pulses.size() >= 12,
                            "Wrong particles or missing pulses: count=" + pulses.size() + ", wrong=" + invalidParticle[0]);
                    for (int i = 1; i < pulses.size(); i++) {
                        test.assertTrue(pulses.get(i) - pulses.get(i - 1) == 5, "Wrong particle spacing");
                    }
                    test.assertTrue(level.getBlockState(coral).is(Blocks.BUBBLE_CORAL_BLOCK)
                            && droppings(test, area) == 0 && fish.motion() == AbstractBreedableMarineFish.Motion.SWIM,
                            "Failed to return to swim with an intact coral and zero immediate drops");
                    schedule[1] = level.getGameTime();
                    schedule[2] = delay;
                    test.assertTrue(fish.hurt(level.damageSources().generic(), 1F)
                                    && timers(fish).getInt(DIGESTION) == delay
                                    && fish.motion() == AbstractBreedableMarineFish.Motion.FLEE,
                            "Actual damage cancelled the pending drop or did not trigger flight");
                })
                .thenWaitUntil(() -> test.assertTrue(droppings(test, area) == 1, "Waiting for one delayed item"))
                .thenExecute(() -> {
                    long elapsed = level.getGameTime() - schedule[1];
                    test.assertTrue(Math.abs(elapsed - schedule[2]) <= 1 && timers(fish).getInt(DIGESTION) == 0,
                            "Digestion did not complete on the expected tick");
                })
                .thenExecuteAfter(25, () -> {
                    test.assertTrue(droppings(test, area) == 1 && level.getBlockState(coral).is(Blocks.BUBBLE_CORAL_BLOCK),
                            "A completed forage repeated or removed the coral");
                    level.getEntitiesOfClass(ItemEntity.class, area).stream()
                            .filter(e -> e.getItem().is(ModItems.PARROTFISH_DROPPINGS.get())).forEach(ItemEntity::discard);
                    fish.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = TANK, timeoutTicks = 190, batch = "parrotfish_interruption")
    public static void parrotfishDiscardsInterruptedForageAndIgnoresStone(GameTestHelper test) {
        tank(test);
        var level = test.getLevel();
        var area = new AABB(test.absolutePos(new BlockPos(5, 4, 4))).inflate(7);
        var fish = test.spawn(ModEntityTypes.PARROTFISH.get(), 4.50F, 4.38F, 4.5F);
        fish.goalSelector.removeAllGoals(goal -> goal instanceof net.minecraft.world.entity.ai.goal.RandomSwimmingGoal);
        setTimers(fish, 1, 0);
        test.startSequence()
                .thenExecuteAfter(14, () -> {
                    test.assertTrue(fish.motion() == AbstractBreedableMarineFish.Motion.SWIM
                                    && timers(fish).getInt(DIGESTION) == 0 && timers(fish).getInt(COOLDOWN) > 1,
                            "Stone was accepted, or a failed search did not back off");
                    test.setBlock(new BlockPos(4, 4, 3), Blocks.DEAD_TUBE_CORAL_BLOCK);
                    setTimers(fish, 1, 0);
                })
                .thenWaitUntil(() -> test.assertTrue(fish.motion() == AbstractBreedableMarineFish.Motion.FORAGE,
                        "Waiting for dead coral forage"))
                .thenExecute(() -> {
                    test.assertTrue(fish.hurt(level.damageSources().generic(), 1.0F)
                                    && fish.motion() == AbstractBreedableMarineFish.Motion.FLEE
                                    && timers(fish).getInt(DIGESTION) == 0,
                            "Damage failed to stop an incomplete bite immediately");
                })
                .thenExecuteAfter(110, () -> {
                    test.assertTrue(droppings(test, area) == 0 && timers(fish).getInt(DIGESTION) == 0,
                            "Interrupted foraging scheduled a drop");
                    fish.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = TANK, timeoutTicks = 120, batch = "parrotfish_hopper")
    public static void parrotfishDigestionSurvivesReloadAndHopperCollection(GameTestHelper test) {
        var level = test.getLevel();
        BlockPos hopperPos = new BlockPos(4, 3, 4);
        test.setBlock(hopperPos, Blocks.HOPPER);
        test.setBlock(hopperPos.above(), Blocks.WATER);
        var hopper = (HopperBlockEntity) test.getBlockEntity(hopperPos);
        var fish = test.spawn(ModEntityTypes.PARROTFISH.get(), 4.5F, 4.12F, 4.5F);
        fish.setNoAi(true);
        setTimers(fish, 1800, 10);
        var save = fish.saveWithoutId(new CompoundTag());
        fish.discard();
        var restored = ModEntityTypes.PARROTFISH.get().create(level);
        restored.load(save);
        restored.setUUID(UUID.randomUUID());
        level.addFreshEntity(restored);
        test.runAtTickTime(35, () -> {
            test.assertTrue(hopper.getItem(0).is(ModItems.PARROTFISH_DROPPINGS.get())
                            && hopper.getItem(0).getCount() == 1 && timers(restored).getInt(DIGESTION) == 0,
                    "Saved pending item was not collected by the hopper exactly once");
            var afterDrop = restored.saveWithoutId(new CompoundTag());
            restored.discard();
            var afterReload = ModEntityTypes.PARROTFISH.get().create(level);
            afterReload.load(afterDrop);
            afterReload.setUUID(UUID.randomUUID());
            level.addFreshEntity(afterReload);
            test.runAfterDelay(30, () -> {
                test.assertTrue(hopper.getItem(0).getCount() == 1, "Reloading after a drop produced a copy");
                afterReload.discard();
                test.succeed();
            });
        });
    }

    @GameTest(template = TANK, timeoutTicks = 140, batch = "parrotfish_breeding")
    public static void parrotfishBreedWithLiveCoralsAndInheritAParentVariant(GameTestHelper test) {
        tank(test);
        var left = test.spawn(ModEntityTypes.PARROTFISH.get(), 4.5F, 4, 4.5F);
        var right = test.spawn(ModEntityTypes.PARROTFISH.get(), 5.5F, 4, 4.5F);
        left.setVariant("quoys");
        right.setVariant("dusky");
        for (var coral : List.of(Items.TUBE_CORAL, Items.BRAIN_CORAL, Items.BUBBLE_CORAL, Items.FIRE_CORAL,
                Items.HORN_CORAL, Items.TUBE_CORAL_FAN, Items.BRAIN_CORAL_FAN, Items.BUBBLE_CORAL_FAN,
                Items.FIRE_CORAL_FAN, Items.HORN_CORAL_FAN)) {
            test.assertTrue(left.isBreedingFood(new ItemStack(coral)), "Missing breeding food: " + coral);
        }
        for (var block : List.of(Items.DEAD_TUBE_CORAL, Items.DEAD_FIRE_CORAL_FAN, Items.HORN_CORAL_BLOCK, Items.COD)) {
            test.assertTrue(!left.isBreedingFood(new ItemStack(block)), "Unintended breeding food: " + block);
        }
        var player = player(test);
        player.setItemInHand(HAND, new ItemStack(Items.FIRE_CORAL));
        test.assertTrue(left.interact(player, HAND).consumesAction() && left.isInLove(), "Live coral did not work");
        player.setItemInHand(HAND, new ItemStack(Items.HORN_CORAL_FAN));
        test.assertTrue(right.interact(player, HAND).consumesAction() && right.isInLove(), "Live coral fan did not work");
        test.succeedWhen(() -> {
            var young = test.getEntities(ModEntityTypes.PARROTFISH.get(), new BlockPos(5, 4, 4), 6)
                    .stream().filter(Parrotfish::isBaby).toList();
            test.assertTrue(young.size() == 1, "Waiting for one offspring");
            Parrotfish baby = young.get(0);
            test.assertTrue(Set.of(left.variantId(), right.variantId()).contains(baby.variantId())
                            && baby.getAgeScale() == 0.5F && !left.isInLove() && !right.isInLove(),
                    "Incorrect inheritance, scale or breeding cooldown");
            baby.discard();
            left.discard();
            right.discard();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 640, batch = "parrotfish_cooking")
    public static void parrotfishCooksAndLethalDamageDropsOnlyRawFish(GameTestHelper test) {
        var level = test.getLevel();
        var raw = ModItems.RAW_PARROTFISH.get();
        var cooked = ModItems.COOKED_PARROTFISH.get();
        var player = player(test);
        var food = player.getFoodData();
        for (var item : List.of(raw, cooked)) {
            food.setFoodLevel(10);
            food.setSaturation(0.0F);
            new ItemStack(item).finishUsingItem(level, player);
            test.assertTrue(food.getFoodLevel() == (item == raw ? 13 : 17)
                            && Math.abs(food.getSaturationLevel() - (item == raw ? 0.6F : 8.4F)) < 0.0001F
                            && item.components().get(net.minecraft.core.component.DataComponents.FOOD).effects().isEmpty() && player.getActiveEffects().isEmpty(),
                    "Wrong food values for " + item);
        }
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOOTING), 3);
        player.setItemInHand(HAND, sword);
        var fish = test.spawn(ModEntityTypes.PARROTFISH.get(), 7.5F, 4, 7.5F);
        setTimers(fish, 1800, 10);
        var area = fish.getBoundingBox().inflate(2);
        test.assertTrue(fish.hurt(level.damageSources().playerAttack(player), 100) && fish.isDeadOrDying(), "Fish survived lethal damage");
        var drops = level.getEntitiesOfClass(ItemEntity.class, area);
        test.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(raw) && drops.get(0).getItem().getCount() == 1,
                "Expected one raw fish with Looting III");
        drops.forEach(ItemEntity::discard);
        test.runAtTickTime(25, () -> test.assertTrue(droppings(test, area) == 0, "Dead fish finished a pending drop"));

        var furnacePos = new BlockPos(3, 2, 4);
        var smokerPos = new BlockPos(6, 2, 4);
        var firePos = new BlockPos(9, 2, 4);
        test.setBlock(furnacePos, Blocks.FURNACE);
        test.setBlock(smokerPos, Blocks.SMOKER);
        for (BlockPos pos : BlockPos.betweenClosed(firePos.offset(-2, -1, -2), firePos.offset(2, 1, 2))) {
            boolean rim = Math.abs(pos.getX() - firePos.getX()) == 2 || Math.abs(pos.getZ() - firePos.getZ()) == 2;
            if (!pos.equals(furnacePos) && !pos.equals(smokerPos)) {
                test.setBlock(pos, pos.getY() < firePos.getY() ? Blocks.STONE : rim ? Blocks.GLASS : Blocks.AIR);
            }
        }
        test.setBlock(firePos, Blocks.CAMPFIRE);
        var cookers = List.of((AbstractFurnaceBlockEntity) test.getBlockEntity(furnacePos),
                (AbstractFurnaceBlockEntity) test.getBlockEntity(smokerPos));
        for (var cooker : cookers) {
            cooker.setItem(0, new ItemStack(raw));
            cooker.setItem(1, new ItemStack(Items.COAL));
        }
        var fire = (CampfireBlockEntity) test.getBlockEntity(firePos);
        var portion = new ItemStack(raw);
        var recipe = fire.getCookableRecipe(portion).orElseThrow().value();
        test.assertTrue(fire.placeFood(player, portion, recipe.getCookingTime()) && portion.isEmpty(), "Campfire refused raw parrotfish");
        test.runAtTickTime(205, () -> {
            for (var cooker : cookers) {
                var result = cooker.getItem(2);
                test.assertTrue(cooker.getItem(0).isEmpty() && result.is(cooked) && result.getCount() == 1,
                        "Furnace or smoker did not produce one cooked parrotfish");
            }
        });
        test.runAtTickTime(610, () -> {
            var result = level.getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(firePos)).inflate(2));
            test.assertTrue(result.size() == 1 && result.get(0).getItem().is(cooked)
                    && result.get(0).getItem().getCount() == 1, "Campfire did not produce one cooked parrotfish");
            result.forEach(ItemEntity::discard);
            test.succeed();
        });
    }

    private static FakePlayer player(GameTestHelper test) {
        return new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "parrotfish_qa"));
    }

    private static Parrotfish singleFish(GameTestHelper test, AABB area) {
        var fish = test.getLevel().getEntitiesOfClass(Parrotfish.class, area);
        test.assertTrue(fish.size() == 1, "Expected one live parrotfish, found " + fish);
        return fish.get(0);
    }

    private static CompoundTag timers(Parrotfish fish) {
        var tag = new CompoundTag();
        fish.addAdditionalSaveData(tag);
        return tag;
    }

    private static void setTimers(Parrotfish fish, int cooldown, int digestion) {
        var tag = timers(fish);
        tag.putInt(COOLDOWN, cooldown);
        tag.putInt(DIGESTION, digestion);
        fish.readAdditionalSaveData(tag);
    }

    private static int droppings(GameTestHelper test, AABB area) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream().map(ItemEntity::getItem)
                .filter(stack -> stack.is(ModItems.PARROTFISH_DROPPINGS.get())).mapToInt(ItemStack::getCount).sum();
    }

    private static void tank(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 11, 7, 9)) {
            boolean wall = pos.getX() == 0 || pos.getX() == 11 || pos.getZ() == 0 || pos.getZ() == 9 || pos.getY() == 7;
            Block block = pos.getY() == 2 ? Blocks.STONE : wall ? Blocks.GLASS : Blocks.WATER;
            test.setBlock(pos, block);
        }
    }
}

