package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CatfishGameTest {
    private static final String TANK = "sea_urchin_contact";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = TANK, batch = "catfish_spawns")
    public static void catfishSpawnsOnlyInRiversWithoutAHeightOrSeabedRequirement(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.CATFISH.get();
        var category = MobCategory.WATER_AMBIENT;
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        test.assertTrue(type.getCategory() == category && SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER,
                "Catfish spawn category or placement is incorrect");
        for (var biome : biomes.holders().toList()) {
            for (var pool : MobCategory.values()) {
                var entries = biome.value().getMobSettings().getMobs(pool).unwrap().stream()
                        .filter(entry -> entry.type == type).toList();
                if (biome.is(Biomes.RIVER) && pool == category) {
                    test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == 2
                            && entries.get(0).minCount == 1 && entries.get(0).maxCount == 2, "Wrong river spawn entry");
                } else {
                    test.assertTrue(entries.isEmpty(), "Unexpected catfish spawn in " + biome.key().location());
                }
            }
        }
        var river = biomes.getHolderOrThrow(Biomes.RIVER);
        var salmon = river.value().getMobSettings().getMobs(category).unwrap().stream()
                .filter(entry -> entry.type == EntityType.SALMON).toList();
        test.assertTrue(salmon.size() == 1 && salmon.get(0).getWeight().asInt() == 5
                && salmon.get(0).minCount == 1 && salmon.get(0).maxCount == 5, "Vanilla salmon spawn changed");

        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(160, 0, 0));
        var center = chunk.getPos().getMiddleBlockPosition(62);
        var formerBiome = level.getBiome(center);
        var sampler = level.getChunkSource().randomState().sampler();
        try {
            chunk.fillBiomesFromNoise((x, y, z, climate) -> river, sampler);
            for (int y : new int[]{-28, 42, 62, 78}) {
                BlockPos pos = new BlockPos(center.getX(), y, center.getZ());
                var before = level.getBlockState(pos);
                var below = level.getBlockState(pos.below());
                var above = level.getBlockState(pos.above());
                try {
                    level.setBlock(pos.below(), Blocks.WATER.defaultBlockState(), 2);
                    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                    test.assertTrue(SpawnPlacementTypes.IN_WATER.isSpawnPositionOk(level, pos, type)
                            && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                            "Catfish rejected valid open water at Y=" + y);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                            "Catfish accepted dry spawn position");
                } finally {
                    level.setBlock(pos, before, 2);
                    level.setBlock(pos.below(), below, 2);
                    level.setBlock(pos.above(), above, 2);
                }
            }
            chunk.fillBiomesFromNoise((x, y, z, climate) -> biomes.getHolderOrThrow(Biomes.FROZEN_RIVER), sampler);
            var original = level.getBlockState(center);
            try {
                level.setBlock(center, Blocks.WATER.defaultBlockState(), 2);
                test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, level.random),
                        "Catfish accepted a frozen river");
            } finally {
                level.setBlock(center, original, 2);
            }
        } finally {
            chunk.fillBiomesFromNoise((x, y, z, climate) -> formerBiome, sampler);
        }
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void catfishFoodEggAndSurvivalBucketRoundTrip(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.CATFISH.get();
        var raw = ModItems.RAW_CATFISH.get();
        var cooked = ModItems.COOKED_CATFISH.get();
        assertFood(test, raw, 3, 0.1F);
        assertFood(test, cooked, 8, 0.6F);
        var devices = Map.of("smelting", RecipeType.SMELTING, "smoking", RecipeType.SMOKING,
                "campfire", RecipeType.CAMPFIRE_COOKING);
        var times = Map.of("smelting", 200, "smoking", 100, "campfire", 600);
        devices.forEach((name, recipeType) -> {
            var recipe = (AbstractCookingRecipe) level.getRecipeManager().byKey(
                    ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "cooked_catfish_from_" + name)).orElseThrow().value();
            var output = recipe.getResultItem(level.registryAccess());
            test.assertTrue(recipe.getType() == recipeType && recipe.getIngredients().get(0).test(new ItemStack(raw))
                    && output.is(cooked) && output.getCount() == 1 && recipe.getCookingTime() == times.get(name)
                    && recipe.getExperience() == 0.35F, "Wrong catfish recipe for " + name);
        });

        BlockPos floor = test.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        var player = player(test, floor.above(2));
        var egg = ModItems.CATFISH_SPAWN_EGG.get().getDefaultInstance();
        player.setItemInHand(HAND, egg);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
        test.assertTrue(ModItems.CATFISH_SPAWN_EGG.get().getType(ModItems.CATFISH_SPAWN_EGG.get().getDefaultInstance()) == type
                && egg.useOn(new UseOnContext(player, HAND, hit)).consumesAction(), "Catfish egg did not spawn in a non-river scene");
        var entityArea = new AABB(floor.above()).inflate(0.9);
        var spawned = level.getEntitiesOfClass(Catfish.class, entityArea);
        test.assertTrue(spawned.size() == 1 && egg.isEmpty(), "Spawn egg gave the wrong entity or was not consumed");
        var fish = spawned.get(0);
        test.assertTrue(fish.getMaxHealth() == 10.0F && fish.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.25
                && fish.targetSelector.getAvailableGoals().isEmpty(), "Catfish attributes or passive AI are incorrect");
        for (Item food : List.of(Items.KELP, Items.SEAGRASS, Items.TROPICAL_FISH, ModItems.RAW_MACKEREL.get(), raw)) {
            var stack = new ItemStack(food);
            player.setItemInHand(HAND, stack);
            test.assertTrue(!fish.interact(player, HAND).consumesAction() && stack.getCount() == 1,
                    "Catfish accepted breeding food " + food);
        }
        fish.setCustomName(Component.literal("River catfish"));
        fish.setHealth(7.0F);
        player.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(fish.interact(player, HAND).consumesAction() && fish.isRemoved()
                && level.getEntitiesOfClass(Catfish.class, entityArea).isEmpty(), "Bucket pickup left a duplicate catfish");
        var bucket = player.getMainHandItem();
        test.assertTrue(bucket.is(ModItems.CATFISH_BUCKET.get()) && bucket.getCount() == 1, "Wrong capture item");
        player.moveTo(floor.getX() + 0.5, floor.getY() + 1.0, floor.getZ() + 0.5, 0, 90);
        var placed = bucket.use(level, player, HAND);
        test.assertTrue(placed.getResult().consumesAction() && placed.getObject().is(Items.BUCKET)
                && level.getBlockState(floor.above()).is(Blocks.WATER), "Survival release did not put water and return one bucket");
        var released = level.getEntitiesOfClass(Catfish.class, entityArea, Catfish::fromBucket);
        test.assertTrue(released.size() == 1 && released.get(0).requiresCustomPersistence()
                && released.get(0).getHealth() == 7.0F && released.get(0).getName().getString().equals("River catfish")
                && released.get(0).motion() == Catfish.Motion.SWIM, "The bucket changed catfish identity or activity");
        released.get(0).discard();
        test.succeed();
    }

    private static void assertFood(GameTestHelper test, Item item, int nutrition, float modifier) {
        var food = item.components().get(net.minecraft.core.component.DataComponents.FOOD);
        test.assertTrue(food != null && food.nutrition() == nutrition
                && Math.abs(food.saturation() - 2 * nutrition * modifier) < 0.0001F && food.effects().isEmpty(),
                "Wrong food attributes for " + item);
    }

    @GameTest(template = TANK, timeoutTicks = 640, batch = "catfish_cooking")
    public static void catfishActuallyCooksAndRestoresHungerAndSaturation(GameTestHelper test) {
        var level = test.getLevel();
        var raw = ModItems.RAW_CATFISH.get();
        var cooked = ModItems.COOKED_CATFISH.get();
        var eater = player(test, test.absolutePos(new BlockPos(2, 2, 2)));
        var food = eater.getFoodData();
        for (var item : List.of(raw, cooked)) {
            food.setFoodLevel(10);
            food.setSaturation(0.0F);
            var rest = new ItemStack(item).finishUsingItem(level, eater);
            test.assertTrue(rest.isEmpty() && food.getFoodLevel() == (item == raw ? 13 : 18)
                    && Math.abs(food.getSaturationLevel() - (item == raw ? 0.6F : 9.6F)) < 0.0001F
                    && eater.getActiveEffects().isEmpty(), "Wrong food points after eating " + item);
        }

        var furnacePos = new BlockPos(3, 2, 4);
        var smokerPos = new BlockPos(6, 2, 4);
        var firePos = new BlockPos(9, 2, 4);
        test.setBlock(furnacePos, Blocks.FURNACE);
        test.setBlock(smokerPos, Blocks.SMOKER);
        for (var p : BlockPos.betweenClosed(firePos.offset(-2, -1, -2), firePos.offset(2, 1, 2))) {
            boolean rim = Math.abs(p.getX() - firePos.getX()) == 2 || Math.abs(p.getZ() - firePos.getZ()) == 2;
            test.setBlock(p, p.getY() < firePos.getY() ? Blocks.STONE : rim ? Blocks.GLASS : Blocks.AIR);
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
        test.assertTrue(fire.placeFood(eater, portion, recipe.getCookingTime()) && portion.isEmpty(),
                "Campfire did not accept the raw catfish");
        test.runAtTickTime(205, () -> {
            for (var cooker : cookers) {
                var output = cooker.getItem(2);
                test.assertTrue(cooker.getItem(0).isEmpty() && output.is(cooked) && output.getCount() == 1,
                        "A furnace or smoker did not make exactly one cooked catfish");
            }
        });
        test.runAtTickTime(610, () -> {
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(firePos)).inflate(2));
            test.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(cooked)
                    && drops.get(0).getItem().getCount() == 1 && fire.getItems().stream().allMatch(ItemStack::isEmpty),
                    "Campfire did not produce exactly one cooked catfish");
            drops.forEach(ItemEntity::discard);
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 1150, batch = "catfish_forage")
    public static void catfishForagesOnlyOnFiveSubstratesAndSendsMatchingSediment(GameTestHelper test) {
        var level = test.getLevel();
        List<Block> grounds = List.of(Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.CLAY, Blocks.MUD, Blocks.STONE);
        List<ForageSample> samples = new ArrayList<>();
        for (int i = 0; i < grounds.size(); i++) {
            int x = i % 3 * 5;
            int z = i / 3 * 5;
            Block floor = grounds.get(i);
            tank(test, new BlockPos(x, 1, z), 5, 5, 4, floor);
            // Keep falling terrain out of the four water layers during the 1,100-tick observation.
            for (var roof : BlockPos.betweenClosed(x + 1, 7, z + 1, x + 4, 7, z + 4)) {
                test.setBlock(roof, Blocks.GLASS);
            }
            Catfish fish = test.spawn(ModEntityTypes.CATFISH.get(), x + 2.5F, i == 0 ? 4.3F : 3.08F, z + 2.5F);
            fish.setPersistenceRequired();
            fish.getRandom().setSeed(81723L + i);
            samples.add(new ForageSample(fish, floor));
        }
        // Only the particle broadcast list needs an observer. Keep it out of the natural spawn and player tick lists.
        var observer = player(test, test.absolutePos(new BlockPos(7, 4, 4)));
        observer.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), observer, net.minecraft.server.network.CommonListenerCookie.createInitial(observer.getGameProfile(), false)) {
            @Override
            public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
                if (packet instanceof ClientboundLevelParticlesPacket particles
                        && particles.getParticle() instanceof BlockParticleOption block
                        && block.getType() == ParticleTypes.BLOCK) {
                    Vec3 point = new Vec3(particles.getX(), particles.getY(), particles.getZ());
                    for (ForageSample sample : samples) {
                        if (sample.fish.distanceToSqr(point) < 1.0) {
                            sample.record(level.getGameTime(), point, block.getState().getBlock(), particles.getCount());
                            break;
                        }
                    }
                }
            }
        };
        level.players().add(observer);
        for (int i = 1; i <= 1100; i++) {
            int tick = i;
            test.runAtTickTime(tick, () -> samples.forEach(sample -> sample.observe(tick)));
        }
        test.runAtTickTime(1101, () -> {
            level.players().remove(observer);
            samples.forEach(sample -> sample.fish.discard());
            for (int i = 0; i < samples.size(); i++) {
                var sample = samples.get(i);
                int x = i % 3 * 5;
                int z = i / 3 * 5;
                for (var floor : BlockPos.betweenClosed(x + 1, 2, z + 1, x + 4, 2, z + 4)) {
                    test.assertTrue(test.getBlockState(floor).is(sample.floor), "Catfish altered " + floor);
                    for (int dy = 1; dy <= 4; dy++) {
                        test.assertTrue(test.getBlockState(floor.above(dy)).is(Blocks.WATER),
                                "Obstructed forage tank at " + floor.above(dy));
                    }
                }
                if (sample.floor == Blocks.STONE) {
                    test.assertTrue(sample.starts == 0 && sample.pulses.isEmpty(), "Catfish foraged on stone");
                } else {
                    test.assertTrue(sample.complete >= 1 && sample.validMotion
                                    && sample.validParticles && !sample.pulses.isEmpty(),
                            "Bad foraging on " + sample.floor + " starts=" + sample.starts + ", complete=" + sample.complete
                                    + ", timing=" + sample.validMotion + ", particles=" + sample.validParticles);
                    test.assertTrue(sample.pulses.values().stream().allMatch(count -> count >= 8 && count <= 12),
                            "Incorrect sediment count on " + sample.floor + ": " + sample.pulses.values().stream()
                                    .filter(count -> count < 8 || count > 12).distinct().toList());
                    LogUtils.getLogger().info("Catfish sediment {} starts={} complete={} pulses={}",
                            sample.floor, sample.starts, sample.complete, sample.pulses.size());
                }
            }
            test.assertTrue(samples.stream().anyMatch(sample -> sample.starts >= 2),
                    "No repeat forage was observed to verify the cooldown");
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 600, batch = "catfish_flee")
    public static void catfishDropsForagingAndFleesFromTheAttacker(GameTestHelper test) {
        var level = test.getLevel();
        tank(test, new BlockPos(0, 1, 0), 12, 8, 5, Blocks.CLAY);
        var fish = test.spawn(ModEntityTypes.CATFISH.get(), 5.5F, 5, 4.5F);
        fish.setPersistenceRequired();
        fish.getRandom().setSeed(1047);
        var attacker = player(test, test.absolutePos(new BlockPos(1, 4, 4)));
        var start = new Vec3[1];
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(fish.motion() == Catfish.Motion.FORAGE,
                        "Catfish did not descend from the middle of the tank to forage"))
                .thenExecute(() -> {
                    start[0] = fish.position();
                    // Place the attacker on the near side of the tank so the escape has space.
                    var middle = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(6, 3, 4)));
                    var facingInward = middle.subtract(start[0]).multiply(1, 0, 1).normalize();
                    attacker.moveTo(start[0].subtract(facingInward.scale(2.5)));
                    test.assertTrue(fish.hurt(level.damageSources().playerAttack(attacker), 1.0F)
                            && fish.motion() == Catfish.Motion.FLEE && fish.getTarget() == null,
                            "Taking damage did not immediately interrupt forage and switch to passive flight");
                })
                .thenWaitUntil(() -> test.assertTrue(fish.getNavigation().getTargetPos() != null
                        && !fish.getNavigation().isDone() && fish.getMoveControl().getSpeedModifier() == 1.6
                        && Vec3.atBottomCenterOf(fish.getNavigation().getTargetPos()).distanceToSqr(attacker.position())
                                > start[0].distanceToSqr(attacker.position()), "The escape path was not faster and away from the attacker"))
                .thenWaitUntil(() -> test.assertTrue(fish.position().distanceToSqr(attacker.position())
                        > start[0].distanceToSqr(attacker.position()) + 1.0, "Catfish did not actually swim away"))
                .thenWaitUntil(() -> test.assertTrue(fish.motion() == Catfish.Motion.SWIM, "Catfish kept fleeing"))
                .thenExecute(() -> {
                    test.assertTrue(fish.hurt(level.damageSources().playerAttack(attacker), 1.0F)
                            && fish.motion() == Catfish.Motion.FLEE, "The second hit did not restart flight");
                    attacker.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
                    test.assertTrue(fish.interact(attacker, HAND).consumesAction() && fish.isRemoved()
                            && attacker.getMainHandItem().is(ModItems.CATFISH_BUCKET.get()),
                            "Bucket pickup failed during flight");
                })
                .thenSucceed();
    }

    @GameTest(template = TANK, timeoutTicks = 660, batch = "catfish_forage_interrupt")
    public static void catfishStopsForagingWhenDisplacedOrItsSubstrateIsRemoved(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.CATFISH.get();
        tank(test, new BlockPos(0, 1, 0), 5, 5, 5, Blocks.CLAY);
        tank(test, new BlockPos(5, 1, 0), 5, 5, 5, Blocks.CLAY);
        tank(test, new BlockPos(10, 1, 0), 5, 5, 5, Blocks.CLAY);
        var moved = test.spawn(type, 2.5F, 3.09F, 2.5F);
        var dugOut = test.spawn(type, 7.5F, 3.09F, 2.5F);
        var bucketed = test.spawn(type, 12.5F, 3.09F, 2.5F);
        var fish = List.of(moved, dugOut, bucketed);
        var interventions = new int[fish.size()];
        var stopped = new boolean[fish.size()];
        var player = player(test, test.absolutePos(new BlockPos(12, 3, 1)));
        for (int i = 0; i < fish.size(); i++) {
            fish.get(i).setPersistenceRequired();
            fish.get(i).getRandom().setSeed(13421L + i);
        }
        for (int tick = 1; tick <= 640; tick++) {
            int time = tick;
            test.runAtTickTime(time, () -> {
                for (int i = 0; i < fish.size(); i++) {
                    var catfish = fish.get(i);
                    if (interventions[i] == 0 && catfish.motion() == Catfish.Motion.FORAGE) {
                        interventions[i] = time;
                        if (catfish == moved) {
                            catfish.setPos(catfish.position().add(0, 1, 0));
                        } else if (catfish == dugOut) {
                            for (var bed : BlockPos.betweenClosed(6, 2, 1, 9, 2, 4)) {
                                test.setBlock(bed, Blocks.WATER);
                            }
                        } else {
                            player.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
                            stopped[i] = catfish.interact(player, HAND).consumesAction() && catfish.isRemoved()
                                    && player.getMainHandItem().is(ModItems.CATFISH_BUCKET.get());
                        }
                    } else if (catfish != bucketed && interventions[i] != 0 && time == interventions[i] + 2) {
                        stopped[i] = catfish.motion() == Catfish.Motion.SWIM
                                && level.noCollision(catfish, catfish.getBoundingBox());
                    }
                }
            });
        }
        test.runAtTickTime(641, () -> {
            moved.discard();
            dugOut.discard();
            test.assertTrue(stopped[0] && stopped[1] && stopped[2],
                    "Displacement, lost substrate or bucket did not interrupt foraging: " + java.util.Arrays.toString(stopped));
            test.succeed();
        });
    }

    private static FakePlayer player(GameTestHelper test, BlockPos feet) {
        var player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "catfish_test"));
        player.moveTo(Vec3.atBottomCenterOf(feet));
        return player;
    }

    private static void tank(GameTestHelper test, BlockPos corner, int width, int depth, int waterHeight, Block floor) {
        for (var p : BlockPos.betweenClosed(corner, corner.offset(width, waterHeight + 2, depth))) {
            boolean rim = p.getX() == corner.getX() || p.getX() == corner.getX() + width
                    || p.getZ() == corner.getZ() || p.getZ() == corner.getZ() + depth;
            int height = p.getY() - corner.getY();
            test.setBlock(p, height == 0 ? Blocks.STONE : height == 1 ? floor
                    : rim ? Blocks.GLASS : height <= waterHeight + 1 ? Blocks.WATER : Blocks.AIR);
        }
    }

    private static final class ForageSample {
        private final Catfish fish;
        private final Block floor;
        private final Map<Long, Integer> pulses = new LinkedHashMap<>();
        private int began = -1;
        private int ended = -1;
        private int starts;
        private int complete;
        private long lastPulse = -1;
        private boolean validMotion = true;
        private boolean validParticles = true;

        private ForageSample(Catfish fish, Block floor) {
            this.fish = fish;
            this.floor = floor;
        }

        private void observe(int tick) {
            if (fish.motion() == Catfish.Motion.FORAGE && began < 0) {
                validMotion &= ended < 0 || tick - ended >= 300;
                began = tick;
                starts++;
            } else if (fish.motion() != Catfish.Motion.FORAGE && began >= 0) {
                validMotion &= tick - began >= 80 && tick - began <= 120;
                ended = tick;
                began = -1;
                complete++;
            }
            if (began >= 0) validMotion &= fish.getNavigation().isDone();
        }

        private void record(long now, Vec3 origin, Block material, int count) {
            var offset = origin.subtract(fish.position());
            var facing = Vec3.directionFromRotation(0, fish.getYRot());
            validParticles &= material == floor && fish.motion() == Catfish.Motion.FORAGE
                    && offset.dot(facing) > 0.3 && offset.dot(facing) < 0.65;
            if (lastPulse >= 0 && lastPulse != now) {
                long spacing = now - lastPulse;
                validParticles &= spacing == 4 || spacing >= 300;
            }
            lastPulse = now;
            pulses.merge(now, count, Integer::sum);
        }
    }
}
