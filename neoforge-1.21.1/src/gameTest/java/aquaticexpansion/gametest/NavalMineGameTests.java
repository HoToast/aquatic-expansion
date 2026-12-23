package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.NavalMineBlock;
import aquaticexpansion.block.NavalMineBlock.Mode;
import aquaticexpansion.block.NavalMineBlockEntity;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NavalMineGameTests {
    private static final String ROOM = "naval_mine_test";
    private static final BlockPos MINE = new BlockPos(7, 3, 6);
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = ROOM)
    public static void placementAndChainRelease(GameTestHelper test) {
        var player = miner(test);
        test.setBlock(MINE.below(), Blocks.CHAIN);
        test.setBlock(MINE, Blocks.AIR);
        test.assertTrue(!place(test, player, MINE), "A mine cannot be placed in air above a chain");
        test.assertBlockPresent(Blocks.AIR, MINE);
        test.setBlock(MINE, Blocks.WATER);
        test.setBlock(MINE.above(), Blocks.WATER);
        test.setBlock(MINE.above(2), Blocks.AIR);
        test.assertTrue(place(test, player, MINE), "Water source placement failed");
        mode(test, MINE, Mode.ANCHORED);
        test.assertTrue(test.getBlockState(MINE).getFluidState().isSource(), "Mine must contain source water");
        test.runAfterDelay(16, () -> {
            mode(test, MINE, Mode.ANCHORED);
            test.setBlock(MINE.below(), Blocks.AIR);
            mode(test, MINE, Mode.RISING);
        });
        test.runAfterDelay(29, () -> {
            test.assertBlockPresent(Blocks.WATER, MINE);
            mode(test, MINE.above(), Mode.IDLE);
            test.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 100)
    public static void risesOnceAndRestoresWater(GameTestHelper test) {
        var player = miner(test);
        test.setBlock(MINE.below(), Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Z));
        waterColumn(test, MINE, 17);
        test.assertTrue(place(test, player, MINE), "Mine could not be placed in a water column");
        mode(test, MINE, Mode.RISING);
        int distance = savedTicks(test, MINE, "RiseRemaining");
        test.assertTrue(distance >= 1 && distance <= 15, "Rise outside 1–15: " + distance);
        test.runAfterDelay(4, () -> mode(test, MINE, Mode.RISING));
        test.runAfterDelay(5, () -> {
            test.assertBlockPresent(Blocks.WATER, MINE);
            mode(test, MINE.above(), distance == 1 ? Mode.IDLE : Mode.RISING);
        });
        test.runAfterDelay(82, () -> {
            mode(test, MINE.above(distance), Mode.IDLE);
            for (int i = 0; i < 17; i++) {
                if (i != distance) {
                    test.assertBlockPresent(Blocks.WATER, MINE.above(i));
                }
                test.assertTrue(test.getBlockState(MINE.above(i)).getFluidState().isSource(), "Lost water at height " + i);
            }
            test.assertTrue(drops(test, MINE).isEmpty(), "Rising produced a mine item");
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void flowingWaterIsContainedAndRestored(GameTestHelper test) {
        var level = test.getLevel();
        var player = miner(test);
        var stream = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1);
        var destination = MINE.above();
        test.setBlock(MINE.below(), Blocks.STONE);
        test.setBlock(MINE, Blocks.WATER);
        test.setBlock(MINE.east(), Blocks.STONE);
        test.setBlock(destination.east(), Blocks.WATER);
        test.setBlock(destination, stream);
        test.setBlock(destination.above(), Blocks.AIR);
        level.scheduleTick(test.absolutePos(destination), Fluids.FLOWING_WATER, 7);
        test.assertTrue(place(test, player, MINE), "Could not place mine below a stream");
        test.runAfterDelay(12, () -> {
            mode(test, destination, Mode.IDLE);
            test.assertBlockPresent(Blocks.WATER, MINE);
            test.assertTrue(test.getBlockState(destination).getFluidState().equals(stream.getFluidState()),
                    "The mine converted flowing water into a source");
            player.setItemInHand(HAND, silk(test, Items.IRON_PICKAXE.getDefaultInstance()));
            test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(destination)),
                    "Mine in flowing water could not be recovered");
            test.assertTrue(test.getBlockState(destination).equals(stream), "Recovery changed the original flow level");
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void stopsAtObstructionAndSurface(GameTestHelper test) {
        var player = miner(test);
        BlockPos surface = MINE.east(3);
        var slab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true);
        for (BlockPos pos : List.of(MINE, surface)) {
            test.setBlock(pos.below(), Blocks.STONE);
            test.setBlock(pos, Blocks.WATER);
            test.setBlock(pos.above(), pos.equals(MINE) ? slab : Blocks.AIR.defaultBlockState());
            test.assertTrue(place(test, player, pos), "Could not place mine below stop condition");
        }
        test.runAfterDelay(12, () -> {
            mode(test, MINE, Mode.IDLE);
            mode(test, surface, Mode.IDLE);
            test.assertTrue(test.getBlockState(MINE.above()).equals(slab), "Rise replaced a waterlogged obstacle");
            test.assertBlockPresent(Blocks.AIR, surface.above());
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void contactsUseIndividualMaximumHealth(GameTestHelper test) {
        anchored(test, MINE);
        Vec3 center = center(test, MINE);
        var level = test.getLevel();
        for (int i = 0; i < 4; i++) {
            var cod = EntityType.COD.create(level);
            cod.setNoAi(true);
            cod.setNoGravity(true);
            cod.setPos(center.x + 0.12 * i, center.y, center.z);
            level.addFreshEntity(cod);
            cod.move(MoverType.SELF, new Vec3(0, 0.02, 0));
        }
        var below = cow(test, center.add(-0.9, -0.25, 0), 59);
        below.setHealth(1);
        below.move(MoverType.SELF, new Vec3(0.4, 0, 0));
        test.runAfterDelay(4, () -> {
            mode(test, MINE, Mode.ANCHORED);
            below.discard();
            var enough = cow(test, center.add(-0.9, -0.25, 0), 60);
            enough.setHealth(1);
            enough.move(MoverType.SELF, new Vec3(0.4, 0, 0));
        });
        test.runAfterDelay(8, () -> {
            mode(test, MINE, Mode.WARNING);
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void miningArmsOnceAndWarnsForTwentyTicks(GameTestHelper test) {
        anchored(test, MINE);
        var player = miner(test);
        var other = miner(test);
        var pos = test.absolutePos(MINE);
        Vec3 origin = Vec3.atBottomCenterOf(pos.south());
        player.setPos(origin.x, origin.y, origin.z);
        player.gameMode.handleBlockBreakAction(pos, Action.START_DESTROY_BLOCK, Direction.SOUTH,
                test.getLevel().getMaxBuildHeight(), 0);
        mode(test, MINE, Mode.ANCHORED);
        var sound = new WarningSound(test.getLevel(), Vec3.atCenterOf(pos));
        NeoForge.EVENT_BUS.register(sound);
        try {
            player.gameMode.destroyBlock(pos);
            mode(test, MINE, Mode.WARNING);
            test.assertTrue(savedTicks(test, MINE, "WarningRemaining") == 20 && test.getBlockState(MINE).getValue(NavalMineBlock.LIT),
                    "Entry must sync a lit light and a 20-tick fuse");
            other.gameMode.destroyBlock(pos);
            test.assertTrue(sound.plays == 1, "Two completed breaks emitted " + sound.plays + " warnings");
        } finally {
            NeoForge.EVENT_BUS.unregister(sound);
        }
        test.runAfterDelay(5, () -> {
            mode(test, MINE, Mode.WARNING);
            test.assertTrue(!test.getBlockState(MINE).getValue(NavalMineBlock.LIT)
                            && savedTicks(test, MINE, "WarningRemaining") == 15,
                    "First flash must sync after five ticks while the mine stays armed");
            other.setItemInHand(HAND, silk(test, Items.IRON_PICKAXE.getDefaultInstance()));
            other.gameMode.destroyBlock(pos);
            mode(test, MINE, Mode.WARNING);
            test.assertTrue(drops(test, MINE).isEmpty(), "Silk Touch recovered an armed mine");
        });
        test.runAfterDelay(19, () -> {
            mode(test, MINE, Mode.WARNING);
            test.assertTrue(savedTicks(test, MINE, "WarningRemaining") == 1, "A second hit altered the fuse");
        });
        test.runAfterDelay(20, () -> {
            test.assertBlockPresent(Blocks.WATER, MINE);
            test.assertBlockPresent(Blocks.CHAIN, MINE.below());
            test.assertTrue(drops(test, MINE).isEmpty(), "Explosion produced a mine item");
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void silkTouchRecoveryIsSingleAndRequiresCorrectTool(GameTestHelper test) {
        var player = miner(test);
        var other = miner(test);
        BlockPos wrongTool = MINE.east(3);
        anchored(test, MINE);
        anchored(test, wrongTool);
        player.setItemInHand(HAND, silk(test, Items.IRON_PICKAXE.getDefaultInstance()));
        other.setItemInHand(HAND, silk(test, Items.DIAMOND_PICKAXE.getDefaultInstance()));
        test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(MINE)), "Valid Silk Touch pickaxe did not recover the mine");
        other.gameMode.destroyBlock(test.absolutePos(MINE));
        test.assertBlockPresent(Blocks.WATER, MINE);
        var recovered = drops(test, MINE);
        test.assertTrue(recovered.size() == 1 && recovered.get(0).getItem().getCount() == 1,
                "Two players must recover exactly one mine");
        recovered.forEach(Entity::discard);
        player.setItemInHand(HAND, silk(test, Items.DIAMOND_AXE.getDefaultInstance()));
        player.gameMode.destroyBlock(test.absolutePos(wrongTool));
        mode(test, wrongTool, Mode.WARNING);
        test.assertTrue(drops(test, wrongTool).isEmpty(), "Silk Touch on an ineffective tool recovered the mine");
        test.succeed();
    }

    @GameTest(template = ROOM)
    public static void realProjectilesMakeDirectContact(GameTestHelper test) {
        var level = test.getLevel();
        var shots = List.of(EntityType.ARROW.create(level), EntityType.TRIDENT.create(level),
                new HarpoonProjectile(level, Vec3.ZERO, new ItemStack(ModItems.harpoon(HarpoonVariant.IRON))),
                ModEntityTypes.GRAPESHOT_PROJECTILE.get().create(level), ModEntityTypes.SLUG_PROJECTILE.get().create(level));
        for (int i = 0; i < shots.size(); i++) {
            BlockPos pos = MINE.south(i * 2);
            anchored(test, pos);
            test.setBlock(pos.west(), Blocks.WATER);
            test.setBlock(pos.west(2), Blocks.WATER);
            Vec3 start = center(test, pos).add(-1.25, 0, 0);
            var shot = shots.get(i);
            shot.setPos(start.x, start.y, start.z);
            shot.setNoGravity(true);
            shot.setDeltaMovement(1.3, 0, 0);
            test.assertTrue(level.addFreshEntity(shot), "Could not spawn " + shot.getType());
        }
        test.runAfterDelay(4, () -> {
            for (int i = 0; i < shots.size(); i++) {
                BlockPos pos = MINE.south(i * 2);
                test.assertTrue(test.getBlockState(pos).getValue(NavalMineBlock.MODE) == Mode.WARNING,
                        "Direct hit did not arm the mine: " + shots.get(i).getType());
            }
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void scalesDamageAndRadiusUnderwaterWithoutTerrainDamage(GameTestHelper test) {
        anchored(test, MINE);
        Vec3 center = center(test, MINE);
        for (BlockPos pos : BlockPos.betweenClosed(MINE.offset(-6, 0, -3), MINE.offset(6, 2, 3))) {
            if (!pos.equals(MINE)) test.setBlock(pos, Blocks.WATER);
        }
        for (BlockPos pos : BlockPos.betweenClosed(MINE.offset(-1, 0, 1), MINE.offset(1, 2, 1))) {
            test.setBlock(pos, Blocks.STONE);
        }
        test.setBlock(MINE.north(3), Blocks.TNT);
        miner(test).gameMode.destroyBlock(test.absolutePos(MINE));
        var close = cow(test, center.add(0.02, 0, 0), 59);
        var mid = cow(test, center.add(8.0 / 3.0, 0, 0), 59);
        var nearEdge = cow(test, center.add(5.2, 0, 0), 59);
        var beyond = cow(test, center.add(-5.5, 0, 0), 59);
        var shielded = cow(test, center.add(0, 0, 2.6), 59);
        for (Cow probe : List.of(close, mid, nearEdge, beyond, shielded)) {
            probe.noPhysics = true;
        }
        test.runAfterDelay(21, () -> {
            test.assertTrue(Math.abs(close.getHealth() - (59 - 38)) < 0.8, "Center damage was " + (59 - close.getHealth()));
            test.assertTrue(Math.abs(mid.getHealth() - (59 - 22 * 2.0 / 3.0)) < 0.9,
                    "Half-radius damage was " + (59 - mid.getHealth()));
            test.assertTrue(nearEdge.getHealth() < 59 && beyond.getHealth() == 59, "Incorrect cutoff near 5⅓ blocks");
            test.assertTrue(shielded.getHealth() == 59, "Stone wall failed to shield the blast");
            test.assertTrue(mid.getLastDamageSource() != null && mid.getLastDamageSource().is(DamageTypes.EXPLOSION),
                    "Blast damage was not an explosion");
            test.assertBlockPresent(Blocks.CHAIN, MINE.below());
            test.assertBlockPresent(Blocks.STONE, MINE.south());
            test.assertBlockPresent(Blocks.TNT, MINE.north(3));
            test.assertBlockPresent(Blocks.WATER, MINE);
            test.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 75)
    public static void chainsUseSeparateFusesAndRespectRadius(GameTestHelper test) {
        BlockPos second = MINE.east(5);
        BlockPos third = second.east(5);
        BlockPos outside = MINE.south(6);
        for (BlockPos pos : List.of(MINE, second, third, outside)) anchored(test, pos);
        miner(test).gameMode.destroyBlock(test.absolutePos(MINE));
        test.runAfterDelay(19, () -> {
            mode(test, second, Mode.ANCHORED);
            mode(test, third, Mode.ANCHORED);
        });
        test.runAfterDelay(20, () -> {
            test.assertBlockPresent(Blocks.WATER, MINE);
            mode(test, second, Mode.WARNING);
            mode(test, third, Mode.ANCHORED);
        });
        test.runAfterDelay(40, () -> {
            test.assertBlockPresent(Blocks.WATER, second);
            mode(test, third, Mode.WARNING);
        });
        test.runAfterDelay(60, () -> {
            mode(test, outside, Mode.ANCHORED);
            test.assertBlockPresent(Blocks.WATER, third);
            test.assertTrue(drops(test, second).isEmpty(), "Chain reaction dropped a mine");
            test.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 100)
    public static void savedFuseAndRiseResumeWithTheirRemainingTicks(GameTestHelper test) {
        var player = miner(test);
        BlockPos floating = MINE.east(7);
        anchored(test, MINE);
        test.setBlock(floating.below(), Blocks.STONE);
        waterColumn(test, floating, 17);
        test.assertTrue(place(test, player, floating), "Could not place the floating mine");
        int height = savedTicks(test, floating, "RiseRemaining");
        player.gameMode.destroyBlock(test.absolutePos(MINE));
        test.runAfterDelay(2, () -> {
            test.assertTrue(savedTicks(test, MINE, "WarningRemaining") == 18, "Fuse had not counted down before saving");
            reloadBlockEntity(test, MINE);
            reloadBlockEntity(test, floating);
            test.assertTrue(savedTicks(test, MINE, "WarningRemaining") == 18, "Reload reset the warning");
            test.assertTrue(savedTicks(test, floating, "TicksUntilRise") == 3, "Reload reset the rise interval");
            test.assertTrue(savedTicks(test, floating, "RiseRemaining") == height, "Reload changed the random rise budget");
        });
        test.runAfterDelay(5, () -> test.assertBlockPresent(Blocks.WATER, floating));
        test.runAfterDelay(19, () -> mode(test, MINE, Mode.WARNING));
        test.runAfterDelay(20, () -> test.assertBlockPresent(Blocks.WATER, MINE));
        test.runAfterDelay(82, () -> {
            mode(test, floating.above(height), Mode.IDLE);
            test.succeed();
        });
    }

    @GameTest(template = ROOM)
    public static void recipeAndCreativeTab(GameTestHelper test) {
        var level = test.getLevel();
        var menu = new CraftingMenu(0, miner(test).getInventory());
        var grid = new TransientCraftingContainer(menu, 3, 3);
        for (int slot = 0; slot < 9; slot++) {
            grid.setItem(slot, new ItemStack(slot == 4 ? Items.TNT : slot % 3 == 1 ? Items.REDSTONE_TORCH : Items.IRON_INGOT));
        }
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
        ItemStack result = recipe.value().assemble(grid.asCraftInput(), level.registryAccess());
        test.assertTrue(recipe.id().equals(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "naval_mine"))
                        && result.is(ModItems.NAVAL_MINE.get()) && result.getCount() == 3,
                "The recipe must craft three naval mines");
        grid.setItem(1, new ItemStack(Items.REDSTONE));
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "Recipe must use redstone torches");
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.REDSTONE_BLOCKS);
        test.assertTrue(tab.getDisplayItems().stream().filter(stack -> stack.is(ModItems.NAVAL_MINE.get())).count() == 1,
                "Redstone Blocks must contain exactly one naval mine entry");
        test.succeed();
    }

    private static FakePlayer miner(GameTestHelper test) {
        FakePlayer player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "mine-qa"));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setItemInHand(HAND, new ItemStack(Items.IRON_PICKAXE));
        return player;
    }

    private static boolean place(GameTestHelper test, FakePlayer player, BlockPos mine) {
        BlockPos support = test.absolutePos(mine.below());
        var stack = new ItemStack(ModItems.NAVAL_MINE.get());
        player.setItemInHand(HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
        boolean placed = stack.useOn(new UseOnContext(player, HAND, hit)).consumesAction();
        player.setItemInHand(HAND, new ItemStack(Items.IRON_PICKAXE));
        return placed;
    }

    private static void anchored(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos.below(), Blocks.CHAIN);
        test.setBlock(pos, Blocks.WATER);
        test.assertTrue(place(test, miner(test), pos), "Could not place anchored mine at " + pos);
        mode(test, pos, Mode.ANCHORED);
    }

    private static void waterColumn(GameTestHelper test, BlockPos base, int height) {
        for (int i = 0; i < height; i++) {
            test.setBlock(base.above(i), Blocks.WATER);
        }
    }

    private static void mode(GameTestHelper test, BlockPos pos, Mode expected) {
        var state = test.getBlockState(pos);
        test.assertTrue(state.is(ModBlocks.NAVAL_MINE.get()) && state.getValue(NavalMineBlock.MODE) == expected,
                "Expected " + expected + " mine at " + pos + ", found " + state);
    }

    private static int savedTicks(GameTestHelper test, BlockPos pos, String key) {
        var mine = (NavalMineBlockEntity) test.getLevel().getBlockEntity(test.absolutePos(pos));
        return mine.getUpdateTag(test.getLevel().registryAccess()).getInt(key);
    }

    private static void reloadBlockEntity(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        var absolute = test.absolutePos(pos);
        var original = level.getBlockEntity(absolute);
        var tag = original.saveWithFullMetadata(level.registryAccess());
        var replacement = BlockEntity.loadStatic(absolute, level.getBlockState(absolute), tag, level.registryAccess());
        test.assertTrue(replacement instanceof NavalMineBlockEntity, "Mine NBT could not be loaded");
        level.setBlockEntity(replacement);
    }

    private static ItemStack silk(GameTestHelper test, ItemStack tool) {
        tool.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SILK_TOUCH), 1);
        return tool;
    }

    private static Vec3 center(GameTestHelper test, BlockPos relative) {
        return Vec3.atCenterOf(test.absolutePos(relative));
    }

    private static Cow cow(GameTestHelper test, Vec3 pos, float maxHealth) {
        var level = test.getLevel();
        Cow cow = EntityType.COW.create(level);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHealth);
        cow.setHealth(maxHealth);
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.setPos(pos.x, pos.y, pos.z);
        level.addFreshEntity(cow);
        return cow;
    }

    private static List<ItemEntity> drops(GameTestHelper test, BlockPos pos) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(pos)).inflate(2),
                drop -> drop.getItem().is(ModItems.NAVAL_MINE.get()));
    }

    public static final class WarningSound {
        private final ServerLevel level;
        private final Vec3 position;
        private int plays;

        WarningSound(ServerLevel level, Vec3 position) {
            this.level = level;
            this.position = position;
        }

        @SubscribeEvent
        public void onSound(PlayLevelSoundEvent.AtPosition event) {
            if (event.getLevel() == level && position.equals(event.getPosition())
                    && event.getSound() != null && event.getSound().value() == ModSoundEvents.NAVAL_MINE_WARNING.get()) {
                plays++;
            }
        }
    }
}
