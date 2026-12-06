package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.monster.AbstractAdultDrowned;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.entity.monster.DrownedFisherman;
import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DrownedSpawnCombatGameTests {
    private static final String ROOM = "predator_waterway";
    private static final BlockPos START = new BlockPos(2, 2, 4);

    @GameTest(template = ROOM, batch = "captain_spawn_combat", timeoutTicks = 850)
    public static void captainFindsTargetsAcrossSpawnPaths(GameTestHelper test) {
        new CombatTrial(test, ModEntityTypes.DROWNED_CAPTAIN.get(), ModItems.DROWNED_CAPTAIN_SPAWN_EGG.get()).start();
    }

    @GameTest(template = ROOM, batch = "fisherman_spawn_combat", timeoutTicks = 850)
    public static void fishermanFindsTargetsAcrossSpawnPaths(GameTestHelper test) {
        new CombatTrial(test, ModEntityTypes.DROWNED_FISHERMAN.get(), ModItems.DROWNED_FISHERMAN_SPAWN_EGG.get()).start();
    }

    @GameTest(template = ROOM, batch = "sailor_spawn_combat", timeoutTicks = 850)
    public static void sailorFindsTargetsAcrossSpawnPaths(GameTestHelper test) {
        new CombatTrial(test, ModEntityTypes.DROWNED_SAILOR.get(), ModItems.DROWNED_SAILOR_SPAWN_EGG.get()).start();
    }

    @GameTest(template = ROOM, batch = "invalid_captain_anchor", timeoutTicks = 210)
    public static void staleCaptainBindingCannotBlockCombat(GameTestHelper test) {
        new CombatTrial(test, ModEntityTypes.DROWNED_CAPTAIN.get(), ModItems.DROWNED_CAPTAIN_SPAWN_EGG.get())
                .startWithInvalidAnchor();
    }

    @GameTest(template = ROOM, batch = "invalid_captain_anchor")
    public static void captainValidatesSavedShipwreckDimensionAndBounds(GameTestHelper test) {
        var captain = ModEntityTypes.DROWNED_CAPTAIN.get().create(test.getLevel());
        var home = test.absolutePos(START);
        var saved = new CompoundTag();
        saved.put("Shipwreck", NbtUtils.writeBlockPos(home));
        captain.readAdditionalSaveData(saved);
        test.assertTrue(home.equals(captain.shipwreck()), "Saved coordinates without a dimension must still bind");

        saved.putString("ShipwreckDimension", "minecraft:the_nether");
        saved.putBoolean("ReturningToShipwreck", true);
        captain.readAdditionalSaveData(saved);
        test.assertTrue(captain.shipwreck() == null, "An anchor in a different dimension must be inactive");

        saved.putString("ShipwreckDimension", test.getLevel().dimension().location().toString());
        saved.put("Shipwreck", NbtUtils.writeBlockPos(home.atY(test.getLevel().getMaxBuildHeight())));
        captain.readAdditionalSaveData(saved);
        test.assertTrue(captain.shipwreck() == null, "An anchor outside build height must be inactive");
        test.succeed();
    }

    private enum Stage {
        DRY_DAY, CREATIVE_NIGHT, EGG_COMBAT, WET_COMMAND, NBT_COMMAND, RELOADED, INVALID_ANCHOR
    }

    private static final class CombatTrial {
        private final GameTestHelper test;
        private final ServerLevel level;
        private final EntityType<? extends AbstractAdultDrowned> type;
        private final SpawnEggItem egg;
        private final CombatTarget target;
        private final long oldTime;
        private AbstractAdultDrowned mob;
        private Stage stage;
        private long stageStart;

        private CombatTrial(GameTestHelper test, EntityType<? extends AbstractAdultDrowned> type, SpawnEggItem egg) {
            this.test = test;
            this.level = test.getLevel();
            this.type = type;
            this.egg = egg;
            this.oldTime = level.getDayTime();
            this.target = new CombatTarget(level);
        }

        private void start() {
            fillLane(false);
            setTime(6000);
            var floor = test.absolutePos(START.below());
            var creator = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            creator.setItemInHand(InteractionHand.MAIN_HAND, egg.getDefaultInstance());
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false);
            test.assertTrue(egg.useOn(new UseOnContext(creator, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Could not spawn with the egg");
            begin(Stage.DRY_DAY, spawnedAtStart());
        }

        private void startWithInvalidAnchor() {
            fillLane(false);
            setTime(18000);
            // An empty compound previously became an origin anchor and the loaded return flag blocked combat.
            begin(Stage.INVALID_ANCHOR, summon("{Shipwreck:{},ReturningToShipwreck:1b,UseReacquireRadius:1b}"));
        }

        private void begin(Stage first, AbstractAdultDrowned spawned) {
            mob = spawned;
            moveTarget();
            target.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            level.players().add(target);
            advance(first);
            test.onEachTick(this::tick);
        }

        private void tick() {
            try {
                test.assertTrue(mob.isAlive(), "Fixture entity died during " + stage);
                long elapsed = test.getTick() - stageStart;
                switch (stage) {
                    case DRY_DAY -> {
                        test.assertTrue(level.isDay() && !target.isInWater() && mob.getTarget() == null,
                                "A dry daytime player bypassed the inherited drowned filter");
                        if (elapsed >= 35) {
                            setTime(18000);
                            target.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
                            advance(Stage.CREATIVE_NIGHT);
                        }
                    }
                    case CREATIVE_NIGHT -> {
                        test.assertTrue(mob.getTarget() == null, "A creative player became an autonomous target");
                        if (elapsed >= 25) {
                            if (mob instanceof DrownedCaptain) {
                                mob.setPos(test.absoluteVec(Vec3.atBottomCenterOf(START)));
                                mob.setDeltaMovement(Vec3.ZERO);
                            }
                            target.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                            advance(Stage.EGG_COMBAT);
                        }
                    }
                    default -> {
                        if (mob.getTarget() == target && attacked()) {
                            nextCombat();
                        } else {
                            test.assertTrue(elapsed < 180, type + " did not acquire and attack during " + stage
                                    + " (age=" + mob.tickCount + ", target=" + mob.getTarget()
                                    + ", mob=" + mob.position() + ", player=" + target.position() + ")");
                        }
                    }
                }
            } catch (RuntimeException failure) {
                cleanup();
                throw failure;
            }
        }

        private void nextCombat() {
            if (stage == Stage.EGG_COMBAT || stage == Stage.NBT_COMMAND) {
                double startX = test.absoluteVec(Vec3.atBottomCenterOf(START)).x;
                test.assertTrue(mob.getX() > startX + 0.8, "Did not pursue the target before attacking in " + stage);
            }
            switch (stage) {
                case EGG_COMBAT -> {
                    mob.discard();
                    fillLane(true);
                    setTime(6000);
                    mob = summon("");
                    placeTargetAt(7);
                    advance(Stage.WET_COMMAND);
                }
                case WET_COMMAND -> {
                    test.assertTrue(level.isDay() && target.isInWater(), "Expected a daytime water target");
                    mob.discard();
                    fillLane(false);
                    setTime(18000);
                    mob = summon("{PersistenceRequired:1b}");
                    moveTarget();
                    advance(Stage.NBT_COMMAND);
                }
                case NBT_COMMAND -> {
                    var home = test.absolutePos(START);
                    if (mob instanceof DrownedCaptain captain) {
                        captain.bindShipwreck(home);
                    }
                    var stored = mob.saveWithoutId(new CompoundTag());
                    mob.discard();
                    mob = type.create(level);
                    mob.load(stored);
                    mob.setPos(test.absoluteVec(Vec3.atBottomCenterOf(START)));
                    mob.setDeltaMovement(Vec3.ZERO);
                    if (mob instanceof DrownedCaptain captain) {
                        test.assertTrue(home.equals(captain.shipwreck()), "Valid shipwreck binding did not survive reload");
                    }
                    test.assertTrue(level.addFreshEntity(mob), "Reloaded entity could not join");
                    advance(Stage.RELOADED);
                }
                case RELOADED, INVALID_ANCHOR -> {
                    if (stage == Stage.INVALID_ANCHOR && mob instanceof DrownedCaptain captain) {
                        test.assertTrue(captain.shipwreck() == null, "Malformed anchor was treated as an active shipwreck");
                    }
                    cleanup();
                    test.succeed();
                }
                default -> throw new IllegalStateException("Unexpected combat stage " + stage);
            }
        }

        private void advance(Stage next) {
            stage = next;
            stageStart = test.getTick();
            target.hit = false;
        }

        private boolean attacked() {
            return target.hit || mob instanceof DrownedFisherman && !level.getEntitiesOfClass(HarpoonProjectile.class,
                    mob.getBoundingBox().inflate(20), shot -> shot.getOwner() == mob).isEmpty();
        }

        private void moveTarget() {
            int x = type == ModEntityTypes.DROWNED_FISHERMAN.get() ? 13
                    : type == ModEntityTypes.DROWNED_CAPTAIN.get() ? 7 : 10;
            placeTargetAt(x);
        }

        private void placeTargetAt(int x) {
            target.setPos(test.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(x, 2, 4))));
        }

        private AbstractAdultDrowned summon(String nbt) {
            var pos = test.absoluteVec(Vec3.atBottomCenterOf(START));
            var server = level.getServer();
            String command = String.format(java.util.Locale.ROOT, "summon %s %.3f %.3f %.3f",
                    EntityType.getKey(type), pos.x, pos.y, pos.z);
            if (!nbt.isEmpty()) {
                command += " " + nbt;
            }
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level)
                    .withPermission(4).withSuppressedOutput(), command);
            return spawnedAtStart();
        }

        private AbstractAdultDrowned spawnedAtStart() {
            var mobs = level.getEntitiesOfClass(AbstractAdultDrowned.class, new AABB(test.absolutePos(START)),
                    candidate -> candidate.getType() == type);
            test.assertTrue(mobs.size() == 1, "Expected one spawned " + type + ", found " + mobs.size());
            if (mobs.get(0) instanceof DrownedCaptain captain) {
                test.assertTrue(captain.getMaxHealth() == 70.0F && captain.getHealth() == 70.0F,
                        "A new captain must spawn at full 70 HP");
            }
            return mobs.get(0);
        }

        private void fillLane(boolean water) {
            for (var pos : BlockPos.betweenClosed(1, 1, 2, 14, 5, 6)) {
                boolean wall = pos.getY() == 1 || pos.getY() == 5 || pos.getZ() == 2 || pos.getZ() == 6
                        || pos.getX() == 1 || pos.getX() == 14;
                test.setBlock(pos, wall ? Blocks.STONE : water ? Blocks.WATER : Blocks.AIR);
            }
        }

        private void setTime(long tick) {
            level.setDayTime(tick);
            level.updateSkyBrightness();
        }

        private void cleanup() {
            level.players().remove(target);
            mob.discard();
            setTime(oldTime);
        }
    }

    private static final class CombatTarget extends FakePlayer {
        private boolean hit;

        private CombatTarget(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "DrownedCombatTest"));
        }

        @Override
        public boolean isInWater() {
            // Forge fake players do not run the fluid refresh in Player.tick.
            return level().getFluidState(blockPosition()).is(FluidTags.WATER);
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (source.getEntity() instanceof AbstractAdultDrowned && amount > 0.0F) {
                hit = true;
                return true;
            }
            return false;
        }
    }
}
