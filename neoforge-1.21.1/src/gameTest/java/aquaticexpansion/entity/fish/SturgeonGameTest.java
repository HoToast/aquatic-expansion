package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
public final class SturgeonGameTest {
    private static final String TANK = "sea_urchin_contact";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TANK, batch = "sturgeon_natural")
    public static void frozenRiverSpawnsSturgeonNaturallyUnderIce(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.STURGEON.get();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        test.assertTrue(type.getCategory() == MobCategory.WATER_AMBIENT
                && SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER, "Wrong spawn category or placement");
        for (var biome : biomes.holders().toList()) {
            for (var category : MobCategory.values()) {
                var entries = biome.value().getMobSettings().getMobs(category).unwrap().stream()
                        .filter(entry -> entry.type == type).toList();
                if (biome.is(Biomes.FROZEN_RIVER) && category == MobCategory.WATER_AMBIENT) {
                    test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == 1
                            && entries.get(0).minCount == 1 && entries.get(0).maxCount == 1, "Incorrect sturgeon spawn entry");
                } else {
                    test.assertTrue(entries.isEmpty(), "Unexpected sturgeon spawn entry in " + biome.key().location());
                }
            }
        }

        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(224, 0, 0));
        var center = chunk.getPos().getMiddleBlockPosition(35);
        var formerBiome = level.getBiome(center);
        var sampler = level.getChunkSource().randomState().sampler();
        var previous = new HashMap<BlockPos, BlockState>();
        var spawned = new ArrayList<Sturgeon>();
        var observer = player(test);
        observer.moveTo(Vec3.atBottomCenterOf(center.east(36)));
        level.players().add(observer);
        try {
            chunk.fillBiomesFromNoise((x, y, z, climate) -> biomes.getHolderOrThrow(Biomes.FROZEN_RIVER), sampler);
            for (int y : new int[]{-20, 40, 63, 78}) {
                var pos = center.atY(y);
                stashBlock(test, previous, pos.below(), Blocks.WATER.defaultBlockState());
                stashBlock(test, previous, pos, Blocks.WATER.defaultBlockState());
                stashBlock(test, previous, pos.above(), Blocks.ICE.defaultBlockState());
                test.assertTrue(SpawnPlacementTypes.IN_WATER.isSpawnPositionOk(level, pos, type)
                        && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                        "Valid water under ice rejected at Y=" + y);
                level.setBlock(pos, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true), 2);
                test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                        "Sturgeon accepted an obstructed waterlogged slab");
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                        "Sturgeon accepted air");
            }
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-6, -2, -6), center.offset(6, 1, 6))) {
                stashBlock(test, previous, pos,
                        (pos.getY() == center.getY() + 1 ? Blocks.ICE : Blocks.WATER).defaultBlockState());
            }
            int attempts = 0;
            while (attempts < 480 && spawned.isEmpty()) {
                attempts++;
                NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_AMBIENT, level, chunk, center,
                        (candidate, pos, access) -> candidate == type && level.getBiome(pos).is(Biomes.FROZEN_RIVER),
                        (mob, access) -> spawned.add((Sturgeon) mob));
            }
            test.assertTrue(!spawned.isEmpty() && spawned.stream().allMatch(fish -> fish.isAddedToLevel()
                    && !fish.fromBucket() && level.getBlockState(fish.blockPosition().above()).is(Blocks.ICE)),
                    "NaturalSpawner did not produce sturgeon under ice after " + attempts + " passes");
            LogUtils.getLogger().info("Sturgeon spawned naturally below ice at {} after {} controlled passes",
                    spawned.get(0).blockPosition(), attempts);
            chunk.fillBiomesFromNoise((x, y, z, climate) -> biomes.getHolderOrThrow(Biomes.RIVER), sampler);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, level.random)
                    && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.BUCKET, center, level.random),
                    "Ordinary river did not reject natural spawning or allow bucket release");
        } finally {
            level.players().remove(observer);
            spawned.forEach(Sturgeon::discard);
            previous.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, y, z, climate) -> formerBiome, sampler);
        }
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 260, batch = "sturgeon_movement")
    public static void sturgeonPatrolsNearTheBedAndFleesUnderIce(GameTestHelper test) {
        tank(test);
        test.setBlock(new BlockPos(7, 3, 3), Blocks.STONE);
        test.setBlock(new BlockPos(7, 4, 3), Blocks.STONE);
        var fish = test.spawn(ModEntityTypes.STURGEON.get(), 6.5F, 6, 5.5F);
        fish.setPersistenceRequired();
        test.assertTrue(fish.getMaxHealth() == 20 && fish.getAttributeValue(Attributes.ARMOR) == 2
                && fish.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 0
                && fish.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0
                && fish.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.22
                && fish.targetSelector.getAvailableGoals().isEmpty(), "Incorrect passive sturgeon profile");
        var attacker = player(test);
        var patrol = new RiverbedSwimmingGoal(fish, 1.0, () -> true);
        fish.getRandom().setSeed(1314L);
        int close = 0;
        int higher = 0;
        int bottom = test.absolutePos(new BlockPos(0, 2, 0)).getY();
        for (int i = 0; i < 100; i++) {
            var target = patrol.getPosition();
            if (target != null && target.y <= bottom + 3) {
                close++;
            } else if (target != null && target.y <= bottom + 6) {
                higher++;
            }
        }
        test.assertTrue(close >= 55 && higher > 0, "Expected a bias toward the riverbed with room to rise: " + close + "/" + higher);
        var initial = fish.position();
        var start = new Vec3[1];
        var hitTime = new long[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(fish.isInWater() && fish.position().distanceToSqr(initial) > 0.5
                        && fish.motion() == Sturgeon.Motion.SWIM && !fish.getNavigation().isDone(), "Sturgeon did not patrol"))
                .thenExecute(() -> {
                    start[0] = fish.position();
                    var middle = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(6, 4, 5)));
                    Vec3 inward = middle.subtract(start[0]).multiply(1, 0, 1).normalize();
                    attacker.moveTo(start[0].subtract(inward.scale(2.5)));
                    hitTime[0] = test.getLevel().getGameTime();
                    test.assertTrue(fish.hurt(test.getLevel().damageSources().playerAttack(attacker), 2)
                            && fish.motion() == Sturgeon.Motion.FLEE && fish.getTarget() == null,
                            "An actual hit should interrupt patrol and start escape without retaliation");
                })
                .thenWaitUntil(() -> test.assertTrue(!fish.getNavigation().isDone()
                        && fish.getMoveControl().getSpeedModifier() == 1.6
                        && fish.position().distanceToSqr(attacker.position()) > start[0].distanceToSqr(attacker.position()) + 0.5,
                        "Sturgeon did not swim away using the 1.6 multiplier"))
                .thenWaitUntil(() -> test.assertTrue(fish.motion() == Sturgeon.Motion.SWIM, "Sturgeon did not recover"))
                .thenExecute(() -> {
                    test.assertTrue(test.getLevel().getGameTime() - hitTime[0] == 100 && fish.getTarget() == null
                            && fish.isInWater() && test.getLevel().noCollision(fish.getBoundingBox()),
                            "Escape did not expire after 100 ticks or fish left clear water");
                    fish.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = TANK, timeoutTicks = 240, batch = "sturgeon_breeding")
    public static void sturgeonRejectsBreedingButLegacyJuvenilesGrow(GameTestHelper test) {
        tank(test);
        var type = ModEntityTypes.STURGEON.get();
        var left = test.spawn(type, 5.5F, 4, 5.5F);
        var right = test.spawn(type, 6.5F, 4, 5.5F);
        var grouper = test.spawn(ModEntityTypes.GROUPER.get(), 5.5F, 4, 6.5F);
        grouper.setNoAi(true);
        var breedingFood = itemTag(AquaticExpansion.MOD_ID, "fish_meat_breeding");
        var rawSturgeon = new ItemStack(ModItems.RAW_STURGEON.get());
        var cookedSturgeon = new ItemStack(ModItems.COOKED_STURGEON.get());
        var caviar = new ItemStack(ModItems.CAVIAR.get());
        var rawMackerel = new ItemStack(ModItems.RAW_MACKEREL.get());
        test.assertTrue(rawSturgeon.is(itemTag("c", "foods/raw_fish")) && rawSturgeon.is(breedingFood)
                && cookedSturgeon.is(itemTag("c", "foods/cooked_fish")) && !cookedSturgeon.is(breedingFood)
                && !caviar.is(breedingFood), "Wrong breeding and food tags");
        BuiltInRegistries.ITEM.getTag(breedingFood).orElseThrow().forEach(item -> {
            var stack = new ItemStack(item.value());
            test.assertTrue(!left.isBreedingFood(stack) && grouper.isBreedingFood(stack), "Wrong breeding eligibility for " + stack);
        });
        var player = player(test);
        for (var adult : List.of(left, right)) {
            var saved = adult.saveWithoutId(new CompoundTag());
            saved.putInt("InLove", 600);
            adult.readAdditionalSaveData(saved);
            test.assertTrue(!adult.isInLove() && adult.saveWithoutId(new CompoundTag()).getInt("InLove") == 0,
                    "Loaded a stale sturgeon courtship");
            for (var food : List.of(caviar, rawMackerel, rawSturgeon, new ItemStack(ModItems.FISH_FOOD.get()))) {
                player.setItemInHand(HAND, food);
                test.assertTrue(!adult.interact(player, HAND).consumesAction() && food.getCount() == 1 && !adult.isInLove(),
                        "Adult sturgeon accepted " + food);
            }
        }
        feed(test, grouper, player, new ItemStack(Items.COD));
        test.startSequence().thenIdle(85)
                .thenExecute(() -> {
                    var fish = test.getEntities(type, new BlockPos(6, 4, 5), 9);
                    test.assertTrue(fish.size() == 2 && fish.stream().noneMatch(Sturgeon::isBaby),
                            "Sturgeon produced offspring");
                    var saved = right.saveWithoutId(new CompoundTag());
                    saved.putInt("Age", -100);
                    right.readAdditionalSaveData(saved);
                    test.assertTrue(right.isBaby() && right.getAgeScale() == 0.5F
                            && right.getBbWidth() == left.getBbWidth() * 0.5F
                            && right.getBbHeight() == left.getBbHeight() * 0.5F, "Legacy juvenile lost its size");
                    player.setItemInHand(HAND, rawMackerel);
                    right.interact(player, HAND);
                    test.assertTrue(rawMackerel.isEmpty() && right.saveWithoutId(new CompoundTag()).getInt("Age") == -90
                            && !right.isInLove(), "Legacy growth feeding changed");
                    saved.putInt("Age", -3);
                    right.readAdditionalSaveData(saved);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    test.assertTrue(!right.isBaby() && right.getBbWidth() == left.getBbWidth(),
                            "Sturgeon did not reach adult size at the end of growth");
                    grouper.discard();
                    left.discard();
                    right.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = TANK, batch = "sturgeon_buckets")
    public static void eggAndAdultAndBabyBucketsWorkOutsideFrozenRiver(GameTestHelper test) {
        var level = test.getLevel();
        var floor = test.absolutePos(new BlockPos(5, 2, 5));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        var player = player(test);
        var egg = ModItems.STURGEON_SPAWN_EGG.get().getDefaultInstance();
        player.setItemInHand(HAND, egg);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
        var type = ModEntityTypes.STURGEON.get();
        test.assertTrue(ModItems.STURGEON_SPAWN_EGG.get().getType(ModItems.STURGEON_SPAWN_EGG.get().getDefaultInstance()) == type
                && egg.useOn(new UseOnContext(player, HAND, hit)).consumesAction() && egg.isEmpty(),
                "Sturgeon spawn egg failed outside the natural biome");
        var area = new AABB(floor.above()).inflate(2);
        var spawned = level.getEntitiesOfClass(Sturgeon.class, area);
        test.assertTrue(spawned.size() == 1, "Expected exactly one sturgeon from the egg");
        var fish = spawned.get(0);
        for (int expectedAge : new int[]{2345, -7654}) {
            var tag = new CompoundTag();
            fish.addAdditionalSaveData(tag);
            tag.putInt("Age", expectedAge);
            fish.readAdditionalSaveData(tag);
            fish.setCustomName(Component.literal("Ice river sturgeon"));
            fish.setHealth(13.0F);
            player.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(fish.interact(player, HAND).consumesAction() && fish.isRemoved()
                    && level.getEntitiesOfClass(Sturgeon.class, area).isEmpty()
                    && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "Capture duplicated the fish or produced drops");
            var savedBucket = ItemStack.parseOptional(player.registryAccess(), (CompoundTag) player.getMainHandItem().save(player.registryAccess()));
            test.assertTrue(savedBucket.is(ModItems.STURGEON_BUCKET.get()) && savedBucket.getCount() == 1
                    && savedBucket.getOrDefault(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getInt("Age") == expectedAge, "Missing bucket data or incorrect quantity");
            player.setItemInHand(HAND, savedBucket);
            player.moveTo(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5, 0, 90);
            var placed = savedBucket.use(level, player, HAND);
            test.assertTrue(placed.getResult().consumesAction() && placed.getObject().is(Items.BUCKET)
                    && placed.getObject().getCount() == 1 && level.getBlockState(floor.above()).is(Blocks.WATER),
                    "Release did not leave water and return a single empty bucket");
            player.setItemInHand(HAND, placed.getObject());
            var released = level.getEntitiesOfClass(Sturgeon.class, area);
            test.assertTrue(released.size() == 1, "Expected one released sturgeon");
            fish = released.get(0);
            var savedFish = fish.saveWithoutId(new CompoundTag());
            var reloaded = type.create(level);
            reloaded.load(savedFish);
            for (var candidate : List.of(fish, reloaded)) {
                test.assertTrue(savedFish.getInt("Age") == expectedAge && candidate.isBaby() == (expectedAge < 0)
                        && candidate.fromBucket() && candidate.requiresCustomPersistence() && candidate.getHealth() == 13.0F
                        && candidate.getName().getString().equals("Ice river sturgeon") && candidate.motion() == Sturgeon.Motion.SWIM,
                        "Release or reload lost age, health, name or bucket persistence");
            }
        }
        fish.discard();
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID));
        for (var item : List.of(ModItems.STURGEON_SPAWN_EGG.get(), ModItems.STURGEON_BUCKET.get(),
                ModItems.RAW_STURGEON.get(), ModItems.COOKED_STURGEON.get(), ModItems.CAVIAR.get())) {
            test.assertTrue(tab.getDisplayItems().stream().filter(stack -> stack.is(item)).count() == 1,
                    "Expected one sturgeon item in the mod's creative tab: " + item);
        }
        test.succeed();
    }

    @GameTest(template = TANK, batch = "sturgeon_loot")
    public static void sturgeonLootRespectsLootingAndMobLoot(GameTestHelper test) {
        var level = test.getLevel();
        var fish = test.spawn(ModEntityTypes.STURGEON.get(), 5, 4, 5);
        var player = player(test);
        var raw = ModItems.RAW_STURGEON.get();
        var caviar = ModItems.CAVIAR.get();
        var damage = level.damageSources().playerAttack(player);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, damage)
                .withParameter(LootContextParams.ATTACKING_ENTITY, player).create(LootContextParamSets.ENTITY);
        var table = level.getServer().reloadableRegistries().getLootTable(fish.getType().getDefaultLootTable());
        int samples = 4000;
        for (int looting : new int[]{0, 1, 2, 3, 6}) {
            var sword = new ItemStack(Items.IRON_SWORD);
            if (looting > 0) {
                sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOOTING), looting);
            }
            player.setItemInHand(HAND, sword);
            int caviarDrops = 0;
            int singleRaw = 0;
            for (int i = 1; i <= samples; i++) {
                var drops = table.getRandomItems(params, 7919L * i);
                int rawCount = drops.stream().filter(stack -> stack.is(raw)).mapToInt(ItemStack::getCount).sum();
                int caviarCount = drops.stream().filter(stack -> stack.is(caviar)).mapToInt(ItemStack::getCount).sum();
                test.assertTrue((rawCount == 1 || rawCount == 2) && caviarCount <= 1
                        && drops.stream().allMatch(stack -> stack.is(raw) || stack.is(caviar)), "Invalid sturgeon drops: " + drops);
                caviarDrops += caviarCount;
                singleRaw += rawCount == 1 ? 1 : 0;
            }
            double expected = Math.min(1.0, 0.5 + 0.1 * looting);
            test.assertTrue(singleRaw > 0 && singleRaw < samples && (expected == 1.0 ? caviarDrops == samples
                    : Math.abs((double) caviarDrops / samples - expected) < 0.035), "Wrong looting rate at level " + looting);
            LogUtils.getLogger().info("Sturgeon Looting {}: caviar {}/{}", looting, caviarDrops, samples);
        }
        var mobLoot = level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
        boolean original = mobLoot.get();
        try {
            mobLoot.set(false, level.getServer());
            test.assertTrue(fish.hurt(damage, 100) && fish.isDeadOrDying()
                    && level.getEntitiesOfClass(ItemEntity.class, fish.getBoundingBox().inflate(2)).isEmpty(),
                    "Death with doMobLoot off dropped items");
            mobLoot.set(true, level.getServer());
            var second = test.spawn(ModEntityTypes.STURGEON.get(), 5, 4, 5);
            test.assertTrue(second.hurt(damage, 100) && second.isDeadOrDying(), "Sturgeon survived lethal damage");
            var drops = level.getEntitiesOfClass(ItemEntity.class, second.getBoundingBox().inflate(2));
            int rawCount = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(raw)).mapToInt(ItemStack::getCount).sum();
            test.assertTrue((rawCount == 1 || rawCount == 2) && drops.size() == 2
                    && drops.stream().map(ItemEntity::getItem).anyMatch(stack -> stack.is(caviar) && stack.getCount() == 1),
                    "Actual death with Looting VI produced incorrect or duplicate drops");
            drops.forEach(ItemEntity::discard);
            second.discard();
        } finally {
            mobLoot.set(original, level.getServer());
        }
        fish.discard();
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 630, batch = "sturgeon_cooking")
    public static void sturgeonFoodsAndThreeCookingDevices(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(test);
        var raw = ModItems.RAW_STURGEON.get();
        var cooked = ModItems.COOKED_STURGEON.get();
        assertFood(test, player, raw, 4, 0.2F);
        assertFood(test, player, cooked, 10, 0.8F);
        assertFood(test, player, ModItems.CAVIAR.get(), 4, 1.2F);
        var furnacePos = new BlockPos(3, 2, 4);
        var smokerPos = new BlockPos(6, 2, 4);
        var firePos = new BlockPos(9, 2, 4);
        test.setBlock(furnacePos, Blocks.FURNACE);
        test.setBlock(smokerPos, Blocks.SMOKER);
        for (var floor : BlockPos.betweenClosed(firePos.offset(-2, -1, -2), firePos.offset(2, -1, 2))) {
            test.setBlock(floor, Blocks.STONE);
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
        test.assertTrue(recipe.getCookingTime() == 600 && recipe.getExperience() == 0.35F
                && fire.placeFood(player, portion, recipe.getCookingTime()) && portion.isEmpty(), "Campfire refused raw sturgeon");
        test.runAtTickTime(205, () -> {
            for (var cooker : cookers) {
                var result = cooker.getItem(2);
                test.assertTrue(cooker.getItem(0).isEmpty() && result.is(cooked) && result.getCount() == 1,
                        "Furnace or smoker did not produce one cooked sturgeon");
            }
        });
        test.startSequence().thenIdle(590).thenWaitUntil(() -> {
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(firePos)).inflate(2),
                    entity -> entity.getItem().is(cooked));
            test.assertTrue(fire.getItems().get(0).isEmpty() && drops.size() == 1 && drops.get(0).getItem().getCount() == 1,
                    "Campfire did not produce one cooked sturgeon");
            drops.forEach(ItemEntity::discard);
        }).thenSucceed();
    }

    private static void tank(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(0, 2, 0, 13, 9, 11)) {
            boolean rim = pos.getX() == 0 || pos.getX() == 13 || pos.getZ() == 0 || pos.getZ() == 11;
            test.setBlock(pos, pos.getY() == 2 ? Blocks.STONE : pos.getY() == 9 ? Blocks.ICE : rim ? Blocks.GLASS : Blocks.WATER);
        }
    }

    private static void stashBlock(GameTestHelper test, HashMap<BlockPos, BlockState> previous,
                                   BlockPos pos, BlockState state) {
        previous.putIfAbsent(pos.immutable(), test.getLevel().getBlockState(pos));
        test.getLevel().setBlock(pos, state, 2);
    }

    private static FakePlayer player(GameTestHelper test) {
        var player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "sturgeon_test"));
        player.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(1, 3, 1))));
        return player;
    }

    private static TagKey<Item> itemTag(String namespace, String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static void feed(GameTestHelper test, AbstractBreedableMarineFish fish, FakePlayer player, ItemStack food) {
        player.setItemInHand(HAND, food);
        test.assertTrue(fish.interact(player, HAND).consumesAction() && fish.isInLove() && food.isEmpty(),
                "Tagged fish meat did not consume food and enter breeding state");
    }

    private static void assertFood(GameTestHelper test, FakePlayer player, Item item, int nutrition, float modifier) {
        var food = item.components().get(net.minecraft.core.component.DataComponents.FOOD);
        var stats = player.getFoodData();
        stats.setFoodLevel(10);
        stats.setSaturation(0);
        new ItemStack(item).finishUsingItem(test.getLevel(), player);
        test.assertTrue(food != null && food.nutrition() == nutrition && Math.abs(food.saturation() - 2 * nutrition * modifier) < 0.0001F
                && food.effects().isEmpty() && player.getActiveEffects().isEmpty() && stats.getFoodLevel() == 10 + nutrition
                && Math.abs(stats.getSaturationLevel() - 2 * nutrition * modifier) < 0.0001F, "Wrong sturgeon food: " + item);
    }
}
