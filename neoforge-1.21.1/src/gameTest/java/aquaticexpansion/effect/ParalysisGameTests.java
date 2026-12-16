package aquaticexpansion.effect;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ParalysisGameTests {
    private static final String ROOM = "predator_waterway";
    private static final String BATCH = "paralysis";

    @GameTest(template = ROOM, batch = BATCH)
    public static void rollsInclusiveBoundsAndCapsAmplifiers(GameTestHelper test) {
        var random = RandomSource.create(1202024);
        assertRandomRange(test, 10, 24, () -> Paralysis.rollBout(random));
        int[] min = {80, 60, 40, 20};
        int[] max = {200, 120, 80, 60};
        for (int level = 0; level < min.length; level++) {
            int amplifier = level;
            assertRandomRange(test, min[level], max[level], () -> Paralysis.rollDelay(random, amplifier));
        }
        assertRandomRange(test, 20, 60, () -> Paralysis.rollDelay(random, 255));
        test.assertTrue(effect(100, 255).getAmplifier() == 3, "Invalid paralysis V or above");
        var invalidSave = (CompoundTag) effect(100, 0).save();
        invalidSave.putInt("amplifier", 255);
        var restored = MobEffectInstance.load(invalidSave);
        test.assertTrue(restored != null && restored.getAmplifier() == 3, "High NBT amplifier should cap without wrapping");
        test.assertTrue(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 5).getAmplifier() == 5,
                "Unexpected cap on a vanilla effect");
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 430)
    public static void eachLevelStartsImmediatelyAndRecurs(GameTestHelper test) {
        int[] min = {80, 60, 40, 20};
        int[] max = {200, 120, 80, 60};
        var bouts = new Bout[4];
        for (int level = 0; level < bouts.length; level++) {
            var mob = test.spawn(EntityType.PIG, 2.5F + 2 * level, 2.5F, 4.5F);
            mob.setNoAi(true);
            mob.setNoGravity(true);
            mob.addEffect(effect(480, level));
            int remaining = Paralysis.remaining(mob);
            test.assertTrue(remaining >= 10 && remaining <= 24, "Expected immediate onset with an authored duration");
            bouts[level] = new Bout(mob, test.getLevel().getGameTime(), remaining);
        }
        test.onEachTick(() -> {
            for (int level = 0; level < bouts.length; level++) {
                var bout = bouts[level];
                long now = test.getLevel().getGameTime();
                int remaining = Paralysis.remaining(bout.mob);
                if (remaining > bout.remaining) {
                    long interval = now - bout.lastStart;
                    test.assertTrue(bout.remaining <= 1 && interval >= Math.max(min[level], bout.length)
                                    && interval <= max[level] && remaining >= 10 && remaining <= 24,
                            "Unexpected interval at amplifier " + level + ": " + interval);
                    bout.lastStart = now;
                    bout.length = remaining;
                    bout.starts++;
                } else if (remaining == 0 && bout.remaining > 0) {
                    long length = now - bout.lastStart;
                    test.assertTrue(length >= 10 && length <= 24, "Unexpected length: " + length);
                }
                bout.remaining = remaining;
            }
            if (java.util.Arrays.stream(bouts).allMatch(bout -> bout.starts >= 3)) {
                test.succeed();
            }
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void levelFourDefersAnOverdueBoutUntilPreviousBoutEnds(GameTestHelper test) {
        var mob = test.spawn(EntityType.PIG, 3.5F, 2.5F, 4.5F);
        mob.setNoAi(true);
        mob.addEffect(effect(100, 3));
        // Force the longest bout and earliest possible following deadline on the real tick path.
        var state = new CompoundTag();
        var schedule = new CompoundTag();
        schedule.putInt("Length", 24);
        schedule.putInt("Next", 20);
        schedule.putInt("Amplifier", 3);
        state.put("AquaticExpansionParalysis", schedule);
        Paralysis.load(mob, state);
        test.runAfterDelay(20, () -> test.assertTrue(Paralysis.remaining(mob) == 4, "Overdue bout was overwritten"));
        test.runAfterDelay(23, () -> test.assertTrue(Paralysis.remaining(mob) == 1, "Previous bout ended early"));
        test.runAfterDelay(24, () -> {
            int next = Paralysis.remaining(mob);
            test.assertTrue(next >= 10 && next <= 24, "Next bout did not start after the previous bout ended");
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 65)
    public static void refreshReloadClearingAndReapplication(GameTestHelper test) {
        var mob = test.spawn(EntityType.PIG, 3.5F, 2.5F, 4.5F);
        mob.setNoAi(true);
        mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
        mob.addEffect(effect(180, 0));
        test.runAfterDelay(3, () -> {
            int length = Paralysis.remaining(mob);
            test.assertTrue(length > 0, "First bout ended early");
            mob.addEffect(effect(240, 0));
            mob.addEffect(effect(260, 3));
            test.assertTrue(Paralysis.remaining(mob) == length, "Refresh or upgrade reset the bout");
            var saved = mob.saveWithoutId(new CompoundTag());
            var loaded = EntityType.PIG.create(test.getLevel());
            test.assertTrue(loaded != null, "Expected reloaded mob");
            loaded.load(saved);
            test.assertTrue(Paralysis.remaining(loaded) == length, "Saved bout did not retain remaining ticks");
            mob.removeEffect(ModEffects.PARALYSIS);
            test.assertTrue(!Paralysis.isActive(mob) && mob.hasEffect(MobEffects.MOVEMENT_SPEED),
                    "Clearing paralysis must release immediately and preserve other effects");
            mob.addEffect(effect(250, 3));
            test.assertTrue(!Paralysis.isActive(mob), "Reapplication bypassed the 20-tick guard");
        });
        test.runAfterDelay(20, () -> {
            test.assertTrue(Paralysis.isActive(mob), "Fresh application did not start after the guard");
            test.assertTrue(mob.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() < 200, "Other effect did not tick");
            new ItemStack(Items.MILK_BUCKET).finishUsingItem(test.getLevel(), mob);
            test.assertTrue(!Paralysis.isActive(mob) && !mob.hasEffect(ModEffects.PARALYSIS),
                    "Milk did not clear the bout through Forge's curative path");
        });
        test.runAfterDelay(44, () -> {
            mob.addEffect(effect(4, 0));
            test.assertTrue(Paralysis.isActive(mob), "Expected a new immediate bout");
        });
        test.runAfterDelay(50, () -> {
            test.assertTrue(!Paralysis.isActive(mob) && !mob.hasEffect(ModEffects.PARALYSIS),
                    "Natural expiration did not restore control");
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void positionCorrectionKeepsPlayerLookDuringParalysis(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 origin = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(3, 2, 4)));
        for (float pitch : new float[]{-64.0F, 47.0F}) {
            float yaw = pitch < 0.0F ? 137.0F : -116.0F;
            var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "paralysis-look"));
            var corrections = new ArrayList<ClientboundPlayerPositionPacket>();
            var listener = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player, net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundPlayerPositionPacket correction) {
                        corrections.add(correction);
                    }
                }
            };
            player.moveTo(origin.x, origin.y, origin.z, yaw, pitch);
            player.addEffect(effect(160, 0));
            test.assertTrue(Paralysis.isActive(player) && player.getYRot() == yaw && player.getXRot() == pitch,
                    "Onset changed the player's look");
            listener.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(origin.x + 1, origin.y, origin.z, true));
            test.assertTrue(corrections.size() == 1, "Expected one server position correction");
            var correction = corrections.get(0);
            test.assertTrue(correction.getRelativeArguments().containsAll(Set.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT))
                            && correction.getYRot() == 0.0F && correction.getXRot() == 0.0F,
                    "Position correction would turn the camera (yaw delta " + correction.getYRot()
                            + ", pitch delta " + correction.getXRot() + ")");
            test.assertTrue(player.position().equals(origin) && player.getYRot() == yaw && player.getXRot() == pitch,
                    "Correction must reject the move and preserve server-side look");
            listener.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(correction.getId()));
            listener.handleMovePlayer(new ServerboundMovePlayerPacket.Rot(yaw + 11.0F, pitch + 5.0F, true));
            test.assertTrue(player.getYRot() == yaw + 11.0F && player.getXRot() == pitch + 5.0F,
                    "Mouse look must continue during the bout");
            player.removeEffect(ModEffects.PARALYSIS);
            test.assertTrue(!Paralysis.isActive(player) && player.getYRot() == yaw + 11.0F && player.getXRot() == pitch + 5.0F,
                    "Ending the bout changed the player's look");
        }
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void blocksPlayerCombatUseAndMining(GameTestHelper test) {
        var level = test.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "paralysis-qa"));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        var block = new BlockPos(3, 2, 5);
        test.setBlock(block, Blocks.STONE);
        var absolute = test.absolutePos(block);
        Vec3 playerPos = Vec3.atBottomCenterOf(absolute.south());
        player.moveTo(playerPos.x, playerPos.y, playerPos.z, 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.gameMode.handleBlockBreakAction(absolute, Action.START_DESTROY_BLOCK, Direction.SOUTH,
                level.getMaxBuildHeight(), 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        player.startUsingItem(InteractionHand.MAIN_HAND);
        test.assertTrue(player.isUsingItem(), "Expected an active bow draw");
        player.addEffect(effect(160, 0));
        test.assertTrue(!player.isUsingItem(), "Bow draw was not interrupted");
        player.gameMode.handleBlockBreakAction(absolute, Action.STOP_DESTROY_BLOCK, Direction.SOUTH,
                level.getMaxBuildHeight(), 1);
        for (int i = 0; i < 18; i++) {
            player.gameMode.tick();
        }
        test.assertBlockPresent(Blocks.STONE, block);

        var target = test.spawn(EntityType.PIG, 3.5F, 2.5F, 7.5F);
        float health = target.getHealth();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.IRON_CUTLASS.get()));
        player.attack(target);
        test.assertTrue(target.getHealth() == health, "Melee damage passed during paralysis");

        for (var item : new net.minecraft.world.item.Item[] {Items.BOW, Items.CROSSBOW, Items.POTION, Items.BREAD}) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            player.startUsingItem(InteractionHand.MAIN_HAND);
            test.assertTrue(!player.isUsingItem(), "Active bout allowed use of " + item);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BARNACLE_FLINTLOCK.get()));
        test.assertTrue(!FlintlockItem.fireSelected(player), "Barnacle flintlock fired while paralyzed");
        ItemStack harpoon = new ItemStack(ModItems.harpoon(HarpoonVariant.IRON));
        player.setItemInHand(InteractionHand.MAIN_HAND, harpoon);
        test.assertTrue(!harpoon.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                        && harpoon.getCount() == 1 && !player.getCooldowns().isOnCooldown(harpoon.getItem()),
                "Paralysis did not stop the harpoon or consumed it while blocking the throw");

        for (FlintlockItem gun : new FlintlockItem[]{ModItems.FLINTLOCK_PISTOL.get(), ModItems.BLUNDERBUSS.get()}) {
            var loadedPlayer = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            Vec3 dry = test.absoluteVec(new Vec3(3.5F, 15.0F, 5.5F));
            loadedPlayer.moveTo(dry.x, dry.y, dry.z, 0.0F, 0.0F);
            loadedPlayer.setNoGravity(true);
            var stack = new ItemStack(gun);
            loadedPlayer.setItemInHand(InteractionHand.MAIN_HAND, stack);
            loadedPlayer.getInventory().add(new ItemStack(ModItems.GRAPESHOT.get(), 8));
            test.assertTrue(FlintlockItem.toggleReload(loadedPlayer)
                            && loadedPlayer.isUsingItem(), "Expected to reload " + gun);
            for (int i = 0; i < FlintlockItem.RELOAD_TICKS; i++) {
                loadedPlayer.tick();
            }
            test.assertTrue(FlintlockItem.isLoaded(stack), "Expected " + gun + " to be loaded for the shot test");
            loadedPlayer.releaseUsingItem();
            loadedPlayer.addEffect(effect(160, 2));
            test.assertTrue(!FlintlockItem.fireSelected(loadedPlayer) && FlintlockItem.isLoaded(stack),
                    gun + " fired or lost its loaded state during paralysis");
        }

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FLINTLOCK_PISTOL.get()));
        player.getInventory().add(new ItemStack(ModItems.GRAPESHOT.get(), 8));
        test.assertTrue(!FlintlockItem.toggleReload(player), "Reload key bypassed paralysis");
        player.removeEffect(ModEffects.PARALYSIS);
        player.setPos(test.absoluteVec(new Vec3(3.5, 15, 5.5)));
        FlintlockItem.toggleReload(player);
        test.assertTrue(FlintlockItem.isReloading(player), "Expected reload after the bout cleared");
        // Use a fresh player for an immediate second onset rather than bypassing the reapplication guard.
        var reloadPlayer = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        reloadPlayer.setPos(player.position());
        reloadPlayer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BLUNDERBUSS.get()));
        reloadPlayer.getInventory().add(new ItemStack(ModItems.GRAPESHOT.get(), 2));
        FlintlockItem.toggleReload(reloadPlayer);
        test.assertTrue(FlintlockItem.isReloading(reloadPlayer), "Expected reload to start");
        reloadPlayer.addEffect(effect(160, 1));
        test.assertTrue(!reloadPlayer.isUsingItem() && !FlintlockItem.isLoaded(reloadPlayer.getMainHandItem()),
                "Reload was not interrupted cleanly");
        test.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 125)
    public static void pausesMobNavigationAndResumesAttack(GameTestHelper test) {
        var mob = new GoalProbe(test.getLevel());
        Vec3 spawn = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(3, 2, 4)));
        mob.setPos(spawn);
        test.getLevel().addFreshEntity(mob);
        var target = test.spawn(EntityType.PIG, 5.0F, 2.0F, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        mob.setNoGravity(true);
        mob.setTarget(target);
        mob.getNavigation().moveTo(target, 1.0D);
        mob.addEffect(effect(170, 0));
        float health = target.getHealth();
        test.assertTrue(mob.getNavigation().isDone() && mob.getTarget() == target, "Onset failed to suspend navigation");
        test.assertTrue(!mob.doHurtTarget(target) && target.getHealth() == health, "Mob melee passed during a bout");
        test.runAfterDelay(7, () -> test.assertTrue(mob.getNavigation().isDone() && mob.goalTicks == 0
                        && target.getHealth() == health,
                "Mob resumed an action before the end of the minimum bout"));
        test.succeedWhen(() -> test.assertTrue(!Paralysis.isActive(mob) && mob.goalTicks > 0 && target.getHealth() < health,
                "Mob did not resume its attack after the bout"));
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 55)
    public static void preservesPassiveMovementDamageAndDeath(GameTestHelper test) {
        var airborne = test.spawn(EntityType.PIG, 3.5F, 5.5F, 3.5F);
        double height = airborne.getY();
        double x = airborne.getX();
        var launchedArrow = new Arrow(test.getLevel(), airborne, new ItemStack(Items.ARROW), null);
        launchedArrow.shoot(0.0D, 0.0D, 1.0D, 0.5F, 0.0F);
        test.assertTrue(test.getLevel().addFreshEntity(launchedArrow), "Expected the first projectile to launch");
        airborne.addEffect(effect(170, 0));
        var blockedArrow = new Arrow(test.getLevel(), airborne, new ItemStack(Items.ARROW), null);
        test.assertTrue(!test.getLevel().addFreshEntity(blockedArrow), "Paralyzed owner launched a new projectile");
        test.assertTrue(!launchedArrow.isRemoved(), "Onset removed a previously launched projectile");
        airborne.push(0.2D, 0.0D, 0.0D);
        test.setBlock(new BlockPos(7, 1, 4), Blocks.STONE);
        test.setBlock(new BlockPos(8, 1, 4), Blocks.STONE);
        test.setBlock(new BlockPos(6, 2, 4), Blocks.WATER);
        test.setBlock(new BlockPos(7, 2, 4), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 2));
        test.setBlock(new BlockPos(8, 2, 4), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 4));
        var swimmer = test.spawn(EntityType.PIG, 7.5F, 2.1F, 4.5F);
        double waterX = swimmer.getX();
        swimmer.addEffect(effect(170, 0));
        float health = airborne.getHealth();
        airborne.setAirSupply(1);
        airborne.hurt(airborne.damageSources().inFire(), 1.0F);
        test.assertTrue(airborne.getHealth() < health, "Environment damage was suppressed");
        var source = test.spawn(EntityType.ZOMBIE, 4.5F, 2.0F, 6.5F);
        source.setNoAi(true);
        test.runAfterDelay(7, () -> {
            test.assertTrue(airborne.getY() < height && airborne.getX() > x, "Gravity or external impulse was suppressed");
            test.assertTrue(swimmer.getX() > waterX, "Water current did not push the affected entity");
            swimmer.hurt(swimmer.damageSources().mobAttack(source), 100.0F);
            test.assertTrue(swimmer.isDeadOrDying() && !Paralysis.isActive(swimmer), "Normal attacks or death were suppressed");
            test.succeed();
        });
    }

    private static MobEffectInstance effect(int duration, int amplifier) {
        return new MobEffectInstance(ModEffects.PARALYSIS, duration, amplifier);
    }

    private static void assertRandomRange(GameTestHelper test, int min, int max, java.util.function.IntSupplier roll) {
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int i = 0; i < 4096; i++) {
            int value = roll.getAsInt();
            lowest = Math.min(lowest, value);
            highest = Math.max(highest, value);
        }
        test.assertTrue(lowest == min && highest == max, "Random bounds excluded endpoints or exceeded the expected range");
    }

    private static final class Bout {
        private final LivingEntity mob;
        private long lastStart;
        private int remaining;
        private int length;
        private int starts = 1;

        private Bout(LivingEntity mob, long start, int remaining) {
            this.mob = mob;
            lastStart = start;
            this.remaining = remaining;
            this.length = remaining;
        }
    }

    private static final class GoalProbe extends IronGolem {
        private int goalTicks;

        private GoalProbe(ServerLevel level) {
            super(EntityType.IRON_GOLEM, level);
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new Goal() {
                @Override
                public boolean canUse() {
                    return getTarget() != null;
                }

                @Override
                public void tick() {
                    goalTicks++;
                    LivingEntity target = getTarget();
                    if (target != null) {
                        doHurtTarget(target);
                    }
                }
            });
        }
    }
}
