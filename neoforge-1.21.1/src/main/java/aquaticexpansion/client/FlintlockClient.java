package aquaticexpansion.client;

import net.minecraft.client.resources.model.ModelResourceLocation;

import net.neoforged.neoforge.client.event.ClientTickEvent;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.FlintlockPoses;
import aquaticexpansion.client.model.FlintlockPoses.Pose;
import aquaticexpansion.client.model.RiflePoses;
import aquaticexpansion.client.renderer.FlintlockPelletRenderer;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.FlintlockType;
import aquaticexpansion.network.FlintlockNetwork;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class FlintlockClient {
    private static final KeyMapping RELOAD = binding("reload", GLFW.GLFW_KEY_R);
    private static final KeyMapping THRUST = binding("bayonet", GLFW.GLFW_KEY_V);
    private static boolean waitForUseRelease;

    private static KeyMapping binding(String action, int key) {
        return new KeyMapping("key.aquatic_expansion." + action, KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM, key, "key.categories.aquatic_expansion");
    }

    private static final Map<LivingEntity, EnumMap<InteractionHand, Motion>> SHOTS = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> REGENERATING_UNTIL = new WeakHashMap<>();
    private static final Map<LivingEntity, ItemStack> RELOAD_SOUNDS = new WeakHashMap<>();
    private static final Map<LivingEntity, RifleAim> RIFLE_AIMS = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> THRUSTS = new WeakHashMap<>();
    private static final ArrayList<Flash> FLASHES = new ArrayList<>();
    private static final HumanoidModel.ArmPose SINGLE_HAND =
            HumanoidModel.ArmPose.valueOf("AQUATIC_EXPANSION_FLINTLOCK");
    private static final HumanoidModel.ArmPose BOTH_HANDS =
            HumanoidModel.ArmPose.valueOf("AQUATIC_EXPANSION_FLINTLOCK_BOTH");

    public static final IClientItemExtensions ITEM_EXTENSIONS = new IClientItemExtensions() {
        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            Visual motion = visual(entity, hand, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
            return motion == null ? null : motion.bothHands() ? BOTH_HANDS : SINGLE_HAND;
        }
    };

    private FlintlockClient() {
    }

    @EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(RELOAD);
            event.register(THRUST);
        }

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                for (var gun : new FlintlockItem[] {ModItems.FLINTLOCK_PISTOL.get(),
                        ModItems.BLUNDERBUSS.get(), ModItems.BARNACLE_FLINTLOCK.get(),
                        ModItems.FLINTLOCK_RIFLE.get(), ModItems.SPYGLASS_FLINTLOCK_RIFLE.get(),
                        ModItems.BAYONET_FLINTLOCK_RIFLE.get()}) {
                    ItemProperties.register(gun, FlintlockPoses.resource("loaded"),
                            (stack, level, actor, seed) -> isReady(stack, gun.type(), actor) ? 1.0F : 0.0F);
                    ItemProperties.register(gun, FlintlockPoses.resource("reload_progress"),
                            (stack, level, actor, seed) -> actor != null && FlintlockItem.isReloading(actor)
                                    && actor.getUseItem() == stack
                                    ? (float) FlintlockItem.reloadProgress(actor) / gun.reloadTicks() : 0.0F);
                }
            });
        }

        @SubscribeEvent
        public static void registerPoses(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) FlintlockPoses::reload);
            event.registerReloadListener((ResourceManagerReloadListener) RiflePoses::reload);
        }

        @SubscribeEvent
        public static void shotModels(ModelEvent.RegisterAdditional event) {
            for (int frame = 2; frame <= 13; frame++) {
                event.register(ModelResourceLocation.standalone(FlintlockPoses.resource("item/flintlocks/firing/barnacle_frames/" + frame)));
            }
            for (var type : FlintlockType.values()) {
                if (type.rifle()) {
                    event.register(ModelResourceLocation.standalone(RiflePoses.model(type.id() + "_body")));
                    event.register(ModelResourceLocation.standalone(RiflePoses.reloadBody(type)));
                }
            }
            for (var type : new FlintlockType[] {FlintlockType.PISTOL, FlintlockType.BLUNDERBUSS}) {
                event.register(ModelResourceLocation.standalone(FlintlockPoses.reloadPart(type, "body")));
                event.register(ModelResourceLocation.standalone(FlintlockPoses.reloadPart(type, "rod")));
                event.register(ModelResourceLocation.standalone(FlintlockPoses.reloadPart(type, "lock")));
            }
            event.register(ModelResourceLocation.standalone(RiflePoses.reloadLock(FlintlockType.RIFLE)));
            event.register(ModelResourceLocation.standalone(RiflePoses.reloadLock(FlintlockType.BAYONET_RIFLE)));
            event.register(ModelResourceLocation.standalone(RiflePoses.model(FlintlockType.SCOPED_RIFLE.id() + "_aim_body")));
            event.register(ModelResourceLocation.standalone(RiflePoses.model(FlintlockType.BAYONET_RIFLE.id() + "_ramrod")));
            event.register(ModelResourceLocation.standalone(RiflePoses.model("ramrod")));
        }
    }

    public static void onShot(FlintlockNetwork.Shot packet) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null) {
            return;
        }
        LivingEntity shooter = level.getEntity(packet.actor()) instanceof LivingEntity actor ? actor : null;
        if (shooter != null) {
            SHOTS.computeIfAbsent(shooter, ignored -> new EnumMap<>(InteractionHand.class))
                    .put(packet.hand(), new Motion(packet.weapon(), shooter.tickCount, packet.aimed()));
            if (packet.weapon() == FlintlockType.BARNACLE) {
                REGENERATING_UNTIL.put(shooter, shooter.tickCount + FlintlockItem.REGENERATION_TICKS);
            }
        }
        if (packet.weapon() == FlintlockType.BARNACLE) {
            var point = packet.muzzle();
            var direction = packet.direction();
            for (int i = 0; i < 7; i++) {
                var spread = direction.scale(0.16).add(level.random.triangle(0.0, 0.07),
                        level.random.triangle(0.0, 0.07), level.random.triangle(0.0, 0.07));
                level.addParticle(ParticleTypes.SPLASH, point.x, point.y, point.z, spread.x, spread.y, spread.z);
            }
        } else {
            Vec3 muzzle = smokeOrigin(client, shooter, packet);
            FLASHES.add(new Flash(packet.weapon(), packet.weapon().rifle() ? muzzle : packet.muzzle(),
                    level.getGameTime(), packet.aimed(), packet.actor()));
            spawnSmoke(client, level, muzzle, packet.direction());
        }
    }

    private static Vec3 smokeOrigin(Minecraft client, LivingEntity shooter, FlintlockNetwork.Shot packet) {
        if (shooter instanceof AbstractClientPlayer player) {
            var motion = visual(player, packet.hand(), 0.0F);
            if (motion != null) {
                if (motion.rifle() != null) {
                    return modelMuzzle(client, player, motion, motion.rifle().muzzle().scale(1.0 / 16), packet.direction());
                }
                var clip = FlintlockPoses.clip(packet.weapon(), motion.arm());
                if (clip != null && clip.muzzleAnchorItem() != null) {
                    return modelMuzzle(client, player, motion, clip.muzzleFromGrip(), packet.direction());
                }
            }
        }
        return packet.muzzle().add(packet.direction().scale(0.45));
    }

    private static Vec3 modelMuzzle(Minecraft client, AbstractClientPlayer player, Visual motion, Vec3 anchor, Vec3 forward) {
        var transform = new PoseStack();
        boolean firstPerson = player == client.getCameraEntity() && client.options.getCameraType().isFirstPerson();
        if (firstPerson) {
            Vec3 grip = motion.pose().grip();
            transform.translate(grip.x / 16, cameraY(motion) + grip.y / 16, -0.26 - grip.z / 16);
            transformWeapon(motion, transform, false);
            var offset = transform.last().pose().transformPosition(new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z));
            Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
            Vec3 up = right.cross(forward).normalize();
            return player.getEyePosition().add(right.scale(offset.x)).add(up.scale(offset.y)).subtract(forward.scale(offset.z));
        }

        // Reuse the grip and item transforms in the player's third-person model space.
        transform.mulPose(Axis.YP.rotationDegrees(180.0F - player.yBodyRot));
        float swim = player.getSwimAmount(1.0F);
        if (swim > 0.0F) {
            float pitch = player.isInWater() ? -90.0F - player.getXRot() : -90.0F;
            transform.mulPose(Axis.XP.rotationDegrees(swim * pitch));
            if (player.isVisuallySwimming()) transform.translate(0.0, -1.0, 0.3);
        }
        transform.scale(-0.9375F, -0.9375F, 0.9375F);
        transform.translate(0.0, -1.501, 0.0);
        translateThirdPersonGrip(player, motion.pose().grip(), transform);
        transformWeapon(motion, transform, true);
        var offset = transform.last().pose().transformPosition(new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z));
        return player.position().add(offset.x, offset.y, offset.z);
    }

    private static void spawnSmoke(Minecraft client, ClientLevel level, Vec3 muzzle, Vec3 direction) {
        if (client.options.particles().get() == ParticleStatus.MINIMAL
                || client.gameRenderer.getMainCamera().getPosition().distanceToSqr(muzzle) > 32.0 * 32.0) {
            return;
        }
        // A swimmer can fire with eyes clear while the animated muzzle is just below the surface.
        var block = BlockPos.containing(muzzle);
        var fluid = level.getFluidState(block);
        if (fluid.is(FluidTags.WATER)) {
            double surface = block.getY() + fluid.getHeight(level, block);
            muzzle = new Vec3(muzzle.x, Math.max(muzzle.y, surface + 0.04), muzzle.z);
        }
        var random = level.random;
        for (int i = 0; i < 6; i++) {
            var smoke = client.particleEngine.createParticle(ParticleTypes.SMOKE,
                    muzzle.x + random.triangle(0.0, 0.035), muzzle.y + random.triangle(0.0, 0.035),
                    muzzle.z + random.triangle(0.0, 0.035),
                    direction.x * 0.055 + random.triangle(0.0, 0.035),
                    direction.y * 0.055 + random.triangle(0.025, 0.018),
                    direction.z * 0.055 + random.triangle(0.0, 0.035));
            if (smoke != null) {
                float gray = 0.48F + 0.18F * random.nextFloat();
                smoke.setColor(gray, gray, gray);
                smoke.scale(0.55F);
                smoke.setLifetime(9 + random.nextInt(5));
            }
        }
    }

    public static void onRegeneration(FlintlockNetwork.Regeneration packet) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(packet.actor()) instanceof LivingEntity actor) {
            REGENERATING_UNTIL.put(actor, actor.tickCount + packet.remaining());
        }
    }

    @SubscribeEvent
    public static void discardKeyboardRepeat(InputEvent.Key event) {
        // KeyboardHandler queues a click for GLFW_REPEAT as well as the initial press.
        if (event.getAction() != GLFW.GLFW_REPEAT) return;
        int key = event.getKey();
        int scan = event.getScanCode();
        if (RELOAD.matches(key, scan)) RELOAD.consumeClick();
        if (THRUST.matches(key, scan)) THRUST.consumeClick();
        var client = Minecraft.getInstance();
        if (client.player != null && usesAttackKey(client.player) && client.options.keyAttack.matches(key, scan)) {
            client.options.keyAttack.consumeClick();
        }
    }

    private static boolean pressed(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }

    private static boolean hasOffhandPistol(LocalPlayer player) {
        return player.getOffhandItem().getItem() instanceof FlintlockItem gun && !gun.type().rifle();
    }

    private static boolean usesAttackKey(LocalPlayer player) {
        var main = player.getMainHandItem();
        return main.getItem() instanceof FlintlockItem || main.isEmpty() && hasOffhandPistol(player);
    }

    public static void handleControls(Minecraft client) {
        var player = client.player;
        boolean reload = pressed(RELOAD);
        boolean thrust = pressed(THRUST);
        if (!client.options.keyUse.isDown() || player == null || !FlintlockItem.holdsRifle(player)) {
            waitForUseRelease = false;
        }
        if (player == null || client.gameMode == null || player.isSpectator() || client.screen != null
                || client.getOverlay() != null || !client.mouseHandler.isMouseGrabbed()) return;
        var main = player.getMainHandItem();
        if (!(main.getItem() instanceof FlintlockItem) && !hasOffhandPistol(player)) return;
        boolean fire = usesAttackKey(player) && pressed(client.options.keyAttack);
        if (!player.isAlive() || player.isHandsBusy() || Paralysis.isActive(player)) return;
        if (InputConstants.isKeyDown(client.getWindow().getWindow(), GLFW.GLFW_KEY_F3)) {
            reload = thrust = false;
        }
        if (thrust && main.is(ModItems.BAYONET_FLINTLOCK_RIFLE.get())
                && client.hitResult instanceof EntityHitResult hit) {
            if (player.isUsingItem()) client.gameMode.releaseUsingItem(player);
            waitForUseRelease = client.options.keyUse.isDown();
            client.gameMode.attack(player, hit.getEntity());
            player.swing(InteractionHand.MAIN_HAND);
        } else if (reload) {
            FlintlockNetwork.requestReload();
        } else if (fire && (!player.isUsingItem() || FlintlockItem.isAiming(player))) {
            if (FlintlockItem.holdsRifle(player) && FlintlockItem.isLoaded(main)) {
                waitForUseRelease = client.options.keyUse.isDown();
            }
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
            FlintlockNetwork.requestFire();
        }
    }

    @SubscribeEvent
    public static void blockGunMelee(InputEvent.InteractionKeyMappingTriggered event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (event.isUseItem() && (waitForUseRelease || event.getHand() == InteractionHand.OFF_HAND) && player != null
                && FlintlockItem.holdsRifle(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (event.isAttack() && player != null && !player.isSpectator() && usesAttackKey(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void keepAimWalkingSpeed(MovementInputUpdateEvent event) {
        var player = event.getEntity();
        if (FlintlockItem.isAiming(player) && !player.isPassenger()) {
            // LocalPlayer applies its 0.2 use-item multiplier after this event.
            event.getInput().leftImpulse *= 5F;
            event.getInput().forwardImpulse *= 5F;
            player.setSprinting(false);
        }
    }

    public static boolean scopedView(LivingEntity actor) {
        RifleAim aim = RIFLE_AIMS.get(actor);
        return FlintlockItem.isAiming(actor) && aim != null && aim.active() && aim.type() == FlintlockType.SCOPED_RIFLE
                && actor.tickCount - aim.start() >= RiflePoses.duration("aim_in");
    }

    private static boolean isReady(ItemStack stack, FlintlockType type, LivingEntity actor) {
        if (type != FlintlockType.BARNACLE) {
            return FlintlockItem.isLoaded(stack);
        }
        if (actor == null) {
            return true;
        }
        return actor.tickCount >= REGENERATING_UNTIL.getOrDefault(actor, 0)
                && (!(actor instanceof LocalPlayer local) || !local.getCooldowns().isOnCooldown(stack.getItem()));
    }

    static void interruptAttackPose(LivingEntity actor) {
        SHOTS.remove(actor);
    }

    private static Visual visual(LivingEntity actor, InteractionHand hand, float partialTick) {
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? actor.getMainArm() : actor.getMainArm().getOpposite();
        if (FlintlockItem.holdsRifle(actor)) {
            return hand == InteractionHand.MAIN_HAND ? rifleVisual(actor, arm, partialTick) : null;
        }
        if (actor.isUsingItem()) {
            if (FlintlockItem.isReloading(actor)) {
                if (actor.getUsedItemHand() != hand) return null;
                var gun = (FlintlockItem) actor.getUseItem().getItem();
                float progress = (FlintlockItem.reloadProgress(actor) + partialTick) / gun.reloadTicks();
                var reload = FlintlockPoses.reload(gun.type(), arm, progress);
                return reload == null ? null : new Visual(hand, arm, reload.pose(), true, -1, null, false, reload);
            }
            if (!(actor.getUseItem().getItem() instanceof FlintlockItem && FlintlockItem.isLoaded(actor.getUseItem()))) {
                return null;
            }
        }
        ItemStack stack = actor.getItemInHand(hand);
        if (!(stack.getItem() instanceof FlintlockItem gun) || gun.type().rifle()) {
            return null;
        }
        boolean ready = isReady(stack, gun.type(), actor);
        var shots = SHOTS.get(actor);
        Motion shot = shots == null ? null : shots.get(hand);
        float age = shot != null && shot.type() == gun.type() ? actor.tickCount - shot.start() + partialTick
                : Float.POSITIVE_INFINITY;
        if (!actor.getItemInHand(otherHand(hand)).isEmpty()) {
            var track = FlintlockPoses.singleHand(gun.type(), arm);
            if (track == null) {
                return null;
            }
            var clip = track.fire();
            float tick = age + clip.immediateFireStartTick();
            return tick < clip.durationTicks()
                    ? renderPose(hand, arm, clip.sample(tick), false, barnacleFrame(gun.type(), tick))
                    : renderPose(hand, arm, track.holding(ready), false, -1);
        }
        boolean twoHandedMain = actor instanceof AbstractClientPlayer && hand == InteractionHand.MAIN_HAND;
        var clip = FlintlockPoses.clip(gun.type(), arm);
        if (clip != null && age < clip.playbackDuration()) {
            float tick = age + clip.immediateFireStartTick();
            Pose firePose = FlintlockPoses.fire(clip, tick);
            if (!twoHandedMain && gun.type().ammo() > 0 && age < 2) {
                var readyPose = FlintlockPoses.reload(gun.type(), arm, 1);
                if (readyPose != null) {
                    float blend = Mth.clamp(age / 2, 0, 1);
                    firePose = arm == HumanoidArm.RIGHT
                            ? new Pose(firePose.grip(), firePose.angles(), firePose.rightPalm(),
                                    readyPose.pose().leftPalm().lerp(firePose.leftPalm(), blend))
                            : new Pose(firePose.grip(), firePose.angles(),
                                    readyPose.pose().rightPalm().lerp(firePose.rightPalm(), blend), firePose.leftPalm());
                }
            }
            return renderPose(hand, arm, firePose, true, barnacleFrame(gun.type(), tick));
        }
        if (twoHandedMain) {
            return renderPose(hand, arm, FlintlockPoses.holding(gun.type(), arm, true), true, -1);
        }
        if (ready && gun.type().ammo() > 0) {
            var reload = FlintlockPoses.reload(gun.type(), arm, 1);
            if (reload != null) return renderPose(hand, arm, reload.pose(), false, -1);
        }
        Pose pose = FlintlockPoses.holding(gun.type(), arm, ready);
        return renderPose(hand, arm, pose, ready, -1);
    }

    private static int barnacleFrame(FlintlockType type, float tick) {
        return type == FlintlockType.BARNACLE ? Mth.floor(tick) : -1;
    }

    private static InteractionHand handForArm(LivingEntity actor, HumanoidArm arm) {
        return arm == actor.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    private static InteractionHand otherHand(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    private static Visual renderPose(InteractionHand hand, HumanoidArm arm, Pose pose, boolean bothHands, int frame) {
        return pose == null ? null : new Visual(hand, arm, pose, bothHands, frame, null, false, null);
    }

    private static Visual rifleVisual(LivingEntity actor, HumanoidArm arm, float partialTick) {
        var stack = actor.getMainHandItem();
        var gun = (FlintlockItem) stack.getItem();
        var type = gun.type();
        var client = Minecraft.getInstance();
        boolean thirdPerson = actor != client.getCameraEntity() || !client.options.getCameraType().isFirstPerson();
        String prefix = type == FlintlockType.SCOPED_RIFLE ? "aim_" : "ads_";
        String clip = FlintlockItem.isLoaded(stack) ? "ready" : "idle";
        float tick = actor.tickCount + partialTick;
        RifleAim aim = RIFLE_AIMS.get(actor);
        var shots = SHOTS.get(actor);
        Motion shot = shots == null ? null : shots.get(InteractionHand.MAIN_HAND);
        Integer thrust = THRUSTS.get(actor);
        if (FlintlockItem.isReloading(actor)) {
            clip = "reload";
            float progress = Mth.clamp((FlintlockItem.reloadProgress(actor) + partialTick) / gun.reloadTicks(), 0F, 1F);
            tick = progress * RiflePoses.duration(clip);
        } else if (type == FlintlockType.BAYONET_RIFLE && thrust != null && tick - thrust < RiflePoses.duration("thrust")) {
            clip = "thrust";
            tick -= thrust;
        } else if (shot != null && shot.type() == type && tick - shot.start() < RiflePoses.duration("fire")) {
            clip = shot.aimed() ? prefix + "fire" : "fire";
            tick -= shot.start();
        } else if (aim != null && aim.type() == type) {
            float age = tick - aim.start();
            if (aim.active() && FlintlockItem.isAiming(actor)) {
                clip = age < RiflePoses.duration(prefix + "in") ? prefix + "in" : prefix + "hold";
                tick = age;
            } else if (!aim.active() && age < RiflePoses.duration(prefix + "out")) {
                clip = prefix + "out";
                tick = age;
            }
        }
        var sample = RiflePoses.sample(type, arm, clip, tick, thirdPerson);
        boolean shortScope = !thirdPerson && type == FlintlockType.SCOPED_RIFLE && clip.startsWith("aim_");
        return sample == null ? null
                : new Visual(InteractionHand.MAIN_HAND, arm, sample.pose(), true, -1, sample, shortScope, null);
    }

    static void poseArms(HumanoidModel<?> model, LivingEntity actor, HumanoidArm arm) {
        Visual motion = visual(actor, handForArm(actor, arm), Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        if (motion == null) {
            return;
        }
        Vec3 bodyShift = motion.rifle() == null ? Vec3.ZERO : motion.rifle().bodyShift();
        if (motion.bothHands() || arm == HumanoidArm.RIGHT) {
            orientArm(model.rightArm, motion.pose().rightPalm().subtract(bodyShift), 5.0);
        }
        if (motion.bothHands() || arm == HumanoidArm.LEFT) {
            orientArm(model.leftArm, motion.pose().leftPalm().subtract(bodyShift), -5.0);
        }
    }

    private static void orientArm(ModelPart arm, Vec3 palm, double shoulderX) {
        double x = shoulderX - palm.x;
        double y = -palm.y;
        double z = -palm.z;
        arm.xRot = (float) Math.atan2(z, Math.hypot(x, y));
        arm.yRot = 0.0F;
        arm.zRot = (float) Math.atan2(-x, y);
    }

    @SubscribeEvent
    public static void prepareMobPose(RenderLivingEvent.Pre<?, ?> event) {
        if (event.getEntity() instanceof AbstractClientPlayer || !(event.getRenderer().getModel() instanceof HumanoidModel<?> model)) {
            return;
        }
        var actor = event.getEntity();
        model.rightArmPose = mobArmPose(actor, HumanoidArm.RIGHT, event.getPartialTick(), model.rightArmPose);
        model.leftArmPose = mobArmPose(actor, HumanoidArm.LEFT, event.getPartialTick(), model.leftArmPose);
    }

    private static HumanoidModel.ArmPose mobArmPose(LivingEntity actor, HumanoidArm arm, float partialTick,
                                                     HumanoidModel.ArmPose original) {
        Visual motion = visual(actor, handForArm(actor, arm), partialTick);
        if (motion != null) {
            return motion.bothHands() ? BOTH_HANDS : SINGLE_HAND;
        }
        return original == BOTH_HANDS || original == SINGLE_HAND ? HumanoidModel.ArmPose.EMPTY : original;
    }

    public static boolean renderThirdPersonWeapon(LivingEntity actor, ItemStack stack, HumanoidArm arm,
                                                  PoseStack pose, MultiBufferSource buffers, int light) {
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        InteractionHand hand = handForArm(actor, arm);
        if (hand == InteractionHand.OFF_HAND && FlintlockItem.holdsRifle(actor)) return true;
        Visual motion = visual(actor, hand, partialTick);
        if (motion == null) {
            Visual other = visual(actor, otherHand(hand), partialTick);
            return other != null && other.bothHands();
        }
        if (!(stack.getItem() instanceof FlintlockItem)) {
            return false;
        }
        Vec3 grip = motion.pose().grip();
        pose.pushPose();
        translateThirdPersonGrip(actor, grip, pose);
        drawWeapon(actor, stack, motion, pose, buffers, light, true);
        pose.popPose();
        return true;
    }

    private static void translateThirdPersonGrip(LivingEntity actor, Vec3 grip, PoseStack pose) {
        pose.translate(-grip.x / 16, ((actor.isCrouching() ? 5.2 : 2.0) - grip.y) / 16,
                ((actor.isCrouching() ? 4.0 : 0.0) - grip.z) / 16);
    }

    @SubscribeEvent
    public static void renderHands(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var actor = mc.player;
        if (actor == null || actor.isSpectator()) {
            return;
        }
        if (FlintlockItem.holdsRifle(actor) && (event.getHand() == InteractionHand.OFF_HAND || scopedView(actor))) {
            event.setCanceled(true);
            return;
        }
        Visual motion = visual(actor, event.getHand(), event.getPartialTick());
        if (motion == null) {
            Visual other = visual(actor, otherHand(event.getHand()), event.getPartialTick());
            if (other != null && other.bothHands()) event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, cameraY(motion) - 0.28 * event.getEquipProgress(), -0.26);
        if (!actor.isInvisible() && mc.getEntityRenderDispatcher().getRenderer(actor) instanceof PlayerRenderer renderer) {
            var model = renderer.getModel();
            boolean left = motion.arm() == HumanoidArm.LEFT;
            Vec3 bodyShift = motion.rifle() == null ? Vec3.ZERO : motion.rifle().bodyShift();
            if (motion.bothHands() || !left) {
                drawArm(actor, model.rightArm, model.rightSleeve, PlayerModelPart.RIGHT_SLEEVE,
                        motion.pose().rightPalm(), bodyShift, 1, pose, event.getMultiBufferSource(), event.getPackedLight());
            }
            if (motion.bothHands() || left) {
                drawArm(actor, model.leftArm, model.leftSleeve, PlayerModelPart.LEFT_SLEEVE,
                        motion.pose().leftPalm(), bodyShift, -1, pose, event.getMultiBufferSource(), event.getPackedLight());
            }
        }
        Vec3 grip = motion.pose().grip();
        pose.translate(grip.x / 16, grip.y / 16, -grip.z / 16);
        drawWeapon(actor, actor.getItemInHand(motion.hand()), motion, pose, event.getMultiBufferSource(),
                event.getPackedLight(), false);
        pose.popPose();
    }

    static void drawArm(AbstractClientPlayer actor, ModelPart arm, ModelPart sleeve, PlayerModelPart sleeveSetting,
                                Vec3 palm, Vec3 bodyShift, int side, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 shoulder = new Vec3(0.52 * side, -0.50, 0.06)
                .add(bodyShift.x / 16, bodyShift.y / 16, -bodyShift.z / 16);
        Vec3 hand = new Vec3(palm.x / 16, palm.y / 16, -palm.z / 16);
        Vec3 reach = hand.subtract(shoulder);
        double length = reach.length();
        Vec3 direction = reach.scale(1.0 / length);
        pose.pushPose();
        pose.translate(shoulder.x, shoulder.y, shoulder.z);
        pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z));
        pose.scale(1.0F, (float) (length * 1.6), 1.0F);
        PartPose savedArm = arm.storePose();
        PartPose savedSleeve = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;
        arm.loadPose(PartPose.ZERO);
        sleeve.loadPose(PartPose.ZERO);
        arm.visible = true;
        sleeve.visible = true;
        var skin = actor.getSkin().texture();
        arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (actor.isModelPartShown(sleeveSetting)) {
            sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        arm.loadPose(savedArm);
        sleeve.loadPose(savedSleeve);
        arm.visible = armVisible;
        sleeve.visible = sleeveVisible;
        pose.popPose();
    }

    private static void drawWeapon(LivingEntity actor, ItemStack stack, Visual motion, PoseStack pose,
                                   MultiBufferSource buffers, int light, boolean thirdPerson) {
        transformWeapon(motion, pose, thirdPerson);
        var client = Minecraft.getInstance();
        var renderer = client.getItemRenderer();
        var reload = motion.flintlockReload();
        if (reload != null && reload.lockPivot() != null && stack.getItem() instanceof FlintlockItem gun) {
            var type = gun.type();
            drawWeaponPart(stack, FlintlockPoses.reloadPart(type, "body"), Vec3.ZERO, pose, buffers, light);
            drawWeaponPart(stack, FlintlockPoses.reloadPart(type, "rod"), reload.rod(), pose, buffers, light);
            drawWeaponLock(stack, FlintlockPoses.reloadPart(type, "lock"), reload.lockPivot(), reload.lockAngle(),
                    pose, buffers, light);
            for (var pellet : reload.ammo()) {
                Vec3 center = pellet.center().scale(1.0 / 16);
                float scale = pellet.scale();
                pose.pushPose();
                pose.translate(center.x, center.y, center.z);
                pose.scale(scale, scale, scale);
                FlintlockPelletRenderer.renderReloadGrapeshot(pose, buffers, light);
                pose.popPose();
            }
            return;
        }
        if (motion.rifle() != null && stack.getItem() instanceof FlintlockItem gun) {
            Vec3 anchor = motion.rifle().anchor();
            pose.translate((8 - anchor.x) / 16, (8 - anchor.y) / 16, (8 - anchor.z) / 16);
            String body = gun.type().id() + (motion.shortScope() ? "_aim_body" : "_body");
            String rod = gun.type() == FlintlockType.BAYONET_RIFLE ? gun.type().id() + "_ramrod" : "ramrod";
            var rifleReload = motion.rifle().reload();
            drawWeaponPart(stack, rifleReload == null ? RiflePoses.model(body) : RiflePoses.reloadBody(gun.type()),
                    Vec3.ZERO, pose, buffers, light);
            drawWeaponPart(stack, RiflePoses.model(rod), motion.rifle().rod(), pose, buffers, light);
            if (rifleReload != null) {
                drawReloadParts(stack, gun.type(), rifleReload, pose, buffers, light);
            }
            return;
        }
        var model = motion.barnacleFrame() < 0 ? renderer.getModel(stack, actor.level(), actor, actor.getId())
                : client.getModelManager().getModel(ModelResourceLocation.standalone(FlintlockPoses.resource("item/flintlocks/firing/barnacle_frames/" + motion.barnacleFrame())));
        renderer.render(stack, ItemDisplayContext.NONE, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, model);
    }

    private static void drawReloadParts(ItemStack stack, FlintlockType type, RiflePoses.ReloadPose reload,
                                        PoseStack pose, MultiBufferSource buffers, int light) {
        drawWeaponLock(stack, RiflePoses.reloadLock(type), reload.lockPivot(), reload.lockAngle(), pose, buffers, light);
        if (reload.slugScale() > 0) {
            Vec3 center = reload.slugCenter().scale(1.0 / 16);
            float scale = reload.slugScale();
            pose.pushPose();
            pose.translate(center.x, center.y, center.z);
            pose.scale(scale, scale, scale);
            FlintlockPelletRenderer.renderReloadSlug(pose, buffers, light);
            pose.popPose();
        }
    }

    private static void drawWeaponLock(ItemStack stack, ResourceLocation part, Vec3 pivotUnits, float angle,
                                       PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 pivot = pivotUnits.scale(1.0 / 16);
        pose.pushPose();
        pose.translate(pivot.x, pivot.y, pivot.z);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(-pivot.x, -pivot.y, -pivot.z);
        drawWeaponPart(stack, part, Vec3.ZERO, pose, buffers, light);
        pose.popPose();
    }

    private static void drawWeaponPart(ItemStack stack, ResourceLocation part, Vec3 offset,
                                      PoseStack pose, MultiBufferSource buffers, int light) {
        var client = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(offset.x / 16, offset.y / 16, offset.z / 16);
        client.getItemRenderer().render(stack, ItemDisplayContext.NONE, false, pose, buffers, light,
                OverlayTexture.NO_OVERLAY, client.getModelManager().getModel(ModelResourceLocation.standalone(part)));
        pose.popPose();
    }

    private static double cameraY(Visual motion) {
        return motion.rifle() == null ? -0.22 : -3.0044 / 16;
    }

    private static void transformWeapon(Visual motion, PoseStack pose, boolean thirdPerson) {
        Vec3 angles = motion.pose().angles();
        if (motion.rifle() != null) {
            if (thirdPerson) pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.mulPose(Axis.YP.rotationDegrees((float) -angles.y));
            pose.mulPose(Axis.XP.rotationDegrees((float) angles.x));
            pose.mulPose(Axis.YP.rotationDegrees(90));
            pose.mulPose(Axis.XP.rotationDegrees((float) angles.z));
            float scale = motion.rifle().scale();
            pose.scale(scale, scale, scale);
            return;
        }
        pose.mulPose(Axis.YP.rotationDegrees((float) (thirdPerson ? 180.0 - angles.y : angles.y)));
        pose.mulPose(Axis.ZP.rotationDegrees((float) (thirdPerson ? -angles.x : angles.x)));
        // In body space the baked item's +Y must point toward the head. Roll about
        // the local muzzle (+X), keeping the forward axis set by yaw and elevation.
        pose.mulPose(Axis.XP.rotationDegrees((float) (thirdPerson ? 180.0 - angles.z : angles.z)));
        float scale = FlintlockPoses.itemScale();
        pose.scale(scale, scale, scale);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.level == null) {
            waitForUseRelease = false;
            SHOTS.clear();
            REGENERATING_UNTIL.clear();
            RELOAD_SOUNDS.clear();
            RIFLE_AIMS.clear();
            THRUSTS.clear();
            FLASHES.clear();
            return;
        }
        RELOAD_SOUNDS.entrySet().removeIf(entry -> entry.getKey().isRemoved()
                || !FlintlockItem.isReloading(entry.getKey()) || entry.getKey().getUseItem() != entry.getValue());
        for (var player : client.level.players()) {
            updateRifleAnimation(player);
            if (FlintlockItem.isReloading(player) && !RELOAD_SOUNDS.containsKey(player)) {
                ItemStack used = player.getUseItem();
                RELOAD_SOUNDS.put(player, used);
                client.getSoundManager().play(new ReloadSound(player, used));
            }
        }
        FLASHES.removeIf(flash -> client.level.getGameTime() - flash.tick() >= 4);
    }

    private static void updateRifleAnimation(AbstractClientPlayer player) {
        if (!(player.getMainHandItem().getItem() instanceof FlintlockItem gun) || !gun.type().rifle()) {
            RIFLE_AIMS.remove(player);
            THRUSTS.remove(player);
            return;
        }
        boolean active = FlintlockItem.isAiming(player);
        RifleAim previous = RIFLE_AIMS.get(player);
        if (active && (previous == null || previous.type() != gun.type() || !previous.active())
                || !active && previous != null && previous.type() == gun.type() && previous.active()) {
            RIFLE_AIMS.put(player, new RifleAim(gun.type(), active, player.tickCount));
        }
        if (gun.type() == FlintlockType.BAYONET_RIFLE && player.swinging && player.swingTime == 1) {
            THRUSTS.put(player, player.tickCount);
        }
    }

    @SubscribeEvent
    public static void renderFlashes(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || FLASHES.isEmpty()) {
            return;
        }
        var client = Minecraft.getInstance();
        var buffers = client.renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        for (Flash flash : FLASHES) {
            var clip = FlintlockPoses.clip(flash.type());
            var rifle = flash.type().rifle() ? RiflePoses.flash() : null;
            var legacy = clip == null ? null : clip.muzzleFlash();
            if (rifle == null && legacy == null) continue;
            boolean firstPerson = client.getCameraEntity() != null && client.getCameraEntity().getId() == flash.actor()
                    && client.options.getCameraType().isFirstPerson();
            float radius = rifle == null ? legacy.sizeItemUnits() * FlintlockPoses.itemScale() / 32F
                    : rifle.radius(RiflePoses.modelScale(), flash.type(), firstPerson, flash.aimed());
            float age = client.level.getGameTime() - flash.tick() + event.getPartialTick().getGameTimeDeltaPartialTick(true);
            for (var frame : rifle == null ? legacy.frames() : rifle.frames()) {
                if (age < frame.startTick() || age >= frame.startTick() + frame.durationTicks()) {
                    continue;
                }
                Vec3 pos = flash.position().subtract(event.getCamera().getPosition());
                pose.pushPose();
                pose.translate(pos.x, pos.y, pos.z);
                pose.mulPose(event.getCamera().rotation());
                var renderType = RenderType.entityTranslucent(frame.image());
                var mesh = buffers.getBuffer(renderType);
                var transform = pose.last();
                for (int i = 0; i < 4; i++) {
                    boolean right = i == 1 || i == 2;
                    boolean top = i >= 2;
                    mesh.addVertex(transform.pose(), right ? radius : -radius, top ? radius : -radius, 0)
                            .setColor(255, 255, 255, 255).setUv(right ? 1 : 0, top ? 0 : 1)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                            .setNormal(transform, 0, 0, 1);
                }
                buffers.endBatch(renderType);
                pose.popPose();
            }
        }
    }

    private record Motion(FlintlockType type, int start, boolean aimed) {}
    private record RifleAim(FlintlockType type, boolean active, int start) {}
    private record Visual(InteractionHand hand, HumanoidArm arm, Pose pose, boolean bothHands, int barnacleFrame,
                          RiflePoses.Sample rifle, boolean shortScope, FlintlockPoses.ReloadSample flintlockReload) {}
    private record Flash(FlintlockType type, Vec3 position, long tick, boolean aimed, int actor) {}

    private static final class ReloadSound extends AbstractTickableSoundInstance {
        private static final float CLIP_TICKS = 56F; // The existing 2.798-second clip.
        private final LivingEntity actor;
        private final ItemStack stack;

        ReloadSound(LivingEntity actor, ItemStack stack) {
            super(ModSoundEvents.FLINTLOCK_RELOAD.get(), SoundSource.PLAYERS, RandomSource.create());
            this.actor = actor;
            this.stack = stack;
            volume = 0.85F;
            if (stack.getItem() instanceof FlintlockItem gun) {
                pitch = CLIP_TICKS / gun.reloadTicks();
            }
            tick();
        }

        @Override
        public void tick() {
            if (!actor.isAlive() || actor.isRemoved() || !FlintlockItem.isReloading(actor) || actor.getUseItem() != stack) {
                stop();
                return;
            }
            x = actor.getX();
            y = actor.getEyeY();
            z = actor.getZ();
        }
    }
}
