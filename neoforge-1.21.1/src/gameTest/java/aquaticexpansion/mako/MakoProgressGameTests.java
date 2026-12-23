package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.advancements.AdvancementVisibilityEvaluator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MakoProgressGameTests {
    private static final String ROOM = "naval_mine_test", BATCH = "mako_01_progress";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name);
    }

    private static AdvancementHolder node(ServerPlayer p, String name) {
        return java.util.Objects.requireNonNull(p.server.getAdvancements().get(id(name)), name);
    }

    private static boolean done(ServerPlayer p, String name) {
        return p.getAdvancements().getOrStartProgress(node(p, name)).isDone();
    }

    private static boolean visible(ServerPlayer p) {
        // The isVisible convenience method reports completion anywhere in the tree.
        var challenge = node(p, "banzai");
        var shown = new java.util.HashSet<AdvancementHolder>();
        AdvancementVisibilityEvaluator.evaluateVisibility(p.server.getAdvancements().tree().get(challenge),
                a -> p.getAdvancements().getOrStartProgress(a.holder()).isDone(),
                (a, visible) -> { if (visible) shown.add(a.holder()); });
        return shown.contains(challenge);
    }

    private static ServerPlayer player(GameTestHelper t, MakoEntity m) {
        var p = aquaticexpansion.gametest.TestSupport.survivalPlayer(t.getLevel());
        p.moveTo(m.getX(), m.getY(), m.getZ(), 0, 0);
        p.initInventoryMenu();
        t.getLevel().addNewPlayer(p);
        for (int i = 0; i < 61; i++) p.tick();
        return p;
    }

    private static void close(ServerPlayer p) {
        p.getAdvancements().stopListening();
        p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }

    private static void give(ServerPlayer p, Item item) {
        p.getInventory().add(new ItemStack(item));
        p.inventoryMenu.broadcastChanges();
    }

    private static void check(GameTestHelper t, Item expected, Item... grid) {
        var result = MakoGameTests.craft(t, grid);
        t.assertTrue(result.is(expected) && result.getCount() == 1, "Recipe " + expected + " -> " + result);
        for (int i = 0; i < grid.length; i++) {
            var old = grid[i];
            grid[i] = old == Items.AIR ? Items.DIRT : Items.AIR;
            t.assertTrue(!MakoGameTests.craft(t, grid).is(expected), "Invalid slot " + i + " in " + expected);
            grid[i] = old;
        }
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoModuleCrafts(GameTestHelper t) {
        Item x = Items.AIR, iron = Items.IRON_INGOT, piston = Items.PISTON, block = Items.IRON_BLOCK;
        Item copper = Items.COPPER_INGOT, diamond = Items.DIAMOND, red = Items.REDSTONE;
        Item arm = ModItems.MAKO_STANDARD_ARM.get(), sea = ModItems.SEA_PLATINUM_INGOT.get();
        check(t, arm, iron,piston,iron, x,block,x, x,x,x);
        check(t, ModItems.MAKO_HYDRAULIC_CLAW_ARM.get(), iron,piston,iron, copper,arm,copper, x,piston,x);
        check(t, ModItems.MAKO_DRILL_ARM.get(), diamond,diamond,diamond, sea,arm,sea, x,red,x);
        check(t, ModItems.MAKO_ALLOY_BLADE_ARM.get(), x,sea,sea, x,sea,x, iron,arm,iron);
        check(t, ModItems.MAKO_ALLOY_BLADE_ARM.get(), sea,sea,x, x,sea,x, iron,arm,iron);
        check(t, ModItems.MAKO_AUTOCANNON_ARM.get(), block,Items.DISPENSER,block, sea,arm,sea, x,red,x);
        check(t, ModItems.MAKO_TURBO_THRUSTER.get(), sea,Items.REDSTONE_BLOCK,sea, piston,Items.BLAST_FURNACE,piston,
                Items.COPPER_BLOCK,x,Items.COPPER_BLOCK);
        check(t, ModItems.MAKO_ARMOR_PLATING.get(), sea,sea,sea, block,block,block, sea,sea,sea);
        check(t, ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get(), sea,sea,sea, Items.OBSIDIAN,Items.NETHERITE_INGOT,Items.OBSIDIAN, sea,sea,sea);
        t.assertTrue(MakoGameTests.craft(t, iron,block,iron, x,piston,x, x,x,x).isEmpty(), "Wrong layout");
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoBlueprintAndBook(GameTestHelper t) {
        var m = MakoGameTests.spawn(t);
        var p = player(t, m);
        try {
            t.assertTrue(!done(p, "future_technology") && !done(p, "apex_predator"), "Spawn granted progress");
            give(p, ModItems.CONTROL_CORE.get());
            give(p, ModItems.MAKO_CHASSIS.get());
            t.assertTrue(!done(p, "future_technology") && !done(p, "apex_predator"), "Chassis granted progress");
            give(p, ModItems.MAKO_BLUEPRINT.get());
            t.assertTrue(done(p, "future_technology") && !done(p, "thalassophobia"), "Independent blueprint trigger");
            give(p, Items.PISTON);
            give(p, ModItems.MAKO_STANDARD_ARM.get());
            give(p, ModItems.SEA_PLATINUM_INGOT.get());
            for (String module : List.of("standard_arm", "hydraulic_claw_arm", "drill_arm", "alloy_blade_arm",
                    "autocannon_arm", "turbo_thruster", "armor_plating", "fireproof_armor_plating")) {
                t.assertTrue(p.getRecipeBook().contains(id("mako_01_" + module)), "Missing book recipe " + module);
            }
        } finally {
            close(p);
        }
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoActivateAndDrill(GameTestHelper t) {
        MakoGameTests.terrain(t, 0);
        var m = MakoGameTests.spawn(t);
        var p = player(t, m);
        var level = t.getLevel();
        try {
            p.setShiftKeyDown(true);
            m.interact(p, HAND);
            t.assertTrue(p.containerMenu instanceof MakoMenu && !done(p, "apex_predator"), "Menu started hull");
            p.closeContainer();
            p.setShiftKeyDown(false);
            m.hurt(level.damageSources().generic(), 101);
            m.interact(p, HAND);
            t.assertTrue(m.hp() == 19 && !p.isPassenger() && !done(p, "apex_predator"), "19 HP started");
            m.healHull(1);
            m.interact(p, HAND);
            t.assertTrue(m.pilot() == p && done(p, "apex_predator") && !done(p, "future_technology"), "20 HP start");
            t.assertTrue(!visible(p), "Banzai visible before unlock");
            var at = m.blockPosition().offset(0, 3, 4);
            p.setItemInHand(HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            level.setBlockAndUpdate(at, ModBlocks.SEA_PLATINUM_ORE.get().defaultBlockState());
            t.assertTrue(p.gameMode.destroyBlock(at) && level.getBlockState(at).isAir(), "Manual mining fixture");
            give(p, ModItems.RAW_SEA_PLATINUM.get());
            give(p, ModItems.COMBUSTIBLE_ICE.get());
            t.assertTrue(!done(p, "deep_sea_operations"), "Pickup or normal mining counted");
            p.setItemInHand(HAND, ItemStack.EMPTY);
            m.bay().setItem(3, new ItemStack(ModItems.MAKO_DRILL_ARM.get()));
            var ctx = new MakoModule.Arm.Context(m, p, MakoModule.Mount.LEFT, m.bay().getItem(3));
            var work = new ArmWork();
            int now = 1;
            var guard = new MakoGameTests.ArmVeto(p);
            var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            level.setBlockAndUpdate(at, ModBlocks.COMBUSTIBLE_ICE_ORE.get().defaultBlockState());
            bus.register(guard);
            try {
                for (int n = 0; n < 80; n++) work.drill(ctx, ArmAim.trace(ctx, 4.5, false, true), false, now++);
                t.assertTrue(guard.mine && !level.getBlockState(at).isAir() && !done(p, "deep_sea_operations"),
                        "Protection bypassed");
            } finally {
                bus.unregister(guard);
            }
            for (var ore : List.of(Blocks.IRON_ORE, ModBlocks.SEA_PLATINUM_ORE.get(),
                    ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE.get(), ModBlocks.COMBUSTIBLE_ICE_ORE.get(),
                    ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get())) {
                level.setBlockAndUpdate(at, ore.defaultBlockState());
                for (int n = 0; n < 80 && !level.getBlockState(at).isAir(); n++)
                    work.drill(ctx, ArmAim.trace(ctx, 4.5, false, true), false, now++);
                t.assertTrue(level.getBlockState(at).isAir() && done(p, "deep_sea_operations") == (ore != Blocks.IRON_ORE),
                        "Drill credit " + ore);
                p.getAdvancements().revoke(node(p, "deep_sea_operations"), "completed");
            }
        } finally {
            close(p);
        }
        t.succeed();
    }

    private static void victims(GameTestHelper t, MakoEntity m, int count, int offset) {
        for (int i = 0; i < count; i++) {
            var mob = EntityType.ZOMBIE.create(t.getLevel());
            mob.setNoAi(true);
            mob.setHealth(1);
            mob.setPos(m.position().add(0, 2, offset));
            t.assertTrue(t.getLevel().addFreshEntity(mob), "Missing victim");
        }
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoBanzaiDistinctBlasts(GameTestHelper t) {
        MakoGameTests.terrain(t, 0);
        var level = t.getLevel();
        var m = MakoGameTests.spawn(t);
        var p = player(t, m);
        try {
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            for (int count : new int[]{5, 1, 7}) {
                if (count != 5) m = MakoGameTests.spawn(t);
                t.assertTrue(p.startRiding(m, true), "Board " + count);
                victims(t, m, count, 0);
                m.hurt(level.damageSources().generic(), 120);
                t.assertTrue(done(p, "banzai") == (count == 7), "Cross-blast or missing progress " + count);
            }
            t.assertTrue(!done(p, "apex_predator") && visible(p), "Independent challenge visibility");
        } finally {
            close(p);
        }
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoBanzaiChain(GameTestHelper t) {
        MakoGameTests.terrain(t, 0);
        var first = MakoGameTests.spawn(t);
        var second = MakoGameTests.spawn(t);
        second.setPos(first.position().add(0, 0, 4));
        var a = player(t, first);
        var b = player(t, second);
        try {
            t.assertTrue(a.startRiding(first, true) && b.startRiding(second, true), "Two drivers");
            second.hurt(t.getLevel().damageSources().generic(), 119);
            victims(t, first, 3, 0);
            victims(t, first, 3, 7);
            first.hurt(t.getLevel().damageSources().generic(), 120);
            t.assertTrue(!second.isAlive() && !done(a, "banzai") && !done(b, "banzai"), "Chain pooled kills");
        } finally {
            close(a);
            close(b);
        }
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoBanzaiLastPilot(GameTestHelper t) {
        MakoGameTests.terrain(t, 0);
        var m = MakoGameTests.spawn(t);
        var p = player(t, m);
        var other = player(t, m);
        try {
            other.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            p.setHealth(1);
            m.interact(p, HAND);
            int xp = p.totalExperience;
            victims(t, m, 6, 0);
            m.hurt(t.getLevel().damageSources().generic(), 120);
            t.assertTrue(p.isDeadOrDying() && done(p, "banzai") && visible(p) && p.totalExperience == xp + 100
                    && !done(other, "banzai") && !done(other, "apex_predator"), "Pilot death, reward or ownership");
            var empty = MakoGameTests.spawn(t);
            victims(t, empty, 6, 0);
            empty.hurt(t.getLevel().damageSources().generic(), 120);
            t.assertTrue(!done(other, "banzai"), "Empty hull awarded bystander");
        } finally {
            close(p);
            close(other);
        }
        t.succeed();
    }
}
