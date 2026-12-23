package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.OceanPressure;
import aquaticexpansion.industry.Supply;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.mako.MakoModule.Mount;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MakoGameTests {
    private static final String ROOM = "naval_mine_test", BATCH = "mako_01";
    private static final String WRECK = "mako_01_wreck";

    static ItemStack craft(GameTestHelper t, net.minecraft.world.item.Item... items) {
        var level = t.getLevel();
        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(
                new net.minecraft.world.inventory.CraftingMenu(0, player(t).getInventory()), 3, 3);
        for (int i = 0; i < 9; i++) grid.setItem(i, new ItemStack(items[i]));
        var input = grid.asCraftInput();
        var match = level.getRecipeManager().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level);
        if (match.isEmpty()) return ItemStack.EMPTY;
        var recipe = match.get().value();
        t.assertTrue(recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "Ingredient returned");
        return recipe.assemble(input, level.registryAccess());
    }

    @GameTest(template = ROOM, batch = WRECK)
    public static void makoFabrication(GameTestHelper t) {
        var blueprint = ModItems.MAKO_BLUEPRINT.get();
        var core = ModItems.CONTROL_CORE.get();
        t.assertTrue(new ItemStack(blueprint).getMaxStackSize() == 1 && new ItemStack(core).getMaxStackSize() == 1,
                "Stack limits");
        for (var plate : java.util.List.of(Items.LIGHT_WEIGHTED_PRESSURE_PLATE, Items.HEAVY_WEIGHTED_PRESSURE_PLATE,
                Items.OAK_PRESSURE_PLATE, Items.STONE_PRESSURE_PLATE)) {
            var result = craft(t, Items.REDSTONE_TORCH, Items.COMPARATOR, Items.REDSTONE_TORCH,
                    Items.LEVER, blueprint, Items.LEVER, Items.OAK_BUTTON, plate, Items.STONE_BUTTON);
            boolean valid = plate == Items.LIGHT_WEIGHTED_PRESSURE_PLATE || plate == Items.HEAVY_WEIGHTED_PRESSURE_PLATE;
            t.assertTrue(valid ? result.is(core) && result.getCount() == 1 : result.isEmpty(), "Plate " + plate);
        }
        var ingot = ModItems.SEA_PLATINUM_INGOT.get();
        var block = ModItems.SEA_PLATINUM_BLOCK.get();
        var result = craft(t, ingot, Items.GLASS, ingot, ingot, core, ingot, ingot, block, ingot);
        t.assertTrue(result.is(ModItems.MAKO_CHASSIS.get()) && result.getCount() == 1, "Chassis recipe");
        var m = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        m.unpack(ChassisItem.state(result));
        t.assertTrue(m.hp() == 120 && m.bay().isEmpty(), "Preloaded chassis");
        m.unpack(ChassisItem.state(ChassisItem.pack(m, true).copy()));
        m.unpack(ChassisItem.state(ChassisItem.pack(m, false)));
        t.assertTrue(m.hp() == 1 && !player(t).startRiding(m), "Wreck HP lost");
        t.assertTrue(craft(t, ingot, Items.GLASS, ingot, ingot, result.getItem(), ingot, ingot, block, ingot)
                .isEmpty(), "Wreck recycled into free HP");
        t.succeed();
    }

    @GameTest(template = ROOM, batch = WRECK)
    public static void makoEmergencyThreshold(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = pilot(t, m);
        m.hurt(t.getLevel().damageSources().generic(), 100);
        t.assertTrue(m.hp() == 20 && !m.emergency(), "False alarm at 20");
        m.hurt(t.getLevel().damageSources().generic(), 1);
        var pos = m.position();
        drive(m, p, MakoDrive.FORWARD, 4);
        t.assertTrue(m.pilot() == p && m.emergency() && m.distanceToSqr(pos) > 0, "Stopped at 19");
        m.bay().removeItem(0, 1);
        t.assertTrue(m.fuel() == 0 && m.emergency(), "Alarm requires fuel");
        m.healHull(1);
        t.assertTrue(!m.emergency() && MakoEntity.damageStage(m.hp()) == 3, "Alarm after repair");
        done(t, m);
    }

    private static void blastRange(GameTestHelper t, boolean wet) {
        terrain(t, wet ? 6 : 0);
        var m = spawn(t);
        var center = m.position().add(0, 2.5, 0);
        var samples = new java.util.ArrayList<net.minecraft.world.entity.animal.Cow>();
        for (int z : new int[]{0, 3, 6, 7}) {
            var cow = dummy(m, 0, z);
            cow.setPos(center.add(0, -cow.getBbHeight() / 2, z));
            samples.add(cow);
        }
        var wall = t.absolutePos(ORIGIN).above(2).relative(Direction.SOUTH, 1);
        m.hurt(t.getLevel().damageSources().generic(), 120);
        int i = 0;
        for (float expected : new float[]{30, 15, 0, 0}) {
            var cow = samples.get(i++);
            near(t, "Blast @" + i, 100 - cow.getHealth(), expected);
            if (expected > 0) t.assertTrue(cow.getLastDamageSource().is(MakoBlast.TYPE)
                    && cow.getLastDamageSource().is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                    && cow.getDeltaMovement().length() > 0, "Wrong type or missing knockback");
            cow.discard();
        }
        t.assertTrue(t.getLevel().getBlockState(wall).is(wet ? Blocks.WATER : Blocks.AIR), "Water or air changed");
        System.out.println("MAKO wreck wet=" + wet + " damage " + samples.stream().map(c -> 100-c.getHealth()).toList());
        t.succeed();
    }

    @GameTest(template = ROOM, batch = WRECK)
    public static void makoBlastLand(GameTestHelper t) { blastRange(t, false); }

    @GameTest(template = ROOM, batch = WRECK)
    public static void makoBlastSubmerged(GameTestHelper t) { blastRange(t, true); }

    @GameTest(template = ROOM, batch = WRECK)
    public static void makoBlastCover(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var cow = dummy(m, 0, 4);
        for (int x = 5; x <= 7; x++) for (int y = 2; y <= 7; y++)
            t.setBlock(new BlockPos(x, y, 5), Blocks.GLASS);
        var witness = dummy(m, 1, 0);
        m.hurt(t.getLevel().damageSources().generic(), 120);
        t.assertTrue(cow.getHealth() == 100 && witness.getHealth() < 100, "Incorrect cover");
        for (int x = 5; x <= 7; x++) for (int y = 2; y <= 7; y++)
            t.assertTrue(t.getLevel().getBlockState(t.absolutePos(new BlockPos(x, y, 5))).is(Blocks.GLASS), "Wall lost");
        cow.discard();
        witness.discard();
        t.succeed();
    }

    public static final class Reporter {
        final java.util.List<MakoBlast.Report> reports = new java.util.ArrayList<>();
        @net.neoforged.bus.api.SubscribeEvent
        public void record(MakoBlast.Resolved e) { reports.add(e.result); }
    }

    @GameTest(template = ROOM, batch = WRECK)
    public static void makoChainReport(GameTestHelper t) {
        terrain(t, 0);
        var a = spawn(t);
        var p = pilot(t, a);
        var b = spawn(t);
        b.setPos(a.position().add(0, 0, 4));
        b.hurt(t.getLevel().damageSources().generic(), 119);
        var targets = new java.util.ArrayList<net.minecraft.world.entity.LivingEntity>();
        for (int i = 0; i < 7; i++) {
            var zombie = EntityType.ZOMBIE.create(t.getLevel());
            zombie.setNoAi(true);
            zombie.setPos(a.position().add(0, 2, i == 6 ? 7 : 0));
            zombie.setHealth(1);
            t.getLevel().addFreshEntity(zombie);
            targets.add(zombie);
        }
        var passive = dummy(a, 1, 0);
        passive.setHealth(1);
        targets.add(passive);
        var survivor = dummy(a, 0, 2);
        var neutral = EntityType.ENDERMAN.create(t.getLevel());
        t.assertTrue(!MakoBlast.hostile(neutral) && !MakoBlast.hostile(p), "Neutral or player counted");
        var listener = new Reporter();
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.register(listener);
        try {
            a.hurt(t.getLevel().damageSources().generic(), 120);
            a.recoverHull();
            b.hurt(t.getLevel().damageSources().generic(), 120);
            var intact = spawn(t);
            intact.recoverHull();
            t.assertTrue(listener.reports.size() == 2 && !a.isAlive() && !b.isAlive(), "Duplicate blasts");
            var first = listener.reports.get(0);
            var second = listener.reports.get(1);
            System.out.println("MAKO wreck reports " + listener.reports);
            t.assertTrue(first.driver().orElseThrow().equals(p.getUUID()) && second.driver().isEmpty()
                    && !first.id().equals(second.id()) && first.hostiles() == 6 && second.hostiles() == 1
                    && first.kills().contains(passive.getUUID()) && !first.kills().contains(survivor.getUUID())
                    && java.util.Collections.disjoint(first.kills(), second.kills()), "Wrong kill attribution");
            int frames = 0, fuel = 0, air = 0;
            for (var e : t.getLevel().getEntitiesOfClass(ItemEntity.class, a.getBoundingBox().inflate(5))) {
                var stack = e.getItem();
                if (stack.is(ModItems.MAKO_CHASSIS.get())) frames += stack.getCount();
                fuel += Supply.FUEL.amount(stack);
                air += Supply.OXYGEN.amount(stack);
            }
            t.assertTrue(frames == 3 && fuel == 30000 && air == 36000, "Chain loot");
        } finally {
            bus.unregister(listener);
            survivor.discard();
            targets.forEach(net.minecraft.world.entity.Entity::discard);
        }
        t.succeed();
    }

    private static final String ARMOR_BATCH = "mako_01_armor";
    private static final BlockPos ORIGIN = new BlockPos(6, 2, 3);
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static Player player(GameTestHelper t) {
        var p = t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.getAbilities().instabuild = false;
        p.getAbilities().invulnerable = false;
        p.setPos(Vec3.atBottomCenterOf(t.absolutePos(ORIGIN)).add(3, 0, 0));
        return p;
    }

    static void terrain(GameTestHelper t, int depth) {
        terrain(t, depth, Blocks.WATER);
    }

    private static void terrain(GameTestHelper t, int depth, net.minecraft.world.level.block.Block liquid) {
        for (int x = 4; x <= 8; x++) for (int z = 1; z <= 11; z++) {
            t.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 10; y++)
                t.setBlock(new BlockPos(x, y, z), y < 2 + depth ? liquid : Blocks.AIR);
        }
    }

    static MakoEntity spawn(GameTestHelper t) {
        var m = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        m.setPos(Vec3.atBottomCenterOf(t.absolutePos(ORIGIN)));
        t.assertTrue(t.getLevel().addFreshEntity(m), "Could not spawn chassis");
        var f = new ItemStack(ModItems.FUEL_TANK.get());
        var o = new ItemStack(ModItems.OXYGEN_TANK.get());
        Supply.FUEL.fill(t.getLevel(), f, 10000);
        Supply.OXYGEN.fill(t.getLevel(), o, 12000);
        m.bay().setItem(0, f);
        m.bay().setItem(1, o);
        return m;
    }

    private static Player pilot(GameTestHelper t, MakoEntity m) {
        var p = player(t);
        t.assertTrue(p.startRiding(m), "Pilot rejected");
        p.setYRot(0);
        return p;
    }

    private static void drive(MakoEntity m, Player p, int keys, int ticks) {
        for (int i = 0; i < ticks; i++) {
            new DriveInput(m.getId(), keys).receive(p);
            m.tick();
        }
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoLightAuthority(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var a = pilot(t, m);
        var b = player(t);
        var on = new DriveInput(m.getId(), MakoDrive.LIGHTS_ON);
        var off = new DriveInput(m.getId(), MakoDrive.LIGHTS_OFF);
        on.receive(b);
        new DriveInput(m.getId() + 1, MakoDrive.LIGHTS_ON).receive(a);
        new DriveInput(m.getId(), 255).receive(a);
        t.assertTrue(!m.searchlights(), "Unauthorized searchlights");
        on.receive(a);
        on.receive(a);
        off.receive(b);
        t.assertTrue(m.searchlights(), "Duplicate ON or foreign OFF changed the lamps");
        a.setYRot(-23.5F);
        a.setXRot(-13);
        m.tick();
        t.assertTrue(m.lampYaw() == 336.5F && m.lampPitch() == -13, "Stationary aim not replicated");
        a.setXRot(9);
        m.tick();
        t.assertTrue(m.lampPitch() == 9, "Pitch-only movement not replicated");
        off.receive(a);
        t.assertTrue(!m.searchlights(), "OFF ignored");
        on.receive(a);
        a.stopRiding();
        t.assertTrue(!m.searchlights() && b.startRiding(m), "Lamps left on after dismount");
        on.receive(a);
        t.assertTrue(!m.searchlights(), "Former driver operated the lamps");
        on.receive(b);
        t.assertTrue(m.searchlights(), "Second driver could not enable the lamps");
        var stack = m.bay().removeItem(0, 1);
        on.receive(b);
        t.assertTrue(!m.searchlights(), "Empty bay powered the lamps");
        Supply.FUEL.consume(t.getLevel(), stack, 9999);
        m.bay().setItem(0, stack);
        t.assertTrue(!m.searchlights(), "Refuelling turned on the lamps");
        on.receive(b);
        b.setYRot(0);
        m.tick();
        drive(m, b, MakoDrive.FORWARD, 5);
        t.assertTrue(!m.searchlights() && m.fuel() == 0, "Final fuel unit did not switch off lamps");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoLightsLeaveWorldUnchanged(GameTestHelper t) {
        terrain(t, 6);
        var m = spawn(t);
        var p = pilot(t, m);
        var level = t.getLevel();
        var points = BlockPos.betweenClosedStream(t.absolutePos(ORIGIN.offset(-2, 0, 0)),
                t.absolutePos(ORIGIN.offset(2, 4, 7))).map(BlockPos::immutable).toList();
        var blocks = points.stream().map(level::getBlockState).toList();
        var light = points.stream().map(pos -> level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos)).toList();
        new DriveInput(m.getId(), MakoDrive.LIGHTS_ON).receive(p);
        for (int i = 0; i < 40; i++) m.tick();
        t.assertTrue(m.searchlights() && m.fuel() == 10000, "Idle lamps consumed fuel");
        for (int i = 0; i < points.size(); i++) {
            var pos = points.get(i);
            t.assertTrue(level.getBlockState(pos) == blocks.get(i)
                    && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) == light.get(i),
                    "Block or light changed at " + pos);
        }
        var saved = m.saveWithoutId(new CompoundTag());
        var restored = new MakoEntity(ModEntityTypes.MAKO.get(), level);
        restored.load(saved);
        t.assertTrue(!restored.searchlights(), "Lamps resumed after reload without a pilot");
        System.out.println("MAKO light probes=" + points.size() + " changed=0 standby=0 FU");
        done(t, m);
    }

    private static void done(GameTestHelper t, MakoEntity m) {
        m.ejectPassengers();
        m.discard();
        t.succeed();
    }

    private static void near(GameTestHelper t, String name, double actual, double expected) {
        t.assertTrue(Math.abs(actual - expected) < .001, name + " expected=" + expected + " observed=" + actual);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoPlacement(GameTestHelper t) {
        terrain(t, 0);
        var p = player(t);
        var stack = new ItemStack(ModItems.MAKO_CHASSIS.get());
        p.setItemInHand(HAND, stack);
        var floor = t.absolutePos(ORIGIN.below());
        var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false);
        t.setBlock(ORIGIN.above(3), Blocks.STONE);
        t.assertTrue(stack.getMaxStackSize() == 1 && !stack.useOn(new UseOnContext(p, HAND, hit)).consumesAction()
                && stack.getCount() == 1, "Consumed blocked chassis");
        t.setBlock(ORIGIN.above(3), Blocks.AIR);
        t.assertTrue(stack.useOn(new UseOnContext(p, HAND, hit)).consumesAction() && stack.isEmpty(), "Placement failed");
        var all = t.getLevel().getEntitiesOfClass(MakoEntity.class, new AABB(floor).inflate(4));
        t.assertTrue(all.size() == 1, "Expected one machine");
        var m = all.get(0);
        t.assertTrue(m.getBbHeight() == 4 && m.getBbWidth() == 2 && m.hp() == 120 && m.canTriggerNavalMine(),
                "Unexpected size or state");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoWalkAndBrake(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = pilot(t, m);
        double y = m.getY();
        drive(m, p, MakoDrive.LIFT, 6);
        near(t, "Land jump", m.getY(), y);
        m.push(5, 4, 8);
        near(t, "Impulse", m.getDeltaMovement().length(), 0);
        drive(m, p, MakoDrive.FORWARD, 20);
        double speed = m.getDeltaMovement().z;
        near(t, "Land speed", speed, .25902);
        t.assertTrue(m.fuel() == 9996, "Walking FU " + m.fuel());
        m.bay().removeItem(0, 1);
        Vec3 stop = m.position();
        drive(m, p, MakoDrive.FORWARD | MakoDrive.LIFT, 10);
        near(t, "No fuel", m.distanceToSqr(stop), 0);
        System.out.println("MAKO land speed=" + speed + " blocks/tick fuel=4/20t");
        done(t, m);
    }

    private static final int FAST = MakoDrive.FORWARD | MakoDrive.BOOST;

    private static void turbine(MakoEntity m) {
        m.bay().setItem(5, new ItemStack(ModItems.MAKO_TURBO_THRUSTER.get()));
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSprintAndMeter(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = pilot(t, m);
        drive(m, p, MakoDrive.BOOST, 3);
        drive(m, p, FAST, 5);
        t.assertTrue(m.fuel() == 9999 && (m.motion() & MakoDrive.SPRINT) == 0, "Uninstalled sprint");
        turbine(m);
        drive(m, p, MakoDrive.BOOST, 12);
        t.assertTrue(m.fuel() == 9999, "Idle boost drain");
        drive(m, p, FAST, 15);
        double run = m.getDeltaMovement().z;
        t.assertTrue(Math.abs(run - .38853) < .002 && m.fuel() == 9993 && (m.motion() & MakoDrive.SPRINT) != 0,
                "Sprint " + run + " FU " + m.fuel());
        m.bay().removeItem(5, 1);
        t.assertTrue((m.motion() & MakoDrive.TURBINE) == 0, "Removed jet still active");
        drive(m, p, FAST, 1);
        t.assertTrue(m.getDeltaMovement().z < run && m.getDeltaMovement().z > .259, "No brake blend");
        System.out.println("MAKO sprint speed=" + run + " cost=6/15t");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoJumpArc(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = pilot(t, m);
        turbine(m);
        drive(m, p, 0, 2);
        double y = m.getY(), peak = 0;
        boolean land = false;
        for (int n = 0; n < 48; n++) {
            drive(m, p, n == 4 ? 0 : MakoDrive.LIFT, 1);
            peak = Math.max(peak, m.getY() - y);
            land |= (m.motion() & MakoDrive.LANDING) != 0;
            if (n == 0) t.assertTrue((m.motion() & MakoDrive.LAUNCH) != 0, "No launch");
        }
        t.assertTrue(land && m.onGround() && Math.abs(peak - 3) < .06 && m.fuel() == 9995, "Jump " + peak + "/" + m.fuel());
        near(t, "Touchdown", m.getY(), y);
        drive(m, p, 0, 1);
        Supply.FUEL.consume(t.getLevel(), m.bay().getItem(0), 9991);
        drive(m, p, MakoDrive.LIFT, 3);
        near(t, "Underfunded jump", m.getY(), y);
        System.out.println("MAKO jump peak=" + peak + " cost=5 hold/repress/landing OK");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoJetSwim(GameTestHelper t) {
        terrain(t, 8);
        var m = spawn(t);
        var p = pilot(t, m);
        drive(m, p, FAST, 2);
        t.assertTrue((m.motion() & MakoDrive.SWIM) == 0, "Uninstalled swim");
        turbine(m);
        p.setXRot(-30);
        double base = m.getY(), peak = 0;
        for (int n = 0; n < 10; n++) {
            drive(m, p, FAST | MakoDrive.LIFT | (n % 2 == 0 ? MakoDrive.LEFT : MakoDrive.RIGHT), 1);
            peak = Math.max(peak, m.getDeltaMovement().length());
            t.assertTrue(peak <= .400001 && (m.motion() & MakoDrive.SWIM) != 0, "3D cap or mode " + peak);
        }
        t.assertTrue(m.fuel() == 9994 && m.getY() > base + 1.5, "Double charge or no climb " + m.fuel());
        p.setXRot(80);
        drive(m, p, FAST, 5);
        t.assertTrue(m.getDeltaMovement().y < -.25, "No dive");
        p.setXRot(0);
        drive(m, p, MakoDrive.BOOST | MakoDrive.LIFT, 55);
        t.assertTrue(m.getY() - base < 5.31 && m.getY() - base > 5.1, "Surface runaway " + (m.getY() - base));
        int rest = m.fuel();
        drive(m, p, MakoDrive.BOOST, 8);
        near(t, "Idle sink", m.getDeltaMovement().y, -.15);
        t.assertTrue(m.fuel() == rest, "Idle swim drain");
        Supply.FUEL.consume(t.getLevel(), m.bay().getItem(0), rest - 1);
        drive(m, p, FAST, 2);
        t.assertTrue(!m.bay().canDrive(3) && (m.motion() & MakoDrive.TURBINE) == 0 && m.getDeltaMovement().y < 0, "Underfunded water jet");
        System.out.println("MAKO swim diagonal=" + peak + " cost=6/10t dive/surface/dry OK");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSprintClearance(GameTestHelper t) {
        for (int h : new int[]{1, 2}) {
            terrain(t, 0);
            for (int z = 6; z <= 10; z++) for (int x = 4; x <= 8; x++) {
                t.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                t.setBlock(new BlockPos(x, 3, z), h == 1 ? Blocks.STONE_SLAB : Blocks.STONE);
            }
            var m = spawn(t);
            var p = pilot(t, m);
            turbine(m);
            drive(m, p, 0, 2);
            double y = m.getY();
            drive(m, p, FAST, 12);
            near(t, "Sprint clearance", m.getY() - y, h == 1 ? 1.5 : 0);
            t.assertTrue(m.fuel() >= 9993, "Step charged a jump");
            if (h == 2) {
                int fuel = m.fuel();
                drive(m, p, FAST, 4);
                t.assertTrue(m.fuel() == fuel && (m.motion() & MakoDrive.SPRINT) == 0, "Wall powered");
            }
            m.ejectPassengers();
            m.discard();
        }
        terrain(t, 1);
        var s = spawn(t);
        turbine(s);
        drive(s, pilot(t, s), FAST | MakoDrive.LIFT, 10);
        t.assertTrue((s.motion() & MakoDrive.TURBINE) == 0 && s.fuel() == 9998, "Shallow water launch");
        done(t, s);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoDriveAuthority(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_STANDARD_ARM.get(), Items.AIR);
        turbine(m);
        drive(m, p, 0, 2);
        drive(m, player(t), FAST | MakoDrive.LIFT, 2);
        t.assertTrue(m.fuel() == 10000 && m.onGround(), "Non-pilot input");
        keys(p, 4);
        drive(m, p, MakoDrive.LIFT, 1);
        t.assertTrue(m.fuel() == 9994 && !m.onGround(), "Arm + jump bill " + m.fuel());
        drive(m, p, 0, 24);
        drive(m, p, FAST, 5);
        t.assertTrue(m.fuel() == 9992 && (m.motion() & MakoDrive.SPRINT) != 0, "Sprint after touchdown");
        p.stopRiding();
        for (int n = 0; n < 10; n++) m.tick();
        t.assertTrue(m.fuel() == 9992 && (m.motion() & MakoDrive.TURBINE) == 0, "Empty propulsion");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSwimBoundaries(GameTestHelper t) {
        terrain(t, 8);
        var m = spawn(t);
        var p = pilot(t, m);
        turbine(m);
        drive(m, p, FAST, 15);
        near(t, "Level swim", m.getDeltaMovement().length(), .4);
        t.assertTrue(m.fuel() == 9991, "Swim meter");
        System.out.println("MAKO level swim=" + m.getDeltaMovement().length() + " cost=9/15t");
        drive(m, p, MakoDrive.BOOST | MakoDrive.BACK, 8);
        t.assertTrue(m.getDeltaMovement().z < -.35 && m.fuel() == 9987, "Reverse or debit");
        drive(m, p, MakoDrive.BOOST | MakoDrive.LIFT, 4);
        m.bay().removeItem(5, 1);
        drive(m, p, FAST, 1);
        t.assertTrue(m.getDeltaMovement().y < 0 && (m.motion() & MakoDrive.SWIM) == 0, "Swimming after removal");
        m.ejectPassengers();
        m.discard();
        terrain(t, 7);
        for (int x = 4; x <= 8; x++) t.setBlock(new BlockPos(x, 2, 6), Blocks.STONE);
        m = spawn(t);
        p = pilot(t, m);
        turbine(m);
        drive(m, p, 0, 2);
        for (int tick = 0; tick < 14; tick++) {
            Vec3 before = m.position();
            drive(m, p, FAST, 1);
            t.assertTrue(m.position().distanceTo(before) <= .400001, "Swim auto-step exceeded 3D limit");
        }
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSteps(GameTestHelper t) {
        for (int depth : new int[]{0, 7}) {
            terrain(t, depth);
            for (int z = 6; z <= 10; z++) for (int x = 4; x <= 8; x++) {
                t.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                t.setBlock(new BlockPos(x, 3, z), Blocks.STONE_SLAB);
            }
            var m = spawn(t);
            double y = m.getY();
            var p = pilot(t, m);
            drive(m, p, MakoDrive.FORWARD, 21);
            near(t, "Step depth " + depth, m.getY() - y, 1.5);
            m.ejectPassengers();
            m.discard();
        }
        terrain(t, 0);
        for (int x = 4; x <= 8; x++) for (int y = 2; y <= 3; y++) t.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
        var m = spawn(t);
        Vec3 before = m.position();
        drive(m, pilot(t, m), MakoDrive.FORWARD, 30);
        t.assertTrue(m.getZ() - before.z <= 1.501 && m.getY() == before.y, "Crossed two-block wall");
        System.out.println("MAKO 1.5 steps land+water passed; 2.0 blocked");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSubmerged(GameTestHelper t) {
        terrain(t, 6);
        var m = spawn(t);
        var p = pilot(t, m);
        t.assertTrue(m.underwater() && m.supplyAir(), "No breathing at depth");
        double base = m.getY();
        drive(m, p, MakoDrive.FORWARD, 20);
        double speed = m.getDeltaMovement().z;
        near(t, "Seabed speed", speed, .207216);
        drive(m, p, MakoDrive.FORWARD | MakoDrive.LIFT, 5);
        near(t, "Active rise", m.getY() - base, .3);
        t.assertTrue(m.fuel() == 9993, "Combined FU " + m.fuel());
        drive(m, p, MakoDrive.LIFT, 90);
        t.assertTrue(m.getY() < base + 3.4 && m.getY() > base + 2.9, "Surface runaway " + (m.getY() - base));
        m.bay().removeItem(0, 1);
        drive(m, p, MakoDrive.LIFT, 10);
        near(t, "Passive sink", m.getDeltaMovement().y, -.15);
        t.assertTrue(m.supplyAir(), "No air after empty fuel tank");
        System.out.println("MAKO seabed speed=" + speed + " lift=.06 sink=-.15 parallel=3/5t");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSupplyEndurance(GameTestHelper t) {
        var m = spawn(t);
        var bay = m.bay();
        for (int i = 1; i <= 50000; i++) {
            t.assertTrue(bay.canWalk(), "Fuel ended early");
            bay.drive(t.getLevel(), true, false);
            if (i <= 24000) t.assertTrue(bay.breathe(t.getLevel()), "Air ended early");
        }
        t.assertTrue(!bay.breathe(t.getLevel()) && !bay.canWalk() && !bay.canLift(false)
                && m.oxygen() == 0 && m.fuel() == 0, "Supply overflow");
        Supply.FUEL.fill(t.getLevel(), bay.getItem(0), 10000);
        for (int i = 1; i <= 25000; i++) {
            t.assertTrue(bay.canLift(false), "Lift stopped early");
            bay.drive(t.getLevel(), false, true);
        }
        t.assertTrue(m.fuel() == 0 && !bay.canLift(false), "Wrong lift usage");
        Supply.FUEL.fill(t.getLevel(), bay.getItem(0), 10000);
        for (int i = 0; i < 25000; i++) {
            t.assertTrue(bay.canDrive(2), "Sprint stopped early");
            bay.drive(t.getLevel(), 2, false);
        }
        t.assertTrue(m.fuel() == 0, "Wrong sprint endurance");
        Supply.FUEL.fill(t.getLevel(), bay.getItem(0), 10000);
        for (int i = 0; i < 16666; i++) {
            t.assertTrue(bay.canDrive(3), "Water thrust stopped early");
            bay.drive(t.getLevel(), 3, false);
        }
        t.assertTrue(!bay.canDrive(3) && m.fuel() == 1, "Water thrust spent more than the available fuel");
        bay.drive(t.getLevel(), 2, false);
        t.assertTrue(m.fuel() == 0, "Changing modes discarded movement fuel remainder");
        System.out.println("MAKO full tanks walk=50000t rise=25000t sprint=25000t water boost=16666t air=24000t");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoShallowAndSave(GameTestHelper t) {
        terrain(t, 1);
        var m = spawn(t);
        var p = pilot(t, m);
        t.assertTrue(!m.underwater() && !m.supplyAir(), "Shallow cockpit took air");
        p.stopRiding();
        for (int i = 0; i < 12; i++) m.tick();
        t.assertTrue(!m.supplyAir() && m.fuel() == 10000 && m.oxygen() == 12000, "Parked drain");
        m.bay().breathe(t.getLevel());
        for (int i = 0; i < 4; i++) m.bay().drive(t.getLevel(), true, true);
        var tank = m.bay().removeItem(0, 1);
        m.bay().setItem(0, tank);
        m.hurt(t.getLevel().damageSources().generic(), 20);
        m.bay().setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        m.bay().startRepair(m.hp());
        for (int i = 0; i < 40; i++) m.bay().tick(m);
        m.bay().recover(true);
        var tag = m.saveWithoutId(new CompoundTag());
        m.discard();
        var stored = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        stored.load(tag);
        stored.bay().drive(t.getLevel(), true, true);
        stored.bay().breathe(t.getLevel());
        t.assertTrue(stored.fuel() == 9997 && stored.oxygen() == 11999 && stored.hp() == m.hp()
                && stored.bay().repairTicks() == 40 && stored.bay().recoveryTicks() == 100, "Lost partial accounting");
        done(t, stored);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoRepairCycle(GameTestHelper t) {
        var m = spawn(t);
        var bay = m.bay();
        CompoundTag tag = new CompoundTag();
        tag.putFloat("HP", 1);
        m.unpack(tag);
        t.assertTrue(!player(t).startRiding(m) && !bay.startRepair(m.hp()), "Started broken hull or empty repair");
        bay.setItem(2, new ItemStack(Items.IRON_INGOT, 3));
        t.assertTrue(bay.startRepair(m.hp()), "Low HP repair denied");
        for (int i = 0; i < 99; i++) bay.tick(m);
        t.assertTrue(bay.getItem(2).getCount() == 3 && m.hp() == 1, "Early iron consumption");
        bay.tick(m);
        t.assertTrue(m.hp() == 5 && bay.getItem(2).getCount() == 2, "Iron amount");
        for (int i = 0; i < 50; i++) bay.tick(m);
        bay.setItem(2, new ItemStack(ModItems.SEA_PLATINUM_INGOT.get(), 12));
        t.assertTrue(!bay.repairing() && bay.repairTicks() == 0, "Material swap carried progress");
        bay.startRepair(m.hp());
        for (int i = 0; i < 100; i++) bay.tick(m);
        t.assertTrue(m.hp() == 17 && bay.getItem(2).getCount() == 11, "Platinum amount");
        for (int i = 0; i < 100; i++) bay.tick(m);
        var p = pilot(t, m);
        p.stopRiding();
        for (int i = 0; i < 1000; i++) bay.tick(m);
        t.assertTrue(m.hp() == 120 && !bay.repairing() && bay.getItem(2).getCount() == 2 && m.fuel() == 10000,
                "Over-repair or free material " + m.hp());
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoProtection(GameTestHelper t) {
        var m = spawn(t);
        var sources = t.getLevel().damageSources();
        var p = player(t);
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100));
        t.assertTrue(p.startRiding(m), "Could not board");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        float hp = p.getHealth();
        p.hurt(sources.mobAttack(EntityType.ZOMBIE.create(t.getLevel())), 10);
        near(t, "Armor formula", m.hp(), 112);
        near(t, "Passenger double hurt", p.getHealth(), hp);
        var pressure = t.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(OceanPressure.DAMAGE_TYPE);
        p.hurt(new DamageSource(pressure), 1);
        p.hurt(sources.magic(), 12);
        p.hurt(sources.dragonBreath(), 6);
        t.assertTrue(p.getHealth() == hp && m.hp() == 112, "Pressure or magic reached pilot");
        var guardian = EntityType.ELDER_GUARDIAN.create(t.getLevel());
        p.hurt(sources.indirectMagic(guardian, guardian), 5);
        t.assertTrue(m.hp() < 112 && p.getHealth() == hp, "Guardian laser not transferred");
        t.assertTrue(!p.addEffect(new MobEffectInstance(MobEffects.POISON, 60))
                && p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60))
                && p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60), guardian)
                && p.hasEffect(MobEffects.WEAKNESS), "Effect filter");
        var hit = sources.explosion(null, null);
        m.hurt(hit, 10);
        float after = m.hp();
        p.hurt(hit, 10);
        near(t, "Blast counted twice", m.hp(), after);
        p.invulnerableTime = 0;
        p.hurt(sources.sonicBoom(guardian), 4);
        t.assertTrue(p.getHealth() < hp && m.hp() == after, "Sonic boom caught by hull");
        hp = p.getHealth();
        p.invulnerableTime = 0;
        p.hurt(sources.drown(), 2);
        t.assertTrue(p.getHealth() < hp && m.hp() == after && p.isPassenger(), "Drowning redirected or dismounted");
        m.causeFallDamage(12, 1, sources.fall());
        near(t, "Short fall", m.hp(), after);
        m.causeFallDamage(15, 1, sources.fall());
        near(t, "Long fall", m.hp(), after - 3);
        m.hurt(sources.lava(), 4);
        t.assertTrue(m.hp() < after - 3, "Lava ignored");
        done(t, m);
    }

    private static void protection(GameTestHelper t, MakoEntity m, int armor, int toughness, boolean insulated) {
        near(t, "Armor", m.armor(), armor);
        near(t, "Toughness", m.toughness(), toughness);
        t.assertTrue(m.fireproof() == insulated, "Fire protection for " + m.installedPlating());
    }

    private static void plating(GameTestHelper t, MakoEntity m, MakoEntity observer, ItemStack stack) {
        m.bay().setItem(MakoBay.ARMOR, stack);
        var changes = m.getEntityData().packDirty();
        t.assertTrue(changes != null, "No metadata update for " + stack);
        observer.getEntityData().assignValues(changes);
        t.assertTrue(ItemStack.matches(observer.installedPlating(), stack), "Stale observer plate " + stack);
    }

    @GameTest(template = ROOM, batch = ARMOR_BATCH)
    public static void makoArmorSwapAndAbsorption(GameTestHelper t) {
        var m = spawn(t);
        var observer = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        var sources = t.getLevel().damageSources();
        var hit = sources.mobAttack(EntityType.ZOMBIE.create(t.getLevel()));
        protection(t, m, 10, 0, false);
        for (int pass = 0; pass < 3; pass++) {
            plating(t, m, observer, new ItemStack(ModItems.MAKO_ARMOR_PLATING.get()));
            protection(t, m, 20, 8, false);
            plating(t, m, observer, new ItemStack(ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get()));
            protection(t, m, 15, 4, true);
            plating(t, m, observer, ItemStack.EMPTY);
            protection(t, m, 10, 0, false);
        }
        near(t, "Swapping changed HP", m.hp(), 120);
        // 12 raw damage leaves 4, 17 or 11 effective armor under the vanilla formula.
        m.hurt(hit, 12);
        near(t, "Base 10/0", m.hp(), 120 - 10.08);
        for (boolean insulated : new boolean[]{false, true}) {
            var plate = insulated ? ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get() : ModItems.MAKO_ARMOR_PLATING.get();
            m.bay().setItem(MakoBay.ARMOR, new ItemStack(plate));
            var restored = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
            restored.load(m.saveWithoutId(new CompoundTag()));
            protection(t, restored, insulated ? 15 : 20, insulated ? 4 : 8, insulated);
            float before = m.hp();
            restored.hurt(hit, 12);
            near(t, "Restored " + plate, restored.hp(), before - (insulated ? 6.72 : 3.84));
            restored.hurt(sources.generic(), 4);
            near(t, "Armor bypass " + plate, restored.hp(), before - (insulated ? 6.72 : 3.84) - 4);
            restored.bay().removeItem(MakoBay.ARMOR, 1);
            protection(t, restored, 10, 0, false);
            var packed = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
            packed.unpack(ChassisItem.state(ChassisItem.pack(m, false)));
            protection(t, packed, 10, 0, false);
        }
        done(t, m);
    }

    @GameTest(template = ROOM, batch = ARMOR_BATCH)
    public static void makoFireproofPilot(GameTestHelper t) {
        var m = spawn(t);
        var p = pilot(t, m);
        var sources = t.getLevel().damageSources();
        float health = p.getHealth();
        p.setRemainingFireTicks(60);
        t.assertTrue(p.isOnFire(), "Pilot did not ignite before installation");
        m.bay().setItem(MakoBay.ARMOR, new ItemStack(ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get()));
        t.assertTrue(!p.isOnFire(), "Installation did not extinguish pilot");
        for (var fire : new DamageSource[]{sources.inFire(), sources.onFire(), sources.lava(), sources.hotFloor()}) {
            m.hurt(fire, 4);
            p.hurt(fire, 4);
            near(t, "Heat reached hull " + fire, m.hp(), 120);
            near(t, "Heat reached pilot " + fire, p.getHealth(), health);
        }
        for (int i = 0; i < 3; i++) {
            p.lavaHurt();
            t.assertTrue(!p.isOnFire() && p.getRemainingFireTicks() <= 0 && !p.hasEffect(MobEffects.FIRE_RESISTANCE),
                    "Lava ignited protected pilot or granted potion effect");
        }
        near(t, "Lava contact reached hull", m.hp(), 120);
        p.stopRiding();
        p.lavaHurt();
        t.assertTrue(p.isOnFire() && p.getHealth() < health, "Protection outlived dismount");
        t.assertTrue(p.startRiding(m, true) && !p.isOnFire(), "Boarding did not clear fire");
        m.bay().setItem(MakoBay.ARMOR, new ItemStack(ModItems.MAKO_ARMOR_PLATING.get()));
        p.lavaHurt();
        t.assertTrue(p.isOnFire() && m.hp() < 120, "Ordinary plating kept heat immunity");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = ARMOR_BATCH)
    public static void makoFireproofStillTakesHits(GameTestHelper t) {
        var m = spawn(t);
        m.bay().setItem(MakoBay.ARMOR, new ItemStack(ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get()));
        var p = pilot(t, m);
        var level = t.getLevel();
        var sources = level.damageSources();
        var shooter = EntityType.ZOMBIE.create(level);
        var guardian = EntityType.ELDER_GUARDIAN.create(level);
        float health = p.getHealth();
        for (var hit : new DamageSource[]{sources.mobAttack(shooter), sources.arrow(EntityType.ARROW.create(level), shooter),
                sources.fireball(EntityType.FIREBALL.create(level), shooter), sources.explosion(null, null),
                sources.indirectMagic(guardian, guardian)}) {
            float before = m.hp();
            p.hurt(hit, 6);
            t.assertTrue(m.hp() < before && p.getHealth() == health, "Incorrect fireproof routing " + hit);
        }
        float before = m.hp();
        p.hurt(sources.sonicBoom(guardian), 4);
        t.assertTrue(p.getHealth() < health && m.hp() == before, "Fireproof plating blocked sonic boom");
        near(t, "Void damage", new HullDamage().apply(m, sources.fellOutOfWorld(), 1), 120);
        done(t, m);
    }

    private static MakoEntity lavaRig(GameTestHelper t) {
        // Contain the liquid inside this fixture even after the synchronous drive checks finish.
        for (int y = 2; y < 10; y++) {
            for (int x = 3; x <= 9; x++) {
                t.setBlock(new BlockPos(x, y, 0), Blocks.STONE);
                t.setBlock(new BlockPos(x, y, 12), Blocks.STONE);
            }
            for (int z = 1; z <= 11; z++) {
                t.setBlock(new BlockPos(3, y, z), Blocks.STONE);
                t.setBlock(new BlockPos(9, y, z), Blocks.STONE);
            }
        }
        terrain(t, 8, Blocks.LAVA);
        var m = spawn(t);
        m.bay().setItem(MakoBay.ARMOR, new ItemStack(ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get()));
        return m;
    }

    @GameTest(template = ROOM, batch = ARMOR_BATCH)
    public static void makoLavaWalkAndLift(GameTestHelper t) {
        var m = lavaRig(t);
        var p = pilot(t, m);
        drive(m, p, 0, 3);
        double base = m.getY();
        t.assertTrue(!m.underwater() && !m.supplyAir() && m.fuel() == 10000, "Idle lava supply drain");
        drive(m, p, FAST, 19);
        double z = m.getZ();
        drive(m, p, FAST, 1);
        double stride = m.getZ() - z;
        near(t, "Lava floor speed", stride, .207216 * .3);
        int floor = MakoDrive.GROUNDED_STRIDE | MakoDrive.LAVA | MakoDrive.WET;
        t.assertTrue((m.motion() & floor) == floor && (m.motion() & MakoDrive.TURBINE) == 0 && m.fuel() == 9996,
                "No-turbine walk flags=" + m.motion() + " fuel=" + m.fuel());
        drive(m, p, MakoDrive.BOOST | MakoDrive.LIFT, 40);
        near(t, "Lava lift over 40 ticks", m.getY() - base, .72);
        near(t, "Lava lift speed", m.getDeltaMovement().y, .018);
        t.assertTrue((m.motion() & MakoDrive.RISING) != 0 && m.fuel() == 9980, "Lift cost or mode " + m.fuel());
        drive(m, p, 0, 10);
        near(t, "Passive lava sink", m.getDeltaMovement().y, -.045);
        t.assertTrue((m.motion() & MakoDrive.SINKING) != 0 && m.fuel() == 9980 && m.oxygen() == 12000,
                "Passive sink consumed supply");
        near(t, "Lava penetration", m.hp(), 120);
        System.out.println("MAKO lava walk=" + stride + " lift=.018 sink=" + m.getDeltaMovement().y + " FU=" + m.fuel());
        done(t, m);
    }

    @GameTest(template = ROOM, batch = ARMOR_BATCH)
    public static void makoLavaThrustAndSurface(GameTestHelper t) {
        var m = lavaRig(t);
        var p = pilot(t, m);
        turbine(m);
        p.setXRot(-30);
        double base = m.getY(), peak = 0;
        for (int tick = 0; tick < 15; tick++) {
            var pos = m.position();
            drive(m, p, FAST | MakoDrive.LIFT | MakoDrive.LEFT, 1);
            peak = Math.max(peak, pos.distanceTo(m.position()));
            t.assertTrue(peak <= .120001 && (m.motion() & MakoDrive.SWIM) != 0,
                    "Lava jet tick=" + tick + " peak=" + peak + " flags=" + m.motion());
        }
        near(t, "Lava jet", peak, .12);
        t.assertTrue(m.fuel() == 9985 && m.getY() > base + .8 && m.getDeltaMovement().horizontalDistance() > .06,
                "Missing 3D thrust or double debit " + m.fuel());
        p.setXRot(85);
        drive(m, p, FAST, 5);
        t.assertTrue(m.getDeltaMovement().y < -.08 && m.fuel() == 9980, "No powered lava dive");
        drive(m, p, MakoDrive.BOOST | MakoDrive.LIFT, 65);
        double height = m.getY() - base;
        t.assertTrue(height > 4.9 && height < 5.31 && (m.motion() & MakoDrive.AIRBORNE) == 0, "Lava surface " + height);
        int remaining = m.fuel();
        Supply.FUEL.consume(t.getLevel(), m.bay().getItem(0), remaining - 1);
        drive(m, p, FAST, 1);
        t.assertTrue(m.fuel() == 0 && (m.motion() & MakoDrive.TURBINE) == 0, "Empty tank kept jet");
        drive(m, p, FAST | MakoDrive.LIFT, 9);
        near(t, "Dry passive sink", m.getDeltaMovement().y, -.045);
        near(t, "Dry horizontal thrust", m.getDeltaMovement().horizontalDistance(), 0);
        near(t, "Dry heat shield", m.hp(), 120);
        System.out.println("MAKO lava diagonal=" + peak + " cost=15/15t surface=" + height + " dry OK");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = ARMOR_BATCH)
    public static void makoLavaTransitions(GameTestHelper t) {
        var m = lavaRig(t);
        var p = pilot(t, m);
        turbine(m);
        drive(m, p, FAST, 3);
        int jet = MakoDrive.LAVA | MakoDrive.SWIM;
        t.assertTrue((m.motion() & jet) == jet, "Missing lava thrust");
        m.bay().removeItem(MakoBay.ARMOR, 1);
        t.assertTrue(!m.fireproof() && (m.motion() & jet) == 0, "Armor removal left active lava flags");
        drive(m, p, 0, 3);
        t.assertTrue(m.hp() < 120 && (m.motion() & jet) == 0, "Unprotected rig adapted to lava");
        m.bay().setItem(MakoBay.ARMOR, new ItemStack(ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get()));
        drive(m, p, FAST, 2);
        t.assertTrue((m.motion() & jet) == jet && !m.isOnFire(), "Reinstall did not restore adaptation");
        terrain(t, 0);
        drive(m, p, 0, 3);
        t.assertTrue(m.onGround() && (m.motion() & (jet | MakoDrive.WET)) == 0, "Lava persisted on land");
        drive(m, p, MakoDrive.FORWARD, 15);
        near(t, "Plated land speed", m.getDeltaMovement().z, .25902);
        terrain(t, 8);
        drive(m, p, MakoDrive.BOOST | MakoDrive.LIFT, 10);
        t.assertTrue((m.motion() & jet) == MakoDrive.SWIM && m.underwater() && m.getDeltaMovement().y > .39,
                "Retained lava modifier in water");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoAccessAndRecovery(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var a = player(t);
        var b = player(t);
        var first = (MakoMenu)m.createMenu(1, a.getInventory(), a);
        var other = (MakoMenu)m.createMenu(2, b.getInventory(), b);
        a.containerMenu = first;
        b.containerMenu = other;
        for (int i = MakoBay.LEFT; i < MakoBay.SIZE; i++)
            t.assertTrue(!first.getSlot(i).mayPlace(new ItemStack(Items.IRON_INGOT))
                    && first.getSlot(i).isActive(), "Unexpected slot policy " + i);
        t.assertTrue(!first.getSlot(0).mayPlace(m.bay().getItem(1)) && first.getSlot(1).mayPlace(m.bay().getItem(1))
                && first.getSlot(2).mayPlace(new ItemStack(Items.IRON_INGOT)), "Allowed slot mixup");
        first.quickMoveStack(a, 0);
        other.quickMoveStack(b, 0);
        t.assertTrue(a.getInventory().countItem(ModItems.FUEL_TANK.get()) == 1
                && b.getInventory().countItem(ModItems.FUEL_TANK.get()) == 0, "Shared pickup duplicated");
        for (int i = MakoBay.SIZE; i < first.slots.size(); i++) if (first.getSlot(i).hasItem()) first.quickMoveStack(a, i);
        a.containerMenu = a.inventoryMenu;
        t.assertTrue(a.startRiding(m) && !b.startRiding(m) && !other.stillValid(b), "Occupancy");
        t.assertTrue(other.quickMoveStack(b, 1).isEmpty() && !other.clickMenuButton(b, MakoMenu.RECOVER)
                && m.oxygen() == 12000, "Stale access");
        a.containerMenu = first;
        drive(m, a, MakoDrive.FORWARD, 6);
        t.assertTrue(m.fuel() == 10000, "Controls active in menu");
        t.assertTrue(first.clickMenuButton(a, MakoMenu.RECOVER) && !first.clickMenuButton(a, MakoMenu.RECOVER)
                && first.clickMenuButton(a, MakoMenu.CANCEL), "Repeated commands");
        m.bay().setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        first.clickMenuButton(a, MakoMenu.RECOVER);
        a.containerMenu = a.inventoryMenu;
        drive(m, a, MakoDrive.FORWARD, 5);
        m.hurt(t.getLevel().damageSources().generic(), 10);
        for (int i = 0; i < 94; i++) m.bay().tick(m);
        t.assertTrue(m.isAlive() && m.bay().recoveryTicks() == 1, "Early recovery");
        m.bay().tick(m);
        t.assertTrue(!a.isPassenger() && !m.isAlive() && !m.getBoundingBox().intersects(a.getBoundingBox()), "Unsafe exit");
        checkDrops(t, m, 110, 9999); // minecraft:generic bypasses armor
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoWreckDuringRecovery(GameTestHelper t) {
        var m = spawn(t);
        var p = pilot(t, m);
        m.bay().setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        m.bay().recover(true);
        for (int i = 0; i < 99; i++) m.bay().tick(m);
        var source = t.getLevel().damageSources().explosion(null, null);
        m.hurt(source, 500);
        p.hurt(source, 500);
        m.recoverHull();
        m.hurt(t.getLevel().damageSources().generic(), 120);
        t.assertTrue(!m.isAlive() && !p.isPassenger() && p.isAlive(), "Wreck settlement");
        checkDrops(t, m, 1, 10000);
        t.succeed();
    }

    private static void checkDrops(GameTestHelper t, MakoEntity m, float hp, int fu) {
        int frames = 0, fuel = 0, air = 0, iron = 0;
        for (var entity : t.getLevel().getEntitiesOfClass(ItemEntity.class, m.getBoundingBox().inflate(1))) {
            var stack = entity.getItem();
            if (stack.is(ModItems.MAKO_CHASSIS.get())) {
                frames += stack.getCount();
                near(t, "Stored HP", ChassisItem.hp(ChassisItem.state(stack)), hp);
            }
            fuel += Supply.FUEL.amount(stack);
            air += Supply.OXYGEN.amount(stack);
            if (stack.is(Items.IRON_INGOT)) iron += stack.getCount();
            entity.discard();
        }
        t.assertTrue(frames == 1 && fuel == fu && air == 12000 && iron == 2,
                "Drops hull/fuel/air/iron " + frames + "/" + fuel + "/" + air + "/" + iron);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmPairs(GameTestHelper t) {
        var m = spawn(t);
        var viewer = player(t);
        var stale = (MakoMenu)m.createMenu(1, viewer.getInventory(), viewer);
        var p = pilot(t, m);
        var menu = (MakoMenu)m.createMenu(2, p.getInventory(), p);
        var arms = java.util.List.of(ModItems.MAKO_STANDARD_ARM.get(), ModItems.MAKO_HYDRAULIC_CLAW_ARM.get(),
                ModItems.MAKO_DRILL_ARM.get(), ModItems.MAKO_ALLOY_BLADE_ARM.get(), ModItems.MAKO_AUTOCANNON_ARM.get());
        var ids = java.util.List.of("standard", "hydraulic_claw", "drill", "alloy_blade", "autocannon");
        for (int n = 0; n < arms.size(); n++) {
            var stack = new ItemStack(arms.get(n));
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            t.assertTrue(id.toString().equals("aquatic_expansion:mako_01_" + ids.get(n) + "_arm")
                    && stack.getMaxStackSize() == 1 && !stack.isDamageableItem() && stack.is(MakoArmItem.ARMS), "Registration " + id);
            for (int i = 0; i < 11; i++)
                t.assertTrue(menu.getSlot(i).mayPlace(stack) == (i == 3 || i == 4), "Arm filter " + id + " " + i);
        }
        for (int left = -1; left < 5; left++) for (int right = -1; right < 5; right++) {
            ItemStack l = left < 0 ? ItemStack.EMPTY : new ItemStack(arms.get(left));
            ItemStack r = right < 0 ? ItemStack.EMPTY : new ItemStack(arms.get(right));
            menu.getSlot(3).set(l);
            menu.getSlot(4).set(r);
            t.assertTrue(ItemStack.matches(m.installedArm(Mount.LEFT), l) && ItemStack.matches(m.installedArm(Mount.RIGHT), r)
                    && (left < 0 || m.installedArm(Mount.LEFT) != m.installedArm(Mount.RIGHT)), "Mirrored arm state");
        }
        t.assertTrue(stale.quickMoveStack(viewer, 3).isEmpty() && !stale.stillValid(viewer), "Stale viewer took arm");
        menu.quickMoveStack(p, 3);
        menu.quickMoveStack(p, 4);
        t.assertTrue(p.getInventory().countItem(arms.get(4)) == 2 && m.installedArm(Mount.LEFT).isEmpty()
                && m.installedArm(Mount.RIGHT).isEmpty(), "Detached pair");
        for (int i = 11; i < menu.slots.size(); i++) if (menu.getSlot(i).hasItem()) menu.quickMoveStack(p, i);
        t.assertTrue(m.bay().arm(Mount.LEFT).is(arms.get(4)) && m.bay().arm(Mount.RIGHT).is(arms.get(4))
                && m.fuel() == 10000 && m.oxygen() == 12000, "Shift transfer");
        System.out.println("MAKO 36 paired and empty loadouts; stale viewer blocked");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSteelMagazine(GameTestHelper t) {
        var m = spawn(t);
        var p = player(t);
        var menu = (MakoMenu)m.createMenu(1, p.getInventory(), p);
        var steel = ModItems.STEEL_HARPOON.get();
        var stack = new ItemStack(steel, 64);
        var bow = ModItems.HARPOON_CROSSBOW.get().getAllSupportedProjectiles();
        t.assertTrue(stack.getMaxStackSize() == 64 && !stack.isDamageableItem() && !bow.test(stack), "Dedicated round");
        for (int i = 0; i < 11; i++) {
            var slot = menu.getSlot(i);
            t.assertTrue(slot.mayPlace(stack) == (i >= 7), "Steel slot " + i);
            for (var variant : HarpoonVariant.values()) {
                var ordinary = new ItemStack(ModItems.harpoon(variant));
                t.assertTrue(bow.test(ordinary) && !slot.mayPlace(ordinary), "Harpoon crossover " + variant);
            }
            t.assertTrue(!slot.mayPlace(new ItemStack(ModItems.SLUG.get()))
                    && !slot.mayPlace(new ItemStack(ModItems.GRAPESHOT.get())), "Musket ammo");
        }
        for (int i = 0; i < 5; i++) {
            menu.getSlot(11 + i).set(stack.copy());
            menu.quickMoveStack(p, 11 + i);
        }
        t.assertTrue(m.ammoCount() == 256 && menu.getSlot(15).getItem().getCount() == 64
                && m.bay().findAmmo(s -> s.is(steel)) == 7, "Overflow");
        menu.getSlot(3).set(new ItemStack(ModItems.MAKO_AUTOCANNON_ARM.get()));
        menu.getSlot(4).set(new ItemStack(ModItems.MAKO_AUTOCANNON_ARM.get()));
        menu.quickMoveStack(p, 3);
        menu.quickMoveStack(p, 4);
        t.assertTrue(m.ammoCount() == 256 && m.bay().consumeAmmo(m, 7, stack, 65).isEmpty()
                && m.bay().consumeAmmo(m, 8, new ItemStack(Items.STICK), 1).isEmpty()
                && m.bay().consumeAmmo(m, 3, stack, 1).isEmpty() && m.ammoCount() == 256, "Invalid reservation");
        // Direct API exercise only. No player input calls the future consumer.
        t.assertTrue(m.bay().consumeAmmo(m, 9, stack, 5).getCount() == 5 && m.ammoCount() == 251, "Shared magazine");
        menu.quickMoveStack(p, 15);
        t.assertTrue(m.ammoCount() == 256 && menu.getSlot(15).getItem().getCount() == 59, "Partial merge");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoMountedSave(GameTestHelper t) {
        var m = spawn(t);
        var left = new ItemStack(ModItems.MAKO_DRILL_ARM.get());
        var right = left.copy();
        var action = new CompoundTag();
        action.putString("Action", "spin");
        action.putLong("Until", 75);
        action.putLong("Ready", 110);
        action.putBoolean("Held", true);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                left, data -> data.put("MakoArm", action));
        m.bay().setItem(3, left);
        m.bay().setItem(4, right);
        for (int i = 7; i < 11; i++) m.bay().setItem(i, new ItemStack(ModItems.STEEL_HARPOON.get(), i * 3));
        var saved = m.saveWithoutId(new CompoundTag());
        var restored = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        restored.load(saved);
        for (int i = 3; i < 11; i++) t.assertTrue(ItemStack.matches(restored.bay().getItem(i), m.bay().getItem(i)), "Save " + i);
        var l = MakoArmItem.state(restored.installedArm(Mount.LEFT));
        var r = MakoArmItem.state(restored.installedArm(Mount.RIGHT));
        t.assertTrue(l.held() && l.cooldown(10) == 100 && !r.held() && r.cooldown(10) == 0
                && l.action().equals("spin") && restored.ammoCount() == 102, "State leakage");
        var legacy = net.minecraft.core.NonNullList.withSize(8, ItemStack.EMPTY);
        var old = new ItemStack(ModItems.harpoon(HarpoonVariant.IRON), 13);
        legacy.set(7, old);
        CompoundTag data = new CompoundTag();
        net.minecraft.world.ContainerHelper.saveAllItems(data, legacy, m.registryAccess());
        m.bay().load(data, m);
        var p = player(t);
        var menu = (MakoMenu)m.createMenu(1, p.getInventory(), p);
        menu.getSlot(11).set(old.copy());
        t.assertTrue(m.ammoCount() == 0 && m.bay().getItem(7).getCount() == 13
                && menu.quickMoveStack(p, 11).isEmpty() && !menu.quickMoveStack(p, 7).isEmpty()
                && p.getInventory().countItem(old.getItem()) == 26, "Legacy ammo must be removable only");
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoAttachments(GameTestHelper t) {
        var m = spawn(t);
        var p = player(t);
        var menu = (MakoMenu)m.createMenu(1, p.getInventory(), p);
        p.containerMenu = menu;
        var jet = new ItemStack(ModItems.MAKO_TURBO_THRUSTER.get());
        var steel = new ItemStack(ModItems.MAKO_ARMOR_PLATING.get());
        var alloy = new ItemStack(ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get());
        for (var item : new ItemStack[]{jet, steel, alloy}) {
            t.assertTrue(item.getMaxStackSize() == 1 && !item.isDamageableItem(), "Invalid attachment item");
            for (int n = 0; n < MakoBay.SIZE; n++)
                t.assertTrue(menu.getSlot(n).mayPlace(item) == (n == (item == jet ? 5 : 6)), "Wrong socket " + n);
        }
        m.bay().setItem(3, new ItemStack(ModItems.MAKO_DRILL_ARM.get()));
        menu.getSlot(11).set(jet.copy());
        menu.getSlot(12).set(steel.copy());
        menu.getSlot(13).set(alloy.copy());
        t.assertTrue(!menu.quickMoveStack(p, 11).isEmpty() && !menu.quickMoveStack(p, 12).isEmpty()
                && menu.quickMoveStack(p, 13).isEmpty() && ItemStack.matches(m.installedPlating(), steel), "Armor conflict");
        menu.quickMoveStack(p, 6);
        t.assertTrue(m.installedPlating().isEmpty() && !menu.quickMoveStack(p, 13).isEmpty(), "Armor swap");
        var restored = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        restored.load(m.saveWithoutId(new CompoundTag()));
        t.assertTrue(ItemStack.matches(restored.installedThruster(), jet) && ItemStack.matches(restored.installedPlating(), alloy)
                && restored.installedArm(Mount.LEFT).is(ModItems.MAKO_DRILL_ARM.get())
                && restored.fuel() == 10000 && restored.oxygen() == 12000, "Attachment load");
        menu.quickMoveStack(p, 5);
        t.assertTrue(m.installedThruster().isEmpty() && ItemStack.matches(m.installedPlating(), alloy), "Removal");
        for (int stage = 1; stage <= 3; stage++) {
            int hp = 120 - stage * 30;
            var tag = new CompoundTag();
            tag.putFloat("HP", hp);
            m.unpack(tag);
            t.assertTrue(MakoEntity.damageStage(m.hp()) == stage && MakoEntity.damageStage(hp + .01F) == stage - 1, "Stage " + hp);
            m.bay().setItem(2, new ItemStack(Items.IRON_INGOT));
            t.assertTrue(m.bay().startRepair(m.hp()), "Repair rejected");
            for (int tick = 0; tick < MakoBay.DURATION; tick++) m.bay().tick(m);
            t.assertTrue(MakoEntity.damageStage(m.hp()) == stage - 1, "Stage did not clear");
        }
        done(t, m);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmSettlement(GameTestHelper t) {
        int[] pairs = new int[4], attachments = new int[4];
        for (int trial = -1; trial < 128; trial++) {
            var m = spawn(t);
            m.bay().setItem(3, new ItemStack(ModItems.MAKO_STANDARD_ARM.get()));
            m.bay().setItem(4, new ItemStack(ModItems.MAKO_AUTOCANNON_ARM.get()));
            for (int i = 7; i < 11; i++) m.bay().setItem(i, new ItemStack(ModItems.STEEL_HARPOON.get(), i));
            var plate = trial % 2 == 0 ? ModItems.MAKO_ARMOR_PLATING.get() : ModItems.MAKO_FIREPROOF_ARMOR_PLATING.get();
            m.bay().setItem(5, new ItemStack(ModItems.MAKO_TURBO_THRUSTER.get()));
            m.bay().setItem(6, new ItemStack(plate));
            if (trial >= 0) m.hurt(t.getLevel().damageSources().generic(), 120);
            else m.recoverHull();
            int jets = 0, plates = 0;
            m.recoverHull();
            int frames = 0, ammo = 0, left = 0, right = 0;
            for (var entity : t.getLevel().getEntitiesOfClass(ItemEntity.class, m.getBoundingBox().inflate(1))) {
                var drop = entity.getItem();
                if (drop.is(ModItems.MAKO_CHASSIS.get())) {
                    frames++;
                    var hull = ChassisItem.state(drop);
                    t.assertTrue(!hull.contains("Items") && ChassisItem.hp(hull) == (trial >= 0 ? 1 : 120), "Hull duplicated contents");
                }
                if (drop.is(ModItems.STEEL_HARPOON.get())) ammo += drop.getCount();
                if (drop.is(ModItems.MAKO_STANDARD_ARM.get())) left += drop.getCount();
                if (drop.is(ModItems.MAKO_AUTOCANNON_ARM.get())) right += drop.getCount();
                if (drop.is(ModItems.MAKO_TURBO_THRUSTER.get())) jets += drop.getCount();
                if (drop.is(plate)) plates += drop.getCount();
                entity.discard();
            }
            t.assertTrue(frames == 1 && ammo == 34 && left <= 1 && right <= 1, "Duplicate or lost contents");
            t.assertTrue(jets <= 1 && plates <= 1, "Duplicate attachment");
            if (trial < 0) t.assertTrue(jets == 1 && plates == 1, "Recovery lost attachment");
            else attachments[jets + 2 * plates]++;
            if (trial < 0) t.assertTrue(left == 1 && right == 1, "Recovery lost arms");
            else pairs[left + 2 * right]++;
        }
        System.out.println("MAKO wrecks [none,left,right,both]=" + java.util.Arrays.toString(pairs));
        for (int count : pairs) t.assertTrue(count >= 8 && count <= 60, "Correlated wreck drops");
        System.out.println("MAKO wrecks [none,jet,plate,both]=" + java.util.Arrays.toString(attachments));
        for (int count : attachments) t.assertTrue(count >= 8 && count <= 60, "Correlated attachment drops");
        t.succeed();
    }

    private static net.minecraft.server.level.ServerPlayer operator(GameTestHelper t, MakoEntity m,
            net.minecraft.world.item.Item left, net.minecraft.world.item.Item right) {
        // NeoForge's FakePlayer refuses all riding. Use a server player with a packet sink,
        // without connecting a user or changing the level's player list.
        var level = t.getLevel();
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "MakoOperator");
        var p = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        var sink = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
            @Override public void setListenerForServerboundHandshake(net.minecraft.network.PacketListener listener) {}
        };
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), sink, p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.setPos(m.position());
        t.assertTrue(p.startRiding(m, true), "Cannot mount");
        p.setYRot(0);
        p.setXRot(0);
        m.bay().setItem(3, new ItemStack(left));
        m.bay().setItem(4, new ItemStack(right));
        return p;
    }

    private static net.minecraft.world.entity.animal.Cow dummy(MakoEntity m, double x, double z) {
        var cow = new net.minecraft.world.entity.animal.Cow(EntityType.COW, m.level());
        cow.setPos(m.position().add(x, 2.45, z));
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        cow.setHealth(100);
        m.level().addFreshEntity(cow);
        return cow;
    }

    private static void keys(Player p, int mask) {
        new DriveInput(p.getVehicle().getId(), ArmControl.KEYS + mask).receive(p);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoPunchMarker(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_STANDARD_ARM.get(), Items.AIR);
        var a = dummy(m, 0, 3); var b = dummy(m, 0, 5.5);
        keys(p, 4);
        t.runAfterDelay(1, () -> t.assertTrue(a.getHealth() == 95 && m.fuel() == 9999,
                "Punch must resolve on first arm tick"));
        t.runAfterDelay(13, () -> {
            t.assertTrue(a.getHealth() == 95 && b.getHealth() == 100 && m.fuel() == 9999, "Punch " + a.getHealth() + "/" + m.fuel());
            a.discard();
            m.bay().setItem(3, new ItemStack(ModItems.MAKO_ALLOY_BLADE_ARM.get()));
            keys(p, 4);
        });
        t.runAfterDelay(22, () -> {
            t.assertTrue(m.fuel() == 9999, "Replacement bypassed cooldown");
            m.bay().setItem(3, new ItemStack(ModItems.MAKO_STANDARD_ARM.get()));
            keys(p, 4);
        });
        t.runAfterDelay(34, () -> {
            t.assertTrue(b.getHealth() == 100 && m.fuel() == 9998, "Whiff or range");
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoBladeContact(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_ALLOY_BLADE_ARM.get(), Items.AIR);
        var ctx = new MakoModule.Arm.Context(m, p, Mount.LEFT, m.bay().arm(Mount.LEFT));
        t.assertTrue(ArmCombat.strike(ctx, ArmAim.trace(ctx, 5, false, false), true) == null,
                "Empty swing must not queue an arc");
        var side = dummy(m, 1.5, 3.8);
        side.setInvulnerable(true);
        t.assertTrue(ArmCombat.strike(ctx, ArmAim.trace(ctx, 5, false, false), true) == null,
                "Immune target must not queue an arc");
        side.setInvulnerable(false);
        Vec3 edge = ArmCombat.strike(ctx, ArmAim.trace(ctx, 5, false, false), true);
        t.assertTrue(edge != null && side.getBoundingBox().inflate(.01).contains(edge) && side.getHealth() == 94,
                "Side-only sweep contact");
        var main = dummy(m, 0, 4);
        var aim = ArmAim.trace(ctx, 5, false, false);
        t.assertTrue(aim.hit().getLocation().equals(ArmCombat.strike(ctx, aim, true)) && main.getHealth() == 88,
                "Direct hit must anchor the sweep");
        p.stopRiding();
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoBladeSector(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_ALLOY_BLADE_ARM.get(), Items.AIR);
        var a = dummy(m, 0, 3);
        var b = dummy(m, -1.6, 4);
        var c = dummy(m, 2, 4.5);
        for (int y = 2; y <= 3; y++) t.getLevel().setBlockAndUpdate(m.blockPosition().offset(1, y, 3), Blocks.STONE.defaultBlockState());
        for (int degrees : new int[]{-80, 0, 80}) {
            var z = Vec3.directionFromRotation(degrees, 0);
            var x = new Vec3(1, 0, 0);
            var y = z.cross(x);
            t.assertTrue(ArmAim.inside(z, x, z.add(x.scale(1.72))) && !ArmAim.inside(z, x, z.add(x.scale(1.74)))
                    && ArmAim.inside(z, x, z.add(y.scale(.57))) && !ArmAim.inside(z, x, z.add(y.scale(.58))), "Sweep angle " + degrees);
        }
        keys(p, 5);
        for (int n = 5; n <= 20; n += 5) t.runAfterDelay(n, () -> keys(p, 1));
        t.runAfterDelay(1, () -> t.assertTrue(a.getHealth() == 88 && b.getHealth() == 94 && c.getHealth() == 100,
                "Slash " + a.getHealth() + "/" + b.getHealth() + "/" + c.getHealth()));
        t.runAfterDelay(24, () -> {
            t.assertTrue(m.fuel() == 9998, "Blade repeat");
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoDrillDamage(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_DRILL_ARM.get(), ModItems.MAKO_DRILL_ARM.get());
        var cow = dummy(m, 0, 3.5);
        var behind = m.blockPosition().offset(0, 3, 5);
        t.getLevel().setBlockAndUpdate(behind, Blocks.STONE.defaultBlockState());
        keys(p, 15);
        for (int n = 4; n <= 20; n += 4) t.runAfterDelay(n, () -> keys(p, 3));
        t.runAfterDelay(22, () -> {
            keys(p, 0);
            t.assertTrue(cow.getHealth() == 84 && m.fuel() == 9992 && cow.getDeltaMovement().horizontalDistance() < .001,
                    "Dual drill " + cow.getHealth() + "/" + m.fuel() + "/" + cow.getDeltaMovement());
            t.assertTrue(t.getLevel().getBlockState(behind).is(Blocks.STONE), "Drilled through entity");
        });
        t.runAfterDelay(35, () -> {
            var s = MakoArmItem.state(m.bay().getItem(3));
            t.assertTrue(cow.getHealth() == 84 && !s.held() && s.until() < m.level().getGameTime(), "Stuck drill");
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoDrillHarvest(GameTestHelper t) {
        terrain(t, 6);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_DRILL_ARM.get(), ModItems.MAKO_DRILL_ARM.get());
        p.setItemInHand(HAND, new ItemStack(Items.WOODEN_HOE));
        var target = m.blockPosition().offset(0, 3, 4);
        t.getLevel().setBlockAndUpdate(target, Blocks.IRON_ORE.defaultBlockState());
        t.assertTrue(ArmWork.speed(Blocks.OAK_LOG.defaultBlockState()) == 8 && ArmWork.speed(Blocks.STONE.defaultBlockState()) == 8
                && ArmWork.speed(Blocks.DIRT.defaultBlockState()) == 1 && ArmWork.tool(Blocks.OBSIDIAN.defaultBlockState()).isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()), "Drill tier");
        keys(p, 15);
        for (int n = 4; n <= 12; n += 4) t.runAfterDelay(n, () -> keys(p, 3));
        t.runAfterDelay(9, () -> t.assertTrue(t.getLevel().getBlockState(target).is(Blocks.IRON_ORE), "Stacked mining speed"));
        t.runAfterDelay(15, () -> {
            keys(p, 0);
            var drops = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(2));
            t.assertTrue(!t.getLevel().getBlockState(target).is(Blocks.IRON_ORE)
                    && drops.stream().filter(e -> e.getItem().is(Items.RAW_IRON)).mapToInt(e -> e.getItem().getCount()).sum() == 1
                    && p.getMainHandItem().is(Items.WOODEN_HOE) && !p.getMainHandItem().isDamaged(),
                    "Submerged ore " + t.getLevel().getBlockState(target) + "/" + drops + "/" + m.position() + "/" + p.gameMode.getGameModeForPlayer() + "/" + p.getInventory().countItem(Items.RAW_IRON) + "/" + t.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS));
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoClawEmptyHand(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_HYDRAULIC_CLAW_ARM.get(), Items.AIR);
        var target = m.blockPosition().offset(0, 3, 4);
        var lever = net.minecraft.world.level.block.LeverBlock.POWERED;
        t.getLevel().setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
        t.getLevel().setBlockAndUpdate(target, Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        p.setItemInHand(HAND, new ItemStack(Items.STONE, 12));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.APPLE));
        p.setXRot( -3);
        keys(p, 5);
        t.runAfterDelay(1, () -> t.assertTrue(t.getLevel().getBlockState(target).getValue(lever)
                && m.fuel() == 9999, "Claw must interact on the first arm tick"));
        for (int n = 4; n <= 16; n += 4) t.runAfterDelay(n, () -> keys(p, 1));
        t.runAfterDelay(19, () -> {
            t.assertTrue(t.getLevel().getBlockState(target).getValue(lever) && m.fuel() == 9999, "Claw charged " + m.fuel());
            t.getLevel().setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
            keys(p, 4);
        });
        t.runAfterDelay(28, () -> {
            t.assertTrue(m.fuel() == 9999 && p.getMainHandItem().getCount() == 12 && p.getOffhandItem().is(Items.APPLE)
                    && t.getLevel().getBlockState(target.north()).isAir(), "Used held stack or charged failure");
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSteelPiercing(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_AUTOCANNON_ARM.get(), ModItems.MAKO_AUTOCANNON_ARM.get());
        m.bay().setItem(7, new ItemStack(ModItems.STEEL_HARPOON.get(), 1));
        var a = dummy(m, 0, 4.8);
        var b = dummy(m, -.7, 6);
        var c = dummy(m, -1.18, 7.1);
        var d = dummy(m, -1.7, 8.3);
        keys(p, 15);
        t.runAfterDelay(6, () -> {
            t.assertTrue(m.fuel() == 9999 && m.ammoCount() == 0, "Shared last round");
            t.assertTrue(a.getHealth() == 88 && b.getHealth() == 88 && c.getHealth() == 88 && d.getHealth() == 100,
                    "Piercing " + a.getHealth() + "/" + b.getHealth() + "/" + c.getHealth() + "/" + d.getHealth());
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoCannonCadence(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_AUTOCANNON_ARM.get(), ModItems.MAKO_AUTOCANNON_ARM.get());
        m.bay().setItem(8, new ItemStack(ModItems.STEEL_HARPOON.get(), 3));
        m.bay().setItem(10, new ItemStack(ModItems.STEEL_HARPOON.get(), 9));
        var a = dummy(m, 0, 4);
        var b = dummy(m, 0, 6);
        for (int x = -2; x <= 2; x++) for (int y = 2; y <= 3; y++)
            t.getLevel().setBlockAndUpdate(m.blockPosition().offset(x, y, 5), Blocks.STONE.defaultBlockState());
        keys(p, 15);
        for (int n = 4; n <= 20; n += 4) t.runAfterDelay(n, () -> keys(p, 3));
        t.runAfterDelay(7, () -> t.assertTrue(a.getHealth() == 76 && b.getHealth() == 100 && m.ammoCount() == 10,
                "Paired impacts " + a.getHealth() + "/" + b.getHealth() + "/" + m.ammoCount()));
        for (int tick : new int[]{1, 8, 9, 16, 17, 23}) {
            t.runAfterDelay(tick, () -> {
                int rounds = 2 * (1 + (tick - 1) / 8);
                t.assertTrue(m.ammoCount() == 12 - rounds && m.fuel() == 10000 - rounds,
                        "Expected two shots every eight ticks, t=" + tick + " ammo=" + m.ammoCount());
            });
        }
        t.runAfterDelay(24, () -> {
            t.assertTrue(m.fuel() == 9994 && m.ammoCount() == 6 && m.bay().getItem(8).isEmpty() && b.getHealth() == 100, "Cadence/ammo order");
            p.stopRiding();
        });
        t.runAfterDelay(37, () -> {
            t.assertTrue(m.ammoCount() == 6, "Fired after dismount");
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmGuards(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_STANDARD_ARM.get(), ModItems.MAKO_DRILL_ARM.get());
        var a = dummy(m, 0, 3);
        keys(p, 15);
        t.runAfterDelay(4, () -> {
            keys(p, 0);
            t.assertTrue(a.getHealth() == 95, "Punch lost before swapping arms");
            var meters = new CompoundTag();
            m.bay().writeMeters(meters);
            var saved = new MakoBay();
            saved.readMeters(meters);
            t.assertTrue(meters.getInt("DrillTicks1") == 4 && saved.advanceDrill(Mount.RIGHT), "Lost drill fraction " + meters);
            m.bay().setItem(3, new ItemStack(ModItems.MAKO_STANDARD_ARM.get()));
        });
        t.runAfterDelay(6, () -> keys(p, 2));
        t.runAfterDelay(9, () -> p.stopRiding());
        t.runAfterDelay(18, () -> {
            t.assertTrue(a.getHealth() == 93 && m.fuel() == 9998 && !MakoArmItem.state(m.bay().getItem(4)).held(),
                    "Delayed attack, overbilling or drill leak " + a.getHealth() + "/" + m.fuel());
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmPower(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_DRILL_ARM.get(), ModItems.MAKO_DRILL_ARM.get());
        Supply.FUEL.consume(t.getLevel(), m.bay().getItem(0), 9999);
        m.bay().setChanged();
        var a = dummy(m, 0, 3);
        keys(p, 15);
        t.runAfterDelay(8, () -> {
            t.assertTrue(m.fuel() == 0 && a.getHealth() == 98
                    && !MakoArmItem.state(m.bay().getItem(3)).held() && !MakoArmItem.state(m.bay().getItem(4)).held(),
                    "Last unit/stop " + a.getHealth() + "/" + m.fuel());
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSteelBallistics(GameTestHelper t) {
        terrain(t, 6);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_AUTOCANNON_ARM.get(), Items.AIR);
        var c = new MakoModule.Arm.Context(m, p, Mount.LEFT, m.bay().getItem(3));
        var aim = ArmAim.trace(c, 128, true, false);
        var round = SteelHarpoon.prepare(c, aim);
        var v = round.getDeltaMovement();
        t.assertTrue(Math.abs(v.length()-3) < 1e-6 && round.position().equals(aim.origin())
                && v.normalize().dot(aim.hit().getLocation().subtract(aim.origin()).normalize()) >= Math.cos(Math.toRadians(.5)), "Muzzle or spread");
        round.setDeltaMovement(0, 0, 3);
        round.tick();
        t.assertTrue(Math.abs(round.getDeltaMovement().z - 3) < 1e-8 && Math.abs(round.getDeltaMovement().y + .015) < 1e-8, "Water drag or gravity");
        double travel = 3;
        for (int i = 1; i <= 42; i++) {
            // Keep the test corridor loaded without resetting the accumulated flight distance.
            t.assertTrue(!round.isRemoved(), "Early stop " + i);
            round.setPos(aim.origin());
            round.tick();
            travel += round.position().distanceTo(aim.origin());
        }
        t.assertTrue(round.isRemoved() && Math.abs(travel - 128) < 1e-5, "Range cap " + travel);
        p.stopRiding();
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmParallax(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_AUTOCANNON_ARM.get(), ModItems.MAKO_AUTOCANNON_ARM.get());
        m.bay().setItem(7, new ItemStack(ModItems.STEEL_HARPOON.get(), 8));
        t.getLevel().setBlockAndUpdate(m.blockPosition().offset(1, 2, 2), Blocks.STONE.defaultBlockState());
        keys(p, 12);
        t.runAfterDelay(3, () -> {
            t.assertTrue(m.ammoCount() == 7 && m.fuel() == 9999 && m.bay().ready(Mount.LEFT) == 0
                    && m.bay().ready(Mount.RIGHT) > 0, "Muzzle occlusion or wrong side");
            p.stopRiding();
            t.succeed();
        });
    }

    /** Simulate a protection plugin that consumes a denied click and vetoes block breaking. */
    public static final class ArmVeto {
        final Player pilot;
        boolean use, mine;

        ArmVeto(Player pilot) { this.pilot = pilot; }

        @net.neoforged.bus.api.SubscribeEvent
        public void deny(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
            if (event.getEntity() == pilot) {
                use = event.getItemStack().isEmpty() && pilot.getOffhandItem().isEmpty();
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }

        @net.neoforged.bus.api.SubscribeEvent
        public void deny(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
            if (event.getPlayer() == pilot) {
                mine = pilot.getMainHandItem().is(ModItems.SEA_PLATINUM_PICKAXE.get());
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmPermissions(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_HYDRAULIC_CLAW_ARM.get(), ModItems.MAKO_DRILL_ARM.get());
        p.setXRot(6);
        p.setItemInHand(HAND, new ItemStack(Items.STONE, 9));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.APPLE));
        var at = m.blockPosition().offset(0, 2, 4);
        t.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        var c = new MakoModule.Arm.Context(m, p, Mount.LEFT, m.bay().getItem(3));
        var d = new MakoModule.Arm.Context(m, p, Mount.RIGHT, m.bay().getItem(4));
        var guard = new ArmVeto(p);
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.register(guard);
        try {
            ((MakoArmItem)c.component().getItem()).use(c);
            var work = new ArmWork();
            for (int n = 1; n <= 6; n++) work.drill(d, ArmAim.trace(d, 4.5, false, true), false, n);
            t.assertTrue(guard.use && guard.mine && m.fuel() == 10000 && t.getLevel().getBlockState(at).is(Blocks.STONE),
                    "Denied action " + guard.use + "/" + guard.mine + "/" + m.fuel());
        } finally {
            bus.unregister(guard);
        }
        t.assertTrue(p.getMainHandItem().getCount() == 9 && p.getOffhandItem().is(Items.APPLE), "Inventory mutated");
        p.stopRiding();
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoArmProtectionAndArmor(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_STANDARD_ARM.get(), Items.AIR);
        var cow = dummy(m, 0, 3);
        var armored = dummy(m, 2, 4);
        armored.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(20);
        ArmCombat.hit(p, p, cow, null, 5, 0);
        int remaining = cow.invulnerableTime;
        ArmCombat.hit(p, p, cow, ArmCombat.DRILL, 2, 0);
        ArmCombat.hit(p, p, cow, ArmCombat.STEEL, 12, 0);
        t.assertTrue(cow.getHealth() == 81 && cow.invulnerableTime == remaining && remaining > 0
                && !cow.hurt(p.damageSources().playerAttack(p), 4), "Leaked cooldown or hurt threshold");
        ArmCombat.hit(p, p, armored, ArmCombat.DRILL, 2, 0);
        float after = armored.getHealth();
        ArmCombat.hit(p, p, armored, ArmCombat.STEEL, 12, 0);
        t.assertTrue(after > 98 && after < 100 && armored.getHealth() < after && armored.getHealth() > after - 12, "Bypassed armor");
        p.stopRiding();
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoSteelRecipe(GameTestHelper t) {
        var level = t.getLevel();
        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(
                new net.minecraft.world.inventory.CraftingMenu(0, player(t).getInventory()), 3, 3);
        for (int slot : new int[]{1, 3, 5}) grid.setItem(slot, new ItemStack(Items.IRON_INGOT));
        grid.setItem(4, new ItemStack(Items.IRON_BLOCK));
        for (int slot = 6; slot < 9; slot++) grid.setItem(slot, new ItemStack(Items.GUNPOWDER));
        var input = grid.asCraftInput();
        var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level).orElseThrow().value();
        var result = recipe.assemble(input, level.registryAccess());
        t.assertTrue(result.is(ModItems.STEEL_HARPOON.get()) && result.getCount() == 32 && result.getMaxStackSize() == 64,
                "Steel harpoon recipe " + result);
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoVerticalStrike(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_ALLOY_BLADE_ARM.get(), ModItems.MAKO_ALLOY_BLADE_ARM.get());
        var above = dummy(m, 0, 2.4);
        var flank = dummy(m, 1.75, 2.4);
        above.setPos(m.position().add(0, 4.75, 2.4));
        flank.setPos(m.position().add(1.75, 4.75, 2.4));
        var floor = dummy(m, 0, 2.4);
        floor.setPos(m.position().add(0, 0, 2.4));
        p.setXRot(-45);
        keys(p, 4);
        t.runAfterDelay(12, () -> {
            t.assertTrue(above.getHealth() == 88 && flank.getHealth() == 94 && floor.getHealth() == 100,
                    "Upper sector " + above.getHealth() + "/" + flank.getHealth() + "/" + floor.getHealth());
            p.setXRot(45);
            keys(p, 8);
        });
        t.runAfterDelay(25, () -> {
            t.assertTrue(floor.getHealth() == 88 && m.fuel() == 9998, "Lower sector " + floor.getHealth());
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoDrillRetarget(GameTestHelper t) {
        terrain(t, 0);
        var m = spawn(t);
        var p = operator(t, m, ModItems.MAKO_DRILL_ARM.get(), Items.AIR);
        var first = m.blockPosition().offset(0, 3, 4);
        var second = first.east(2);
        for (var pos : new BlockPos[]{first, second}) t.getLevel().setBlockAndUpdate(pos, Blocks.IRON_ORE.defaultBlockState());
        keys(p, 5);
        t.runAfterDelay(7, () -> { p.setYRot(-26.565F); keys(p, 1); });
        t.runAfterDelay(14, () -> {
            t.assertTrue(t.getLevel().getBlockState(first).is(Blocks.IRON_ORE)
                    && t.getLevel().getBlockState(second).is(Blocks.IRON_ORE), "Mining progress moved to next block");
            keys(p, 1);
        });
        t.runAfterDelay(21, () -> {
            t.assertTrue(t.getLevel().getBlockState(first).is(Blocks.IRON_ORE)
                    && !t.getLevel().getBlockState(second).is(Blocks.IRON_ORE), "Second target was not mined");
            keys(p, 16);
        });
        t.runAfterDelay(31, () -> {
            t.assertTrue(m.fuel() == 9996 && !MakoArmItem.state(m.bay().getItem(3)).held(), "GUI pause did not cancel drill");
            p.stopRiding();
            t.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void armImpactFaces(GameTestHelper t) {
        var pos = new BlockPos(-1000000, 80, 3000000);
        var center = Vec3.atCenterOf(pos);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            for (var face : Direction.values()) {
                var hit = new HarpoonImpact(pos, face, center.relative(face, .5));
                hit.write(buf);
                var copy = HarpoonImpact.read(buf);
                t.assertTrue(copy.equals(hit) && copy.surface(net.minecraft.world.phys.shapes.Shapes.block()) != null,
                        "Lost impact on " + face);
            }
        } finally {
            buf.release();
        }
        var slab = net.minecraft.world.phys.shapes.Shapes.box(0, 0, 0, 1, .5, 1);
        var side = new HarpoonImpact(pos, Direction.NORTH, center.add(0, -.02, -.5)).surface(slab);
        t.assertTrue(side != null && side.maxY == center.y, "Mark extends over the slab edge");
        t.assertTrue(new HarpoonImpact(pos, Direction.UP, center).surface(slab) != null, "Slab top missing");
        t.assertTrue(new HarpoonImpact(pos, Direction.NORTH, center.add(0, .2, -.5)).surface(slab) == null,
                "Floating mark");
        t.succeed();
    }
}
