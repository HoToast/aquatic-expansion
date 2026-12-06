package aquaticexpansion.world;

import net.minecraft.core.registries.BuiltInRegistries;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.item.FlintlockItem;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces.ShipwreckPiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShipwreckWeaponChestGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final int SAMPLES = 8192;
    private record Reward(String item, double probability, int minimum, int maximum) {}

    private static final List<Reward> REWARDS = List.of(
            new Reward("minecraft:gunpowder", 1, 8, 24),
            new Reward("aquatic_expansion:grapeshot", 1, 8, 16),
            new Reward("aquatic_expansion:iron_harpoon", 1, 8, 24),
            new Reward("minecraft:iron_sword", .7, 1, 1),
            new Reward("aquatic_expansion:iron_cutlass", .7, 1, 1),
            new Reward("aquatic_expansion:sea_platinum_harpoon", .3, 4, 12),
            new Reward("aquatic_expansion:flintlock_pistol", .35, 1, 1),
            new Reward("aquatic_expansion:blunderbuss", .15, 1, 1),
            new Reward("aquatic_expansion:sea_platinum_cutlass", .05, 1, 1),
            new Reward("aquatic_expansion:sea_platinum_sword", .05, 1, 1),
            new Reward("aquatic_expansion:flintlock_rifle", .35, 1, 1),
            new Reward("aquatic_expansion:slug", .60, 4, 12));

    @GameTest(template = TEMPLATE)
    public static void weaponChestLootDistribution(GameTestHelper test) {
        var level = test.getLevel();
        var table = level.getServer().reloadableRegistries().getLootTable(ShipwreckWeaponChests.LOOT_TABLE);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        Map<Item, Integer> indexes = new HashMap<>();
        for (int i = 0; i < REWARDS.size(); i++) {
            var reward = REWARDS.get(i);
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(reward.item()));
            test.assertTrue(item != null, "Missing item " + reward.item());
            indexes.put(item, i);
        }
        var chest = new SimpleContainer(27);
        int[] counts = new int[REWARDS.size()];
        int[] minimums = new int[REWARDS.size()];
        int[] maximums = new int[REWARDS.size()];
        Arrays.fill(minimums, Integer.MAX_VALUE);
        int[][] joint = new int[REWARDS.size()][REWARDS.size()];
        RandomSource seeds = RandomSource.create(425592L);
        for (int sample = 0; sample < SAMPLES; sample++) {
            chest.clearContent();
            table.fill(chest, params, seeds.nextLong());
            int[] totals = new int[REWARDS.size()];
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                ItemStack stack = chest.getItem(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                Integer index = indexes.get(stack.getItem());
                // The item allowlist also excludes the scoped and bayonet rifles.
                test.assertTrue(index != null, "Unexpected weapon chest drop " + stack);
                test.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "Overstacked weapon chest drop " + stack);
                test.assertTrue(!stack.isDamaged() && !stack.isEnchanted() && !FlintlockItem.isLoaded(stack)
                        && ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItem())),
                        "Loot must use fresh stacks: " + stack.save(level.registryAccess()));
                totals[index] += stack.getCount();
            }
            for (int i = 0; i < totals.length; i++) {
                var reward = REWARDS.get(i);
                if (totals[i] == 0) {
                    test.assertTrue(reward.probability() < 1.0, "Missing guaranteed reward " + reward.item());
                    continue;
                }
                test.assertTrue(totals[i] >= reward.minimum() && totals[i] <= reward.maximum(),
                        "Invalid count for " + reward.item() + ": " + totals[i]);
                counts[i]++;
                minimums[i] = Math.min(minimums[i], totals[i]);
                maximums[i] = Math.max(maximums[i], totals[i]);
                for (int j = 0; j < i; j++) {
                    joint[i][j] += totals[j] > 0 ? 1 : 0;
                }
            }
        }
        for (int i = 0; i < REWARDS.size(); i++) {
            var reward = REWARDS.get(i);
            test.assertTrue(Math.abs(counts[i] / (double) SAMPLES - reward.probability()) < .022
                    && minimums[i] == reward.minimum() && maximums[i] == reward.maximum(),
                    "Unexpected frequency or sampled bounds for " + reward.item());
            for (int j = 0; j < i; j++) {
                test.assertTrue(Math.abs(joint[i][j] / (double) SAMPLES
                                - reward.probability() * REWARDS.get(j).probability()) < .025,
                        "Unexpected joint probability for " + reward.item() + " and " + REWARDS.get(j).item());
            }
            LogUtils.getLogger().info("Weapon chest sample {}: {}/{} count {}–{}",
                    reward.item(), counts[i], SAMPLES, minimums[i], maximums[i]);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 300)
    public static void weaponChestTemplateMatrix(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getStructureManager();
        var ids = manager.listTemplates().filter(id -> id.getNamespace().equals("minecraft")
                && id.getPath().startsWith("shipwreck/")).sorted().toList();
        test.assertTrue(ids.size() == 20, "Expected all 20 vanilla shipwreck templates");
        int supported = 0;
        int placements = 0;
        int edgePlacements = 0;
        var origin = new BlockPos(32, 60, 32);
        var startChunk = new ChunkPos(origin);
        for (ResourceLocation id : ids) {
            var site = ShipwreckWeaponChests.site(id.toString());
            boolean beachedPossible = !id.getPath().contains("upsidedown")
                    && !(id.getPath().contains("sideways") && id.getPath().endsWith("degraded"));
            test.assertTrue((site != null) == !id.getPath().contains("upsidedown"), "Unexpected support for " + id);
            if (site != null) {
                supported++;
            }
            for (Rotation rotation : Rotation.values()) {
                for (boolean beached : beachedPossible ? new boolean[]{false, true} : new boolean[]{false}) {
                    var piece = new ShipwreckPiece(manager, id, origin, rotation, beached);
                    var pos = site == null ? origin : StructureTemplate.calculateRelativePosition(piece.placeSettings(),
                            site.position()).offset(origin);
                    var owner = new ChunkPos(pos);
                    var facing = site == null ? Direction.NORTH : rotation.rotate(site.facing());
                    long seed = 1;
                    while (!ShipwreckWeaponChests.rollsChest(seed, startChunk, beached)) {
                        seed++;
                    }
                    var fixture = new PlacementFixture(level, owner, seed, beached ? Blocks.AIR.defaultBlockState()
                            : Blocks.WATER.defaultBlockState());
                    loadPalettes(test, piece, fixture, pos, facing, site);
                    var other = new ChunkPos(owner.x + 1, owner.z);
                    test.assertTrue(!ShipwreckWeaponChests.placeInDecorationChunk(fixture.level, piece, startChunk,
                            beached, bounds(other, level), other), "Non-owner chunk must not place or inspect site");
                    var before = new HashMap<>(fixture.blocks);
                    boolean created = ShipwreckWeaponChests.placeInDecorationChunk(fixture.level, piece, startChunk,
                            beached, bounds(owner, level), owner);
                    test.assertTrue(created == (site != null), "Unexpected placement for " + id + " " + rotation
                            + " beached=" + beached);
                    if (created) {
                        var state = fixture.blocks.get(pos);
                        test.assertTrue(state.is(Blocks.CHEST) && state.getValue(ChestBlock.FACING) == facing
                                && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE
                                && state.getValue(ChestBlock.WATERLOGGED) != beached, "Invalid chest state " + id);
                        test.assertTrue(fixture.blocks.size() == before.size() + 1
                                && before.entrySet().stream().allMatch(e -> fixture.blocks.get(e.getKey()).equals(e.getValue())),
                                "Chest must preserve all template blocks " + id);
                        test.assertTrue(fixture.chest.saveWithoutMetadata(test.getLevel().registryAccess()).getString("LootTable")
                                .equals(ShipwreckWeaponChests.LOOT_TABLE.location().toString()), "Incorrect lazy loot table");
                        test.assertTrue(!ShipwreckWeaponChests.placeInDecorationChunk(fixture.level, piece, startChunk,
                                beached, bounds(owner, level), owner), "An existing chest must not be replaced");
                        test.assertTrue(!ShipwreckWeaponChests.placeInDecorationChunk(fixture.level, piece, startChunk,
                                beached, bounds(other, level), other), "Later adjoining chunk cannot duplicate a chest");
                        placements++;
                        if (Arrays.stream(new int[] {pos.getX() & 15, pos.getZ() & 15})
                                .anyMatch(coord -> coord == 0 || coord == 15)) {
                            edgePlacements++;
                        }
                    }
                }
            }
        }
        test.assertTrue(supported == 14 && placements == 100 && edgePlacements > 0,
                "Expected 14 eligible templates, 100 eligible rotation/environment cases and edge cases");
        LogUtils.getLogger().info("Weapon chest template matrix: {} eligible/20 templates, {} successful cases, {} at chunk edge",
                supported, placements, edgePlacements);
        test.succeed();
    }

    private static void loadPalettes(GameTestHelper test, ShipwreckPiece piece, PlacementFixture fixture,
            BlockPos pos, Direction facing, ShipwreckWeaponChests.Site site) {
        CompoundTag serialized = piece.template().save(new CompoundTag());
        ListTag palettes = serialized.getList("palettes", Tag.TAG_LIST);
        ListTag blocks = serialized.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < palettes.size(); i++) {
            ListTag palette = palettes.getList(i);
            Map<BlockPos, BlockState> layout = new HashMap<>();
            List<BlockState> states = new ArrayList<>();
            for (Tag entry : palette) {
                states.add(NbtUtils.readBlockState(test.getLevel().holderLookup(Registries.BLOCK), (CompoundTag) entry));
            }
            for (Tag entry : blocks) {
                CompoundTag block = (CompoundTag) entry;
                var coordinate = block.getList("pos", Tag.TAG_INT);
                var local = new BlockPos(coordinate.getInt(0), coordinate.getInt(1), coordinate.getInt(2));
                var target = StructureTemplate.calculateRelativePosition(piece.placeSettings(), local)
                        .offset(piece.templatePosition());
                var state = states.get(block.getInt("state"));
                if (!state.isAir()) {
                    layout.put(target, state.rotate(piece.getRotation()));
                }
            }
            if (site != null) {
                var positionInFront = pos.relative(facing);
                test.assertTrue(site.matchesSupport(layout.getOrDefault(pos.below(), Blocks.AIR.defaultBlockState()))
                        && !layout.containsKey(pos) && !layout.containsKey(pos.above())
                        && !layout.containsKey(positionInFront) && !layout.containsKey(positionInFront.above()),
                        "Occupied/unusable template position " + site + " in palette " + i);
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    test.assertTrue(!layout.getOrDefault(pos.relative(side), Blocks.AIR.defaultBlockState()).is(Blocks.CHEST),
                            "Vanilla chest adjacent to " + site);
                }
            }
            if (i == 0) {
                fixture.blocks.putAll(layout);
            }
        }
        test.assertTrue(palettes.size() == 8, "Expected all eight vanilla wood palettes per template");
    }

    @GameTest(template = TEMPLATE)
    public static void weaponChestIndependentShipRoll(GameTestHelper test) {
        int shipsWithChest = 0;
        int shipsWithCaptain = 0;
        int both = 0;
        int count = 32768;
        var input = RandomSource.create(415);
        for (int i = 0; i < count; i++) {
            long worldSeed = input.nextLong();
            var chunk = new ChunkPos(input.nextInt(4096), input.nextInt(4096));
            boolean beached = i % 2 == 0;
            boolean chest = ShipwreckWeaponChests.rollsChest(worldSeed, chunk, beached);
            // ShipwreckCrewSpawns uses this salt, then draws sailor count and captain presence in order.
            var crew = RandomSource.create(worldSeed ^ Mth.getSeed(chunk.x, beached ? 1 : 0, chunk.z)
                    ^ 0x38B979501573E1A7L);
            ShipwreckCrewSpawns.rollSailorCount(crew);
            boolean captain = ShipwreckCrewSpawns.rollCaptain(crew);
            shipsWithChest += chest ? 1 : 0;
            shipsWithCaptain += captain ? 1 : 0;
            both += chest && captain ? 1 : 0;
        }
        test.assertTrue(Math.abs(shipsWithChest / (double) count - .67) < .015
                        && Math.abs(shipsWithCaptain / (double) count - .30) < .015
                        && Math.abs(both / (double) count - .67 * .30) < .015,
                "Chest and captain must have independent ship-level rolls");
        LogUtils.getLogger().info("Weapon chest eligible rolls {}/{}; captain {}/{}; both {}/{}",
                shipsWithChest, count, shipsWithCaptain, count, both, count);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void weaponChestUnpacksOnlyOnce(GameTestHelper test) {
        BlockPos rel = new BlockPos(2, 1, 2);
        test.setBlock(rel, Blocks.CHEST);
        var chest = (ChestBlockEntity) test.getBlockEntity(rel);
        chest.setLootTable(ShipwreckWeaponChests.LOOT_TABLE, 42L);
        var unopened = chest.saveWithoutMetadata(test.getLevel().registryAccess());
        test.assertTrue(unopened.contains("LootTable") && !unopened.contains("Items"), "Chest should remain lazy on save");
        var restored = new ChestBlockEntity(test.absolutePos(rel), test.getBlockState(rel));
        restored.setLevel(test.getLevel());
        restored.loadWithComponents(unopened, test.getLevel().registryAccess());
        restored.unpackLootTable(null);
        var opened = restored.saveWithoutMetadata(test.getLevel().registryAccess());
        test.assertTrue(!opened.contains("LootTable") && !opened.getList("Items", Tag.TAG_COMPOUND).isEmpty(),
                "Opening must consume the table and save generated items");
        restored.clearContent();
        var emptied = restored.saveWithoutMetadata(test.getLevel().registryAccess());
        restored.loadWithComponents(emptied, test.getLevel().registryAccess());
        restored.unpackLootTable(null);
        test.assertTrue(restored.isEmpty() && !restored.saveWithoutMetadata(test.getLevel().registryAccess()).contains("LootTable"),
                "An emptied chest must remain empty after saving/reloading");
        test.succeed();
    }

    private static BoundingBox bounds(ChunkPos pos, ServerLevel level) {
        return new BoundingBox(pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ(),
                pos.getMaxBlockX(), level.getMaxBuildHeight() - 1, pos.getMaxBlockZ());
    }

    private static final class PlacementFixture {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final WorldGenLevel level;
        ChestBlockEntity chest;

        PlacementFixture(ServerLevel server, ChunkPos owner, long seed, BlockState outside) {
            level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                    new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getSeed" -> seed;
                        case "isOutsideBuildHeight" -> server.isOutsideBuildHeight((BlockPos) args[0]);
                        case "getBlockState" -> {
                            BlockPos pos = (BlockPos) args[0];
                            if (!owner.equals(new ChunkPos(pos))) {
                                throw new IllegalStateException("Placement read outside owning chunk at " + pos);
                            }
                            yield blocks.getOrDefault(pos, outside);
                        }
                        case "setBlock" -> {
                            var pos = ((BlockPos) args[0]).immutable();
                            var state = (BlockState) args[1];
                            if (!owner.equals(new ChunkPos(pos)) || chest != null) {
                                throw new IllegalStateException("Illegal chest write at " + pos);
                            }
                            blocks.put(pos, state);
                            chest = new ChestBlockEntity(pos, state);
                            yield true;
                        }
                        case "getBlockEntity" -> chest;
                        default -> throw new UnsupportedOperationException(method.toString());
                    });
        }
    }
}
