package aquaticexpansion.industry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IndustryGameTests {
    private static final String BATCH = "industrial_supply";
    private static final String ROOM = "naval_mine_test";
    private static final BlockPos POS = new BlockPos(6, 3, 6);

    private static MachineEntity place(GameTestHelper t, boolean refinery) {
        t.setBlock(POS.below(), Blocks.REDSTONE_BLOCK);
        t.setBlock(POS.above(), Blocks.AIR);
        t.setBlock(POS, refinery ? ModBlocks.OIL_REFINERY.get() : ModBlocks.AIR_COMPRESSOR.get());
        return (MachineEntity) t.getBlockEntity(POS);
    }

    private static void run(MachineEntity m, int ticks) {
        var server = (ServerLevel) m.getLevel();
        for (int i = 0; i < ticks; i++) m.work(server);
    }

    private static MachineEntity reload(GameTestHelper t, MachineEntity m) {
        var level = t.getLevel();
        var tag = m.saveWithFullMetadata();
        var copy = BlockEntity.loadStatic(m.getBlockPos(), m.getBlockState(), tag);
        level.removeBlockEntity(m.getBlockPos());
        level.setBlockEntity(copy);
        return (MachineEntity) copy;
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void combustibleIceRunsThreeVanillaFurnaces(GameTestHelper t) {
        cook(t, POS, Blocks.FURNACE, Items.RAW_IRON, Items.IRON_INGOT, 6400);
        cook(t, POS.east(2), Blocks.BLAST_FURNACE, Items.RAW_IRON, Items.IRON_INGOT, 3200);
        cook(t, POS.west(2), Blocks.SMOKER, Items.COD, Items.COOKED_COD, 3200);
        t.succeed();
    }

    // Drive the real vanilla ticker to exhaustion with one more input than the fuel can cook.
    private static void cook(GameTestHelper t, BlockPos pos, Block block, Item input, Item output, int duration) {
        t.setBlock(pos, block);
        var level = t.getLevel();
        var furnace = (AbstractFurnaceBlockEntity) t.getBlockEntity(pos);
        var abs = furnace.getBlockPos();
        furnace.setItem(0, new ItemStack(input, 33));
        furnace.setItem(1, new ItemStack(ModItems.COMBUSTIBLE_ICE.get()));
        for (int tick = 1; tick <= duration + 201; tick++) {
            AbstractFurnaceBlockEntity.serverTick(level, abs, furnace.getBlockState(), furnace);
            if (tick == duration - 1) t.assertTrue(furnace.getItem(2).getCount() == 31, "Early completion " + block);
            if (tick == duration) t.assertTrue(furnace.getItem(2).getCount() == 32, "Late completion " + block);
        }
        t.assertTrue(furnace.getItem(0).getCount() == 1 && furnace.getItem(1).isEmpty()
                && furnace.getItem(2).is(output) && furnace.getItem(2).getCount() == 32
                && !furnace.getBlockState().getValue(BlockStateProperties.LIT), "Incorrect fuel yield " + block);
        System.out.println("Industrial fuel verified " + block + " ticks=" + duration + " output=" + furnace.getItem(2));
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void processingAndPause(GameTestHelper t) {
        var m = place(t, true);
        t.setBlock(POS.above(), Blocks.WATER);
        t.assertTrue(!m.canPlaceItem(0, new ItemStack(Items.STICK)) && m.signal() == 0, "Unexpected input");
        int total = 0;
        for (Item item : new Item[]{Items.CHARCOAL, Items.COAL, ModItems.COMBUSTIBLE_ICE.get()}) {
            m.setItem(0, new ItemStack(item));
            run(m, 99);
            t.assertTrue(m.progress() == 99 && m.oil() == total && m.getItem(0).is(item), "Early " + item);
            t.setBlock(POS.below(), Blocks.STONE);
            run(m, 5);
            t.assertTrue(!m.getBlockState().getValue(BlockStateProperties.LIT), "Unpowered machine lit");
            m = reload(t, m);
            t.assertTrue(m.progress() == 99 && m.oil() == total, "Lost progress at reload");
            t.setBlock(POS.below(), Blocks.REDSTONE_BLOCK);
            run(m, 1);
            total += item == Items.CHARCOAL ? 100 : item == Items.COAL ? 250 : 2500;
            t.assertTrue(m.progress() == 0 && m.oil() == total && m.isEmpty(), "Wrong yield " + item);
        }
        m.setItem(0, new ItemStack(Items.COAL));
        run(m, 99);
        m.setItem(0, new ItemStack(ModItems.COMBUSTIBLE_ICE.get()));
        run(m, 1);
        t.assertTrue(m.progress() == 1 && m.oil() == total, "Changed batch reused progress");
        m.removeItem(0, 1);
        t.assertTrue(m.progress() == 0, "Removed batch kept progress");
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void oilCapacityAndSimultaneousTransfer(GameTestHelper t) {
        var m = place(t, true);
        m.setItem(0, new ItemStack(ModItems.COMBUSTIBLE_ICE.get(), 13));
        run(m, 1201);
        t.assertTrue(m.oil() == 30000 && m.signal() == 15 && m.getItem(0).getCount() == 1
                && !m.getBlockState().getValue(BlockStateProperties.LIT), "Full tank overflow");
        m.setItem(1, new ItemStack(ModItems.FUEL_TANK.get()));
        run(m, 124);
        t.assertTrue(m.oil() == 27520 && m.progress() == 0, "Partial yield allowed");
        run(m, 101);
        t.assertTrue(m.oil() == 28000 && m.getItem(0).isEmpty()
                && Supply.FUEL.amount(m.getItem(1)) == 4500, "Concurrent oil not conserved");
        m = reload(t, m);
        run(m, 274);
        t.assertTrue(m.oil() == 22520 && Supply.FUEL.amount(m.getItem(1)) == 9980, "Not 499 ticks");
        run(m, 1);
        t.assertTrue(m.oil() == 22500 && m.signal() == 11 && Supply.FUEL.full(m.getItem(1)), "Not 500 ticks");
        run(m, 4);
        t.assertTrue(m.oil() == 22500 && !m.getBlockState().getValue(BlockStateProperties.LIT), "Idle drain");
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void compressorParallelAndBlocked(GameTestHelper t) {
        var m = place(t, false);
        for (int slot = 0; slot < 3; slot++) m.setItem(slot, new ItemStack(ModItems.OXYGEN_TANK.get()));
        t.assertTrue(m.signal() == 0, "Empty signal");
        run(m, 300);
        t.assertTrue(m.signal() == 8, "Half signal");
        for (Block cap : new Block[]{Blocks.WATER, Blocks.STONE}) {
            t.setBlock(POS.above(), cap);
            run(m, 50);
        }
        t.setBlock(POS.above(), Blocks.AIR);
        t.setBlock(POS.above(2), Blocks.STONE);
        t.setBlock(POS.below(), Blocks.STONE);
        run(m, 40);
        m = reload(t, m);
        t.setBlock(POS.below(), Blocks.REDSTONE_BLOCK);
        run(m, 299);
        for (int slot = 0; slot < 3; slot++) t.assertTrue(Supply.OXYGEN.amount(m.getItem(slot)) == 11980, "599 ticks");
        run(m, 1);
        t.assertTrue(m.signal() == 15, "Three tanks not full in 600 ticks");
        m.clearContent();
        m.setItem(1, new ItemStack(ModItems.OXYGEN_TANK.get()));
        run(m, 599);
        t.assertTrue(Supply.OXYGEN.amount(m.getItem(1)) == 11980, "Single tank rate");
        run(m, 1);
        t.assertTrue(Supply.OXYGEN.full(m.getItem(1)) && m.signal() == 5, "Single tank capacity");
        t.succeed();
    }

    // Allow enough server ticks for the real hoppers to transfer all three tanks.
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 80)
    public static void hopperAutomation(GameTestHelper t) {
        t.setBlock(POS, ModBlocks.OIL_REFINERY.get());
        var machine = (MachineEntity) t.getBlockEntity(POS);
        var top = hopper(t, POS.above(), Direction.DOWN);
        var input = hopper(t, POS.east(), Direction.WEST);
        var bottom = hopper(t, POS.below(), Direction.DOWN);
        top.setItem(0, new ItemStack(Items.COAL));
        var tank = new ItemStack(ModItems.FUEL_TANK.get());
        Supply.FUEL.fill(t.getLevel(), tank, 9999);
        input.setItem(0, tank);

        var air = POS.west(3);
        t.setBlock(air, ModBlocks.AIR_COMPRESSOR.get());
        var pump = (MachineEntity) t.getBlockEntity(air);
        var intake = hopper(t, air.above(), Direction.DOWN);
        var supply = hopper(t, air.west(), Direction.EAST);
        var out = hopper(t, air.below(), Direction.DOWN);
        intake.setItem(0, new ItemStack(ModItems.OXYGEN_TANK.get()));
        for (int slot = 0; slot < 3; slot++) {
            ItemStack bottle = new ItemStack(ModItems.OXYGEN_TANK.get());
            Supply.OXYGEN.fill(t.getLevel(), bottle, 11995);
            supply.setItem(slot, bottle);
        }
        t.runAfterDelay(30, () -> {
            t.assertTrue(top.isEmpty() && input.isEmpty() && bottom.isEmpty() && machine.getItem(0).is(Items.COAL)
                    && Supply.FUEL.amount(machine.getItem(1)) == 9999, "Oil hopper routing");
            t.assertTrue(!intake.isEmpty() && supply.isEmpty() && out.isEmpty(), "Air hopper routing");
            for (int i = 0; i < 3; i++) t.assertTrue(Supply.OXYGEN.amount(pump.getItem(i)) == 11995, "Slot " + i);
            // Recover the probe first. Otherwise breaking the top hopper can eject its
            // fourth tank into the side hopper and start another batch.
            ItemStack rejected = intake.removeItem(0, 1);
            t.assertTrue(Supply.OXYGEN.accepts(rejected) && Supply.OXYGEN.amount(rejected) == 0
                    && intake.isEmpty(), "Top probe was not retained intact");
            t.setBlock(air.above(), Blocks.AIR);
            t.setBlock(air.south(), Blocks.REDSTONE_BLOCK);
            machine.restoreOil(50);
            t.setBlock(POS.south(), Blocks.REDSTONE_BLOCK);
        });
        t.runAfterDelay(64, () -> {
            t.assertTrue(machine.getItem(1).isEmpty() && machine.oil() == 49 && Supply.FUEL.full(bottom.getItem(0)),
                    "Bottom hopper did not extract the full fuel tank");
            t.assertTrue(pump.isEmpty() && out.countItem(ModItems.OXYGEN_TANK.get()) == 3, "Oxygen extraction");
            for (int i = 0; i < 3; i++) t.assertTrue(Supply.OXYGEN.full(out.getItem(i)), "Partial auto extraction");
            t.succeed();
        });
    }

    private static net.minecraft.world.Container hopper(GameTestHelper t, BlockPos pos, Direction direction) {
        t.setBlock(pos, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, direction));
        return (net.minecraft.world.Container) t.getBlockEntity(pos);
    }

    private static FakePlayer player(GameTestHelper t) {
        var player = new FakePlayer(t.getLevel(), new GameProfile(UUID.randomUUID(), "supply-qa"));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(t.absolutePos(POS)).add(0, 0, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        return player;
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void twoMenusAndRecovery(GameTestHelper t) {
        var m = place(t, true);
        var a = player(t);
        var b = player(t);
        var menu = (MachineMenu) m.createMenu(1, a.getInventory(), a);
        var second = (MachineMenu) m.createMenu(2, b.getInventory(), b);
        m.setItem(0, new ItemStack(ModItems.COMBUSTIBLE_ICE.get(), 2));
        run(m, 100);
        m.setItem(1, new ItemStack(ModItems.FUEL_TANK.get()));
        run(m, 25);
        t.assertTrue(menu.oil() == 2000 && second.progress() == 25 && second.powered(), "Menu data stale");
        menu.quickMoveStack(a, 1);
        second.quickMoveStack(b, 1);
        t.assertTrue(a.getInventory().countItem(ModItems.FUEL_TANK.get()) == 1
                && b.getInventory().countItem(ModItems.FUEL_TANK.get()) == 0, "Shared slot duplicated");
        var inventory = a.getInventory();
        int slot = 0;
        while (slot < inventory.getContainerSize() && !Supply.FUEL.accepts(inventory.getItem(slot))) slot++;
        var removed = inventory.removeItemNoUpdate(slot);
        t.assertTrue(Supply.FUEL.amount(removed) == 500, "Partial fill not retained");
        m.setItem(1, removed);
        var pos = m.getBlockPos();
        t.assertTrue(a.gameMode.destroyBlock(pos), "Break denied");
        b.gameMode.destroyBlock(pos);
        t.assertTrue(!menu.stillValid(a) && !second.stillValid(b), "Stale menus");
        var drops = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1));
        int oil = 0, fuel = 0, raw = 0, machines = 0;
        ItemStack machine = ItemStack.EMPTY;
        for (ItemEntity entity : drops) {
            var stack = entity.getItem();
            if (stack.is(ModItems.OIL_REFINERY.get())) {
                machines += stack.getCount();
                machine = stack.copy();
                oil += Supply.recoveredOil(stack);
            }
            fuel += Supply.FUEL.amount(stack);
            if (stack.is(ModItems.COMBUSTIBLE_ICE.get())) raw += stack.getCount();
            entity.discard();
        }
        t.assertTrue(machines == 1 && raw == 1 && fuel == 500 && oil == 2000,
                "Recovery machines=" + machines + " input=" + raw + " tank=" + fuel + " oil=" + oil);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
        a.setItemInHand(InteractionHand.MAIN_HAND, machine);
        t.assertTrue(machine.useOn(new UseOnContext(a, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Re-place");
        var restored = (MachineEntity) t.getBlockEntity(POS);
        t.assertTrue(restored.isEmpty() && restored.oil() == 2000 && restored.progress() == 0, "Restored twice");
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void portsAndBounds(GameTestHelper t) {
        var m = place(t, true);
        var coal = new ItemStack(Items.COAL);
        var tank = new ItemStack(ModItems.FUEL_TANK.get());
        var top = new MachinePort(m, Direction.UP);
        var side = new MachinePort(m, Direction.NORTH);
        var bottom = new MachinePort(m, Direction.DOWN);
        t.assertTrue(top.insertItem(0, coal, true).isEmpty() && m.isEmpty(), "Simulation changed inventory");
        t.assertTrue(!top.isItemValid(0, tank) && !side.isItemValid(0, coal)
                && !bottom.isItemValid(0, tank) && !bottom.isItemValid(0, coal), "Restricted face accepted input");
        t.assertTrue(Supply.FUEL.fill(t.getLevel(), tank, Integer.MAX_VALUE) == 10000
                && !Supply.FUEL.consume(t.getLevel(), tank, 10001)
                && !Supply.FUEL.consume(t.getLevel(), tank, -1)
                && Supply.FUEL.consume(t.getLevel(), tank, 7), "Tank arithmetic");
        t.assertTrue(top.insertItem(0, coal, false).isEmpty() && side.insertItem(0, tank, false).isEmpty()
                && bottom.extractItem(0, 1, false).isEmpty(), "Partial tank extracted");
        run(m, 100);
        t.assertTrue(m.oil() == 243 && side.extractItem(0, 1, false).isEmpty()
                && Supply.FUEL.full(bottom.extractItem(0, 1, true))
                && Supply.FUEL.full(bottom.extractItem(0, 1, false))
                && bottom.extractItem(0, 1, false).isEmpty(), "Final transfer not conserved");
        t.assertTrue(!m.canPlaceItem(1, new ItemStack(ModItems.OXYGEN_TANK.get())), "Wrong tank");
        m = place(t, false);
        var airSide = new MachinePort(m, Direction.WEST);
        var airOut = new MachinePort(m, Direction.DOWN);
        t.assertTrue(m.getSlotsForFace(Direction.UP).length == 0 && !airSide.isItemValid(0, tank), "Air intake");
        for (int i = 0; i < 3; i++) {
            airSide.insertItem(i, new ItemStack(ModItems.OXYGEN_TANK.get()), false);
            t.assertTrue(airOut.extractItem(i, 1, false).isEmpty(), "Early oxygen extraction");
        }
        run(m, 600);
        for (int i = 0; i < 3; i++) t.assertTrue(Supply.OXYGEN.full(airOut.extractItem(i, 1, false)), "Air output");
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void emptyTankCrafts(GameTestHelper t) {
        var level = t.getLevel();
        for (boolean oil : new boolean[]{true, false}) {
            var grid = new TransientCraftingContainer(new CraftingMenu(0, player(t).getInventory()), 3, 3);
            String pattern = oil ? "CCCCBC C " : " G IBIIII";
            for (int i = 0; i < 9; i++) {
                Item item = switch (pattern.charAt(i)) {
                    case 'C' -> Items.COPPER_INGOT;
                    case 'B' -> Items.BUCKET;
                    case 'I' -> Items.IRON_INGOT;
                    case 'G' -> Items.GLASS_BOTTLE;
                    default -> Items.AIR;
                };
                grid.setItem(i, new ItemStack(item));
            }
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
            ItemStack result = recipe.assemble(grid, level.registryAccess());
            Supply supply = oil ? Supply.FUEL : Supply.OXYGEN;
            t.assertTrue(supply.accepts(result) && supply.amount(result) == 0 && !result.isDamageableItem()
                    && result.getMaxStackSize() == 1, "Tank recipe");
        }
        t.succeed();
    }
}
