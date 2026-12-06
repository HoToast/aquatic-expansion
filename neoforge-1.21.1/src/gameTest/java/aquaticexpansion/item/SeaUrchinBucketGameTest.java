package aquaticexpansion.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.server.level.ClientInformation;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.fish.SeaUrchin;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaUrchinBucketGameTest {
    private static final String ROOM = "sea_urchin_contact";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = ROOM)
    public static void creativeBucketsAreOrderedAndReusableAtAllFillLevels(GameTestHelper test) {
        var level = test.getLevel();
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, level.registryAccess());
        var registry = BuiltInRegistries.CREATIVE_MODE_TAB;
        var modTab = registry.get(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID));
        var vanillaTab = registry.get(CreativeModeTabs.TOOLS_AND_UTILITIES.location());
        var modStacks = bucketEntries(modTab);
        for (var tab : List.of(modTab, vanillaTab)) {
            var stacks = bucketEntries(tab);
            test.assertTrue(stacks.size() == SeaUrchinBucketItem.CAPACITY, "Creative tab is missing sea urchin buckets");
            for (int i = 0; i < stacks.size(); i++) {
                ItemStack stack = stacks.get(i);
                test.assertTrue(SeaUrchinBucketItem.count(stack) == i + 1 && stack.getCount() == 1,
                        "Creative sea urchin buckets must be in 1-to-8 order");
            }
        }

        BlockPos center = prepareDryFloor(test);
        encloseTarget(test, center);
        level.setBlockAndUpdate(center, Blocks.WATER.defaultBlockState());
        ServerPlayer player = playerAimingDown(test, center);
        player.getAbilities().instabuild = true;
        for (int count = 1; count <= modStacks.size(); count++) {
            ItemStack stack = modStacks.get(count - 1).copy();
            player.setItemInHand(HAND, stack);
            for (int use = 0; use < 2; use++) {
                var result = stack.use(level, player, HAND);
                var released = released(test, center);
                test.assertTrue(result.getResult().consumesAction() && released.size() == count,
                        "Creative bucket did not release " + count + " sea urchins on use " + (use + 1));
                test.assertTrue(player.getMainHandItem() == stack && result.getObject() == stack
                                && ItemStack.matches(stack, modStacks.get(count - 1)),
                        "Creative bucket lost its contents after release");
                released.forEach(SeaUrchin::discard);
            }
        }
        test.succeed();
    }

    private static List<ItemStack> bucketEntries(CreativeModeTab tab) {
        return tab.getDisplayItems().stream().filter(stack -> stack.is(ModItems.SEA_URCHIN_BUCKET.get())).toList();
    }

    @GameTest(template = ROOM)
    public static void fullBucketPoursOneSourceAndReleasesEightSeaUrchins(GameTestHelper test) {
        BlockPos center = prepareDryFloor(test);
        encloseTarget(test, center);
        ServerPlayer player = playerAimingDown(test, center);
        player.setItemInHand(HAND, fullSeaUrchinBucket());

        var result = player.getMainHandItem().use(test.getLevel(), player, HAND);
        var urchins = released(test, center);
        test.assertTrue(result.getResult().consumesAction() && result.getObject().is(Items.BUCKET)
                && player.getMainHandItem().is(Items.BUCKET), "Pouring did not return one empty bucket");
        test.assertTrue(test.getLevel().getFluidState(center).isSource(), "No water source at the clicked floor");
        checkSeaUrchinsShareWater(test, center, urchins);
        int sources = 0;
        for (BlockPos cell : BlockPos.withinManhattan(center, 1, 0, 1)) {
            if (test.getLevel().getFluidState(cell).isSource()) {
                sources++;
            }
            test.assertTrue(cell.equals(center) || test.getLevel().getFluidState(cell).isEmpty(),
                    "Pouring directly placed extra water outside the intended block");
        }
        test.assertTrue(sources == 1, "One filled bucket must place exactly one water source");
        urchins.forEach(SeaUrchin::discard);
        test.succeed();
    }

    @GameTest(template = ROOM)
    public static void fullBucketReleasesIntoOneExistingWaterBlock(GameTestHelper test) {
        BlockPos center = prepareDryFloor(test);
        encloseTarget(test, center);
        test.getLevel().setBlockAndUpdate(center, Blocks.WATER.defaultBlockState());
        ServerPlayer player = playerAimingDown(test, center);
        player.setItemInHand(HAND, fullSeaUrchinBucket());

        var result = player.getMainHandItem().use(test.getLevel(), player, HAND);
        test.assertTrue(result.getResult().consumesAction() && player.getMainHandItem().is(Items.BUCKET),
                "A single existing water block must accept all eight sea urchins");
        var urchins = released(test, center);
        checkSeaUrchinsShareWater(test, center, urchins);
        urchins.forEach(SeaUrchin::discard);
        test.succeed();
    }

    @GameTest(template = ROOM)
    public static void crowdedDryFloorDoesNotPourOrConsumeBucket(GameTestHelper test) {
        BlockPos center = prepareDryFloor(test);
        // The fence's collision shape extends into the otherwise empty release cell.
        test.getLevel().setBlockAndUpdate(center.below(), Blocks.OAK_FENCE.defaultBlockState());
        ServerPlayer player = playerAimingDown(test, center);
        ItemStack full = fullSeaUrchinBucket();
        player.setItemInHand(HAND, full);
        var result = full.use(test.getLevel(), player, HAND);
        test.assertTrue(!result.getResult().consumesAction(), "An obstructed target accepted an eight-urchin bucket");
        checkDryFailure(test, center, player, full);
        test.succeed();
    }

    @GameTest(template = ROOM)
    public static void canceledForgePlacementRollsBackWaterAndTheEntireGroup(GameTestHelper test) {
        BlockPos center = prepareDryFloor(test);
        ServerPlayer player = playerAimingDown(test, center);
        ItemStack full = fullSeaUrchinBucket();
        player.setItemInHand(HAND, full);
        var listener = new CancelWaterPlacement(player);
        NeoForge.EVENT_BUS.register(listener);
        try {
            var result = full.use(test.getLevel(), player, HAND);
            test.assertTrue(listener.called && !result.getResult().consumesAction(),
                    "The canceled water placement was committed");
            checkDryFailure(test, center, player, full);
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        test.succeed();
    }

    @GameTest(template = ROOM)
    public static void canceledSecondEntityRollsBackTheWaterAndEarlierEntity(GameTestHelper test) {
        BlockPos center = prepareDryFloor(test);
        ServerPlayer player = playerAimingDown(test, center);
        ItemStack full = fullSeaUrchinBucket();
        player.setItemInHand(HAND, full);
        var listener = new CancelSecondSeaUrchin(center);
        NeoForge.EVENT_BUS.register(listener);
        try {
            var result = full.use(test.getLevel(), player, HAND);
            test.assertTrue(listener.joins == 2 && !result.getResult().consumesAction(),
                    "Release committed after the second sea urchin was canceled");
            checkDryFailure(test, center, player, full);
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        test.succeed();
    }

    @GameTest(template = ROOM)
    public static void allSingleMobBucketsCanPourOntoDryGround(GameTestHelper test) {
        BlockPos center = prepareDryFloor(test);
        ServerPlayer player = playerAimingDown(test, center);
        var singles = List.of(
                new SingleBucket(new ItemStack(ModItems.MACKEREL_BUCKET.get()), ModEntityTypes.MACKEREL.get()),
                new SingleBucket(new ItemStack(ModItems.HAIRTAIL_BUCKET.get()), ModEntityTypes.HAIRTAIL.get()),
                new SingleBucket(new ItemStack(ModItems.MARINE_ANGELFISH_BUCKET.get()), ModEntityTypes.MARINE_ANGELFISH.get()),
                new SingleBucket(new ItemStack(ModItems.GROUPER_BUCKET.get()), ModEntityTypes.GROUPER.get()),
                new SingleBucket(new ItemStack(ModItems.CUTTLEFISH_BUCKET.get()), ModEntityTypes.CUTTLEFISH.get()),
                new SingleBucket(new ItemStack(ModItems.ANGLERFISH_BUCKET.get()), ModEntityTypes.ANGLERFISH.get()),
                new SingleBucket(new ItemStack(ModItems.LIONFISH_BUCKET.get()), ModEntityTypes.LIONFISH.get()),
                new SingleBucket(new ItemStack(ModItems.KING_CRAB_BUCKET.get()), ModEntityTypes.KING_CRAB.get()));
        for (var entry : singles) {
            test.getLevel().setBlockAndUpdate(center, Blocks.AIR.defaultBlockState());
            player.setItemInHand(HAND, entry.item());
            var result = entry.item().use(test.getLevel(), player, HAND);
            var entities = test.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                    new AABB(center).inflate(0.5), mob -> mob.getType() == entry.type() && mob.isAlive());
            test.assertTrue(result.getResult().consumesAction() && result.getObject().is(Items.BUCKET)
                    && test.getLevel().getFluidState(center).isSource() && entities.size() == 1,
                    "Vanilla single-mob bucket failed: " + entry.item().getItem());
            entities.get(0).discard();
        }
        test.succeed();
    }

    private static BlockPos prepareDryFloor(GameTestHelper test) {
        for (int x = 5; x <= 11; x++) {
            for (int z = 1; z <= 7; z++) {
                test.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                test.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
            }
        }
        return test.absolutePos(new BlockPos(8, 2, 4));
    }

    private static ServerPlayer playerAimingDown(GameTestHelper test, BlockPos center) {
        ServerPlayer player = new ServerPlayer(test.getLevel().getServer(), test.getLevel(),
                new GameProfile(UUID.randomUUID(), "bucket_test"), ClientInformation.createDefault());
        Vec3 view = Vec3.atBottomCenterOf(center).add(0, 1.5, 0);
        player.moveTo(view.x, view.y, view.z, 0, 90);
        return player;
    }

    private static void encloseTarget(GameTestHelper test, BlockPos center) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            test.getLevel().setBlockAndUpdate(center.relative(direction), Blocks.STONE.defaultBlockState());
        }
    }

    private static void checkSeaUrchinsShareWater(GameTestHelper test, BlockPos center, List<SeaUrchin> urchins) {
        test.assertTrue(urchins.size() == 8 && urchins.stream().allMatch(urchin -> urchin.fromBucket()
                && urchin.blockPosition().equals(center)
                && test.getLevel().getFluidState(center).is(FluidTags.WATER)),
                "Expected eight sea urchins in the same water block");
    }

    private static ItemStack fullSeaUrchinBucket() {
        var stack = new ItemStack(ModItems.SEA_URCHIN_BUCKET.get());
        var occupants = new ListTag();
        for (int i = 0; i < SeaUrchinBucketItem.CAPACITY; i++) {
            occupants.add(new CompoundTag());
        }
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.put("SeaUrchins", occupants));
        return stack;
    }

    private static List<SeaUrchin> released(GameTestHelper test, BlockPos center) {
        return test.getLevel().getEntitiesOfClass(SeaUrchin.class, new AABB(center).inflate(1.5), SeaUrchin::isAlive);
    }

    private static void checkDryFailure(GameTestHelper test, BlockPos center, ServerPlayer player, ItemStack full) {
        test.assertTrue(player.getMainHandItem() == full && SeaUrchinBucketItem.count(full) == 8
                && released(test, center).isEmpty(), "Failure consumed a bucket or released a partial group");
        for (BlockPos cell : BlockPos.withinManhattan(center, 1, 0, 1)) {
            test.assertTrue(test.getLevel().getFluidState(cell).isEmpty(), "Failure left water at " + cell);
        }
    }

    private record SingleBucket(ItemStack item, EntityType<?> type) {
    }

    public static final class CancelWaterPlacement {
        private final ServerPlayer player;
        private boolean called;

        CancelWaterPlacement(ServerPlayer player) {
            this.player = player;
        }

        @SubscribeEvent
        public void onPlace(BlockEvent.EntityPlaceEvent event) {
            if (event.getEntity() == player) {
                called = true;
                event.setCanceled(true);
            }
        }
    }

    public static final class CancelSecondSeaUrchin {
        private final BlockPos center;
        private int joins;

        CancelSecondSeaUrchin(BlockPos center) {
            this.center = center;
        }

        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof SeaUrchin urchin && urchin.fromBucket()
                    && urchin.blockPosition().equals(center) && ++joins == 2) {
                event.setCanceled(true);
            }
        }
    }
}

