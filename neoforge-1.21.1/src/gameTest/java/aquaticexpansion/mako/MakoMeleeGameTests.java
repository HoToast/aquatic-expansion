package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MakoMeleeGameTests {
    private static final String ROOM = "naval_mine_test", BATCH = "mako_01_melee";
    private static final BlockPos ORIGIN = new BlockPos(6, 2, 4);

    private static MakoEntity chassis(GameTestHelper t) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 6; z++) {
            t.setBlock(ORIGIN.offset(x, -1, z), Blocks.STONE);
            for (int y = 0; y <= 5; y++) t.setBlock(ORIGIN.offset(x, y, z), Blocks.AIR);
        }
        var hull = new MakoEntity(ModEntityTypes.MAKO.get(), t.getLevel());
        hull.setPos(Vec3.atBottomCenterOf(t.absolutePos(ORIGIN)));
        t.assertTrue(t.getLevel().addFreshEntity(hull), "Spawn hull");
        return hull;
    }

    private static Player pilot(GameTestHelper t, MakoEntity hull) {
        Player player = t.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(hull.position());
        t.assertTrue(player.startRiding(hull), "Board");
        return player;
    }

    private static ServerPlayer serverPilot(GameTestHelper t) {
        var level = t.getLevel();
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "MakoPilot");
        var p = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        var sink = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
            @Override public void setListenerForServerboundHandshake(net.minecraft.network.PacketListener listener) {}
        };
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), sink, p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    @GameTest(template = ROOM, batch = BATCH, setupTicks = 25)
    public static void makoTargetAndStrike(GameTestHelper t) {
        var level = t.getLevel();
        var hull = chassis(t);
        var zombie = EntityType.ZOMBIE.create(level);
        zombie.setPos(hull.position().add(0, 0, 1.36));
        zombie.setOnGround(true);
        zombie.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(4);
        var select = new NearestAttackableTargetGoal<>(zombie, Player.class, 1, true, false, null);
        t.assertTrue(!select.canUse(), "An empty chassis attracted aggro");
        var driver = serverPilot(t);
        driver.setPos(hull.position());
        level.addNewPlayer(driver);
        try {
            // Exercise ServerPlayer.hurt after vanilla's 60 ticks of spawn immunity.
            for (int tick = 0; tick < 61; tick++) driver.tick();
            t.assertTrue(driver.startRiding(hull), "Board server player");
            t.assertTrue(select.canUse(), "No pilot acquired");
            select.start();
            t.assertTrue(zombie.getTarget() == driver && zombie.isWithinMeleeAttackRange(driver), "Legs out of reach");
            float before = driver.getHealth();
            var goal = new MeleeAttackGoal(zombie, 1, true);
            t.assertTrue(goal.canUse(), "Cannot start melee goal against mounted pilot");
            goal.start();
            goal.tick();
            float after = hull.hp();
            t.assertTrue(after < 120 && driver.getHealth() == before, "Attack must hit the hull");
            goal.tick();
            t.assertTrue(hull.hp() == after, "Attack cooldown skipped");
            driver.stopRiding();
            driver.setPos(hull.position().add(0, 0, 6));
            t.assertTrue(!zombie.isWithinMeleeAttackRange(driver), "Stale hull contact after exit");
            goal.stop();
            select.stop();
            t.assertTrue(!select.canUse() && hull.hp() == after, "Follow range expanded");
            driver.setPos(hull.position());
            driver.setGameMode(GameType.CREATIVE);
            t.assertTrue(driver.startRiding(hull) && !select.canUse() && MakoMelee.hull(driver) == null,
                    "Creative pilot attracted aggro");
            System.out.println("MAKO occupied hull: zombie selected pilot, HP 120 -> " + after + ", pilot " + before);
        } finally {
            level.removePlayerImmediately(driver, Entity.RemovalReason.DISCARDED);
            hull.discard();
        }
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoMeleeObstruction(GameTestHelper t) {
        var hull = chassis(t);
        var p = pilot(t, hull);
        var z = EntityType.ZOMBIE.create(t.getLevel());
        z.setPos(hull.position().add(0, 0, 2.05));
        z.setTarget(p);
        t.assertTrue(z.isWithinMeleeAttackRange(p), "Unobstructed hull not in reach");
        for (int y = 0; y < 4; y++) t.setBlock(ORIGIN.offset(0, y, 1), Blocks.STONE);
        var goal = new MeleeAttackGoal(z, 1, true);
        goal.start();
        goal.tick();
        t.assertTrue(!z.isWithinMeleeAttackRange(p) && hull.hp() == 120, "Hit through wall");
        z.setPos(hull.position().add(0, 0, 5));
        t.assertTrue(!z.isWithinMeleeAttackRange(p), "Distant hit");
        goal.stop();
        hull.discard();
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoHullExtremities(GameTestHelper t) {
        var hull = chassis(t);
        var p = pilot(t, hull);
        var fish = ModEntityTypes.SKELETON_FISH.get().create(t.getLevel());
        for (double height : new double[]{.05, 3.8}) {
            fish.setPos(hull.position().add(1.35, height, 0));
            t.assertTrue(fish.isWithinMeleeAttackRange(p), "Missed hull at height " + height);
        }
        fish.setPos(hull.position().add(1.35, 7, 0));
        t.assertTrue(!fish.isWithinMeleeAttackRange(p), "Unbounded vertical reach");
        fish.setPos(hull.position().add(1.35, .05, 0));
        t.assertTrue(fish.getTarget() == null && hull.hp() == 120, "Range query attacked or acquired a target");
        p.stopRiding();
        p.setPos(hull.position().add(0, 0, 5));
        t.assertTrue(MakoMelee.box(p).equals(p.getBoundingBox()) && !fish.isWithinMeleeAttackRange(p), "Exit failed");
        hull.discard();
        t.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void makoUnderwaterContact(GameTestHelper t) {
        var hull = chassis(t);
        for (int y = 0; y < 4; y++) for (int z = 0; z < 3; z++)
            t.setBlock(ORIGIN.offset(0, y, z), Blocks.WATER);
        var p = pilot(t, hull);
        var drowned = EntityType.DROWNED.create(t.getLevel());
        drowned.setPos(hull.position().add(0, 0, 1.4));
        drowned.setTarget(p);
        var goal = new MeleeAttackGoal(drowned, 1, true);
        goal.start();
        goal.tick();
        t.assertTrue(hull.hp() < 120 && p.getHealth() == 20, "No underwater contact");
        System.out.println("MAKO submerged hull: drowned HP 120 -> " + hull.hp());
        goal.stop();
        hull.discard();
        t.succeed();
    }
}
