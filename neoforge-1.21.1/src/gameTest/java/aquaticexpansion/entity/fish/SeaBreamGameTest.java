package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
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
public final class SeaBreamGameTest {
    private static final String TANK = "sea_urchin_contact";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TANK, batch = "bream_spawns")
    public static void naturalShoalSpawnsInOneBlockOfMangroveWater(GameTestHelper test) {
        var type = ModEntityTypes.SEA_BREAM.get();
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var sites = biomes.holders().filter(biome -> biome.value().getMobSettings().getMobs(type.getCategory())
                .unwrap().stream().anyMatch(row -> row.type == type)).count();
        test.assertTrue(sites == 8 && type.getCategory() == MobCategory.WATER_AMBIENT
                && SpawnPlacements.getPlacementType(type) == net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER, "Wrong habitat or category");
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(224, 0, 0));
        var center = chunk.getPos().getMiddleBlockPosition(62);
        var original = level.getBiome(center);
        var sampler = level.getChunkSource().randomState().sampler();
        var before = new HashMap<BlockPos, BlockState>();
        var observer = player(test);
        observer.moveTo(Vec3.atBottomCenterOf(center.east(36)));
        var spawned = new ArrayList<SeaBream>();
        level.players().add(observer);
        try {
            chunk.fillBiomesFromNoise((x, y, z, climate) -> biomes.getHolderOrThrow(Biomes.MANGROVE_SWAMP), sampler);
            for (var pos : BlockPos.betweenClosed(center.offset(-6, -1, -6), center.offset(6, 1, 6))) {
                before.put(pos.immutable(), level.getBlockState(pos));
                level.setBlock(pos, (pos.getY() == 62 ? Blocks.WATER : pos.getY() < 62 ? Blocks.MUD : Blocks.AIR)
                        .defaultBlockState(), 2);
            }
            test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, level.random)
                    && !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center.above(), level.random),
                    "Shallow mangrove water must be valid and air invalid");
            int tries = 0;
            while (spawned.size() < 3 && tries++ < 256) {
                spawned.forEach(SeaBream::discard);
                spawned.clear();
                NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_AMBIENT, level, chunk, center,
                        (candidate, pos, access) -> candidate == type && level.getBiome(pos).is(Biomes.MANGROVE_SWAMP),
                        (mob, access) -> spawned.add((SeaBream) mob));
            }
            test.assertTrue(spawned.size() >= 3 && spawned.size() <= 5 && spawned.stream()
                    .map(SeaBream::blockPosition).distinct().count() == spawned.size(),
                    "No coherent, distinct natural shoal in shallow water: " + spawned.size());
            LogUtils.getLogger().info("Mangrove bream: {} controlled attempts, last pass {}", tries, spawned.size());
            chunk.fillBiomesFromNoise((x, y, z, climate) -> biomes.getHolderOrThrow(Biomes.RIVER), sampler);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, level.random)
                    && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.BUCKET, center, level.random),
                    "Wrong natural vs bucket rule");
        } finally {
            spawned.forEach(SeaBream::discard);
            level.players().remove(observer);
            before.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, y, z, climate) -> original, sampler);
        }
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void eggVariantsLootAndDiet(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.SEA_BREAM.get();
        var player = player(test);
        var floor = test.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        var egg = new ItemStack(ModItems.SEA_BREAM_SPAWN_EGG.get());
        player.setItemInHand(HAND, egg);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
        test.assertTrue(egg.useOn(new UseOnContext(player, HAND, hit)).consumesAction() && egg.isEmpty(), "Egg failed");
        var fish = level.getEntitiesOfClass(SeaBream.class, new AABB(floor.above())).get(0);
        test.assertTrue(fish.getMaxHealth() == 6 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.4
                && fish.getMaxSpawnClusterSize() == 5, "Incorrect bream attributes");
        var predators = BuiltInRegistries.ENTITY_TYPE.getTags().filter(pair -> pair.getFirst().location().getPath()
                .endsWith("_prey") && type.is(pair.getFirst())).map(pair -> pair.getFirst().location().getPath())
                .collect(Collectors.toSet());
        test.assertTrue(predators.equals(Set.of("giant_grouper_prey", "blacktip_reef_shark_prey", "tiger_shark_prey",
                "barracuda_prey", "tuna_prey")), "Unexpected predator tags: " + predators);
        var counts = new HashMap<String, Integer>();
        fish.getRandom().setSeed(221L);
        for (int i = 0; i < 10000; i++) {
            fish.selectRandomVariant();
            counts.merge(fish.variantId(), 1, Integer::sum);
        }
        LogUtils.getLogger().info("Sea bream weighted variants: {}", counts);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player).create(LootContextParamSets.ENTITY);
        var table = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable());
        for (String variant : SeaBream.VARIANTS) {
            test.assertTrue(Math.abs(counts.get(variant) - (variant.equals("red") ? 4000 : 3000)) < 200, "Variant " + variant);
            fish.setVariant(variant);
            for (int i = 0; i <= 3; i++) {
                var tool = new ItemStack(Items.IRON_SWORD);
                if (i > 0) tool.enchant(aquaticexpansion.gametest.TestSupport.enchantment(level, Enchantments.LOOTING), i);
                player.setItemInHand(HAND, tool);
                var drops = table.getRandomItems(params, 31L + i);
                test.assertTrue(drops.size() == 1 && drops.get(0).is(ModItems.RAW_SEA_BREAM.get())
                        && drops.get(0).getCount() == 1, "Expected exactly one raw fish");
            }
        }
        fish.discard();
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID));
        for (Item item : List.of(ModItems.SEA_BREAM_SPAWN_EGG.get(), ModItems.SEA_BREAM_BUCKET.get(),
                ModItems.RAW_SEA_BREAM.get(), ModItems.COOKED_SEA_BREAM.get(), ModItems.FISH_FOOD.get())) {
            test.assertTrue(tab.getDisplayItems().stream().filter(stack -> stack.is(item)).count() == 1, "Creative tab: " + item);
        }
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void fishFoodRecipeRequiresLivePlantsOysterAndSafeRawFish(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(test);
        var food = ModItems.FISH_FOOD.get();
        test.assertTrue(!food.getDefaultInstance().has(net.minecraft.core.component.DataComponents.FOOD) && food.getDefaultInstance().getMaxStackSize() == 64, "Fish food is feed only");
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        grid.setItem(5, new ItemStack(ModItems.RAW_OYSTER.get()));
        for (Item plant : List.of(Items.SEAGRASS, Items.KELP, Items.TUBE_CORAL, Items.BRAIN_CORAL, Items.BUBBLE_CORAL,
                Items.FIRE_CORAL, Items.HORN_CORAL, Items.TUBE_CORAL_FAN, Items.BRAIN_CORAL_FAN, Items.BUBBLE_CORAL_FAN,
                Items.FIRE_CORAL_FAN, Items.HORN_CORAL_FAN)) {
            grid.setItem(8, new ItemStack(plant));
            for (Item raw : List.of(Items.COD, Items.SALMON, Items.TROPICAL_FISH, ModItems.RAW_SEA_BREAM.get(),
                    ModItems.RAW_MACKEREL.get(), ModItems.RAW_CATFISH.get(), ModItems.RAW_STURGEON.get(),
                    ModItems.RAW_PARROTFISH.get(), ModItems.RAW_SKIPJACK_TUNA.get(), ModItems.SAILFISH_FILLET.get(),
                    ModItems.RAW_TUNA_STEAK.get(),
                    ModItems.TOOTHFISH_FILLET.get(), ModItems.RAW_HAIRTAIL.get(), ModItems.RAW_MARINE_ANGELFISH.get(),
                    ModItems.RAW_GROUPER.get(), ModItems.RAW_GROUPER_FILLET.get(), ModItems.RAW_SHARK_STEAK.get(),
                    ModItems.RAW_BARRACUDA.get(), ModItems.RAW_ANGLERFISH.get())) {
                grid.setItem(0, new ItemStack(raw));
                var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow().value();
                var output = recipe.assemble(grid.asCraftInput(), level.registryAccess());
                test.assertTrue(output.is(food) && output.getCount() == 4
                        && recipe.getRemainingItems(grid.asCraftInput()).stream().allMatch(ItemStack::isEmpty), "Recipe " + raw + " " + plant);
            }
        }
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow().value();
        for (Item wrong : List.of(Items.PUFFERFISH, ModItems.RAW_LIONFISH.get(), Items.COOKED_COD, Items.COD_BUCKET,
                ModItems.SEA_BREAM_BUCKET.get(), ModItems.COOKED_SEA_BREAM.get(), ModItems.FISH_MAW.get(),
                ModItems.COOKED_TUNA_STEAK.get(), ModItems.SHARK_TOOTH.get(), Items.BONE)) {
            grid.setItem(0, new ItemStack(wrong));
            test.assertTrue(!recipe.matches(grid.asCraftInput(), level), "Invalid fish " + wrong);
        }
        grid.setItem(0, new ItemStack(Items.COD));
        for (Item wrong : List.of(Items.DEAD_FIRE_CORAL, Items.DEAD_HORN_CORAL_FAN, Items.TUBE_CORAL_BLOCK, Items.DRIED_KELP)) {
            grid.setItem(8, new ItemStack(wrong));
            test.assertTrue(!recipe.matches(grid.asCraftInput(), level), "Invalid plant " + wrong);
        }
        grid.setItem(8, new ItemStack(Items.KELP));
        grid.setItem(5, ItemStack.EMPTY);
        test.assertTrue(!recipe.matches(grid.asCraftInput(), level), "Missing oyster");
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 635, batch = "bream_aquarium")
    public static void foodAndAllFourCookers(GameTestHelper test) {
        var player = player(test);
        for (var item : List.of(ModItems.RAW_SEA_BREAM.get(), ModItems.COOKED_SEA_BREAM.get())) {
            boolean cooked = item == ModItems.COOKED_SEA_BREAM.get();
            var stats = player.getFoodData();
            stats.setFoodLevel(10);
            stats.setSaturation(0);
            new ItemStack(item).finishUsingItem(test.getLevel(), player);
            test.assertTrue(stats.getFoodLevel() == (cooked ? 16 : 12)
                    && Math.abs(stats.getSaturationLevel() - (cooked ? 7.2F : 0.4F)) < 0.001F
                    && Math.abs(item.components().get(net.minecraft.core.component.DataComponents.FOOD).saturation() - (cooked ? 7.2F : 0.4F)) < 0.001F
                    && player.getActiveEffects().isEmpty() && item.getDefaultInstance().getMaxStackSize() == 64,
                    "Incorrect fish food properties: " + item);
        }
        checkCookers(test, ModItems.RAW_SEA_BREAM.get(), ModItems.COOKED_SEA_BREAM.get());
    }

    static void checkCookers(GameTestHelper test, Item ingredient, Item result) {
        var player = player(test);
        var cookers = List.of(Blocks.FURNACE, Blocks.SMOKER, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE);
        for (int i = 0; i < cookers.size(); i++) {
            var pos = new BlockPos(2 + i * 3, 2, 4);
            for (var floor : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, -1, 2))) {
                test.setBlock(floor, Blocks.STONE);
            }
            test.setBlock(pos, cookers.get(i));
            var raw = new ItemStack(ingredient);
            if (test.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace) {
                furnace.setItem(0, raw);
                furnace.setItem(1, new ItemStack(Items.COAL));
                test.runAtTickTime(i == 0 ? 205 : 105, () -> test.assertTrue(furnace.getItem(0).isEmpty()
                        && furnace.getItem(2).is(result) && furnace.getItem(2).getCount() == 1,
                        "Wrong cooking result at " + pos));
            } else {
                var fire = (CampfireBlockEntity) test.getBlockEntity(pos);
                // Catch each campfire's randomly ejected item in its own cell.
                for (var side : Direction.Plane.HORIZONTAL) {
                    for (int y = 0; y < 3; y++) {
                        test.setBlock(pos.relative(side).above(y), Blocks.GLASS);
                    }
                }
                test.setBlock(pos.above(3), Blocks.GLASS);
                int time = fire.getCookableRecipe(raw).orElseThrow().value().getCookingTime();
                test.assertTrue(time == 600 && fire.placeFood(player, raw, time) && raw.isEmpty(), "Campfire failed");
                test.runAtTickTime(610, () -> {
                    var box = new AABB(test.absolutePos(pos)).expandTowards(0, 2, 0);
                    int portions = test.getLevel().getEntitiesOfClass(ItemEntity.class, box)
                            .stream().map(e -> e.getItem()).filter(stack -> stack.is(result))
                            .mapToInt(ItemStack::getCount).sum();
                    test.assertTrue(portions == 1, "Expected one portion at " + pos + ", got " + portions);
                });
            }
        }
        test.runAtTickTime(611, test::succeed);
    }

    @GameTest(template = TANK, timeoutTicks = 190, batch = "bream_family")
    public static void mixedParentsPassOneVariantAndBothCooldownsSurviveBuckets(GameTestHelper test) {
        breed(test, "black", "gilthead");
    }

    @GameTest(template = TANK, timeoutTicks = 190, batch = "bream_family")
    public static void matchingParentsKeepTheirVariant(GameTestHelper test) {
        breed(test, "red", "red");
    }

    private static void breed(GameTestHelper test, String first, String second) {
        tank(test);
        var type = ModEntityTypes.SEA_BREAM.get();
        var player = player(test);
        var a = test.spawn(type, 6, 5, 5);
        var b = test.spawn(type, 7, 5, 5);
        a.setVariant(first);
        b.setVariant(second);
        var food = new ItemStack(ModItems.FISH_FOOD.get(), 5);
        player.setItemInHand(HAND, food);
        var young = new SeaBream[1];
        test.startSequence().thenIdle(3).thenExecute(() -> {
            a.interact(player, HAND);
            a.interact(player, HAND);
            b.interact(player, HAND);
            test.assertTrue(food.getCount() == 3 && a.isInLove() && b.isInLove(), "Feed consumption or love state");
        }).thenWaitUntil(() -> {
            var babies = test.getEntities(type, new BlockPos(6, 5, 5), 9).stream().filter(SeaBream::isBaby).toList();
            test.assertTrue(babies.size() == 1, "Expected exactly one young fish");
            young[0] = babies.get(0);
        }).thenExecute(() -> {
            var child = young[0];
            test.assertTrue(List.of(first, second).contains(child.variantId()) && child.getAgeScale() == 0.5F
                            && Math.abs(child.getBbWidth() - SeaBream.WIDTH * 0.5F) < 0.001F,
                    "Invalid inheritance or size");
            for (var fish : List.of(a, b, child)) {
                fish.interact(player, HAND);
                var stack = fish.getBucketItemStack();
                fish.saveToBucketTag(stack);
                var restored = type.create(test.getLevel());
                restored.loadFromBucketTag(ItemStack.parseOptional(test.getLevel().registryAccess(), (CompoundTag) stack.save(test.getLevel().registryAccess())).get(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA).copyTag());
                var data = restored.saveWithoutId(new CompoundTag());
                int age = data.getInt("Age");
                test.assertTrue((fish == child ? age <= -23997 : age >= 5997)
                        && age == fish.saveWithoutId(new CompoundTag()).getInt("Age")
                        && restored.variantId().equals(fish.variantId()), "Bucket reset age or variant: " + data);
                var copy = type.create(test.getLevel());
                copy.load(data);
                test.assertTrue(copy.isBaby() == fish.isBaby() && copy.variantId().equals(fish.variantId())
                        && copy.saveWithoutId(new CompoundTag()).getInt("Age") == age, "World reload lost age or variant");
            }
            test.assertTrue(food.getCount() == 3, "Baby or recovering parent consumed additional feed");
            var data = child.saveWithoutId(new CompoundTag());
            data.putInt("Age", -3);
            child.readAdditionalSaveData(data);
        }).thenIdle(5).thenExecute(() -> {
            test.assertTrue(!young[0].isBaby() && !a.isInLove() && !b.isInLove(), "Growth or parent cooldown");
            a.discard();
            b.discard();
            young[0].discard();
        }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "bream_school", timeoutTicks = 240)
    public static void followsAndFleesBeforeRejoining(GameTestHelper test) {
        tank(test);
        var fish = new ArrayList<SeaBream>();
        for (int i = 0; i < 5; i++) {
            fish.add(test.spawn(ModEntityTypes.SEA_BREAM.get(), i == 0 ? 3 : 9, 5, 3 + i));
        }
        var follower = fish.get(1);
        var leader = fish.get(0);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(follower.distanceTo(leader) < 3
                && follower.getX() < test.absolutePos(new BlockPos(8, 5, 4)).getX(), "Waiting for shoal convergence"))
                .thenExecute(() -> {
                    var player = player(test);
                    follower.hurt(test.getLevel().damageSources().playerAttack(player), 1);
                    test.assertTrue(follower.motion() == SeaBream.Motion.FLEE && follower.getTarget() == null,
                            "Damage should interrupt following without provoking an attack");
                }).thenIdle(104).thenExecute(() -> {
                    test.assertTrue(follower.motion() == SeaBream.Motion.SWIM && follower.getTarget() == null
                            && follower.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.4, "Did not recover from flight");
                    fish.forEach(SeaBream::discard);
                }).thenSucceed();
    }

    @GameTest(template = TANK, batch = "bream_feed")
    public static void commonFeedOnlyAppliesToBreedableAnimals(GameTestHelper test) {
        tank(test);
        var player = player(test);
        var food = new ItemStack(ModItems.FISH_FOOD.get(), 11);
        var fish = List.of(ModEntityTypes.MARINE_ANGELFISH, ModEntityTypes.GROUPER, ModEntityTypes.CUTTLEFISH,
                ModEntityTypes.LIONFISH, ModEntityTypes.SWIMMING_CRAB, ModEntityTypes.BROWN_CRAB,
                ModEntityTypes.PARROTFISH, ModEntityTypes.SEA_BREAM);
        var existing = new ArrayList<AbstractBreedableMarineFish>();
        for (var type : fish) {
            var animal = test.spawn(type.get(), 2 + existing.size(), 5, 6);
            animal.setNoAi(true);
            existing.add(animal);
        }
        var tuna = test.spawn(ModEntityTypes.SKIPJACK_TUNA.get(), 5, 4, 4);
        var mackerel = test.spawn(ModEntityTypes.MACKEREL.get(), 4, 4, 4);
        var salmon = test.spawn(EntityType.SALMON, 7, 4, 4);
        var cod = test.spawn(EntityType.COD, 6, 4, 4);
        test.runAtTickTime(4, () -> {
            player.setItemInHand(HAND, food);
            for (var animal : existing) {
                animal.interact(player, HAND);
                test.assertTrue(animal.isInLove(), "Food rejected: " + animal);
                animal.discard();
            }
            cod.interact(player, HAND);
            test.assertTrue(food.getCount() == 3, "Unexpected fish food use by incompatible species");
            for (var animal : List.of(mackerel, tuna, salmon)) {
                animal.interact(player, HAND);
                test.assertTrue(animal.saveWithoutId(new CompoundTag()).getInt("InLove") > 0, "Rejected fish food: " + animal);
                animal.discard();
            }
            test.assertTrue(food.isEmpty(), "Expected one serving for each additional species");
            cod.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "bream_interruption", timeoutTicks = 170)
    public static void feedCannotPairDifferentSpeciesOrStrandedParents(GameTestHelper test) {
        tank(test);
        var type = ModEntityTypes.SEA_BREAM.get();
        var first = test.spawn(type, 5, 5, 5);
        var other = test.spawn(ModEntityTypes.MARINE_ANGELFISH.get(), 6, 5, 5);
        var partner = test.spawn(type, 7, 5, 5);
        var one = player(test);
        var two = player(test);
        one.setItemInHand(HAND, new ItemStack(ModItems.FISH_FOOD.get(), 2));
        two.setItemInHand(HAND, new ItemStack(ModItems.FISH_FOOD.get(), 2));
        test.startSequence().thenIdle(3).thenExecute(() -> {
            first.interact(one, HAND);
            first.interact(two, HAND);
            other.interact(two, HAND);
            test.assertTrue(one.getMainHandItem().getCount() == 1 && two.getMainHandItem().getCount() == 1,
                    "Second player fed the same adult twice");
        }).thenIdle(66).thenExecute(() -> {
            test.assertTrue(first.isInLove() && other.isInLove(), "Cross-species breeding consumed the parents' love");
            other.discard();
            partner.moveTo(first.position().add(0, 0.2, 0));
            partner.interact(two, HAND);
            test.assertTrue(partner.isInLove(), "Adult pair failed to enter love mode");
        }).thenIdle(12).thenExecute(() -> {
            // Keep a dry test surface even when a previous batch filled the area above the tank.
            for (var pos : BlockPos.betweenClosed(0, 10, 0, 13, 12, 11)) {
                test.setBlock(pos, Blocks.AIR);
            }
            partner.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(7, 10, 5))));
            partner.setDeltaMovement(Vec3.ZERO);
        }).thenIdle(65).thenExecute(() -> {
            test.assertTrue(!partner.isInWater(), "Parent returned to water at " + partner.position());
            test.assertTrue(first.isInLove() && partner.isInLove(), "Parent lost love on dry land");
            test.assertTrue(test.getEntities(type, new BlockPos(6, 5, 5), 10).stream().noneMatch(SeaBream::isBaby),
                    "Stranded parent completed breeding");
            first.discard();
            partner.discard();
        }).thenSucceed();
    }

    private static void tank(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(0, 2, 0, 13, 9, 11)) {
            boolean rim = pos.getX() == 0 || pos.getX() == 13 || pos.getZ() == 0 || pos.getZ() == 11;
            test.setBlock(pos, pos.getY() == 2 ? Blocks.STONE : pos.getY() == 9 || rim ? Blocks.GLASS : Blocks.WATER);
        }
    }

    private static FakePlayer player(GameTestHelper test) {
        var player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "bream_test"));
        player.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(1, 3, 1))));
        return player;
    }
}
