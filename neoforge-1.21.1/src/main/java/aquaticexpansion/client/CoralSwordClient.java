package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.CoralSwordPoses.Pose;
import aquaticexpansion.client.renderer.CoralBubbleRenderer;
import aquaticexpansion.entity.projectile.CoralBubbleProjectile;
import aquaticexpansion.item.CoralSwordItem;
import aquaticexpansion.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Quaternionf;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class CoralSwordClient {
    private static final Map<AbstractClientPlayer, EnumMap<InteractionHand, Motion>> MOTIONS = new WeakHashMap<>();
    private static final Set<CoralBubbleProjectile> PENDING_RELEASES = new HashSet<>();
    private static final ModelResourceLocation CORAL_MODEL = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "item/coral_swords/coral_sword_held"));
    private static final ModelResourceLocation CURSED_MODEL = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "item/coral_swords/cursed_coral_sword_held"));
    @Nullable private static CoralSwordPoses poses;

    private CoralSwordClient() {}

    @EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
    public static final class Resources {
        @SubscribeEvent
        public static void models(ModelEvent.RegisterAdditional event) {
            event.register(CORAL_MODEL);
            event.register(CURSED_MODEL);
        }

        @SubscribeEvent
        public static void load(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> poses = CoralSwordPoses.load(resources));
        }
    }

    @Nullable
    public static CoralSwordPoses.Bubbles bubbles() {
        return poses == null ? null : poses.bubbles();
    }

    private static Motion motion(AbstractClientPlayer actor, InteractionHand hand) {
        return MOTIONS.computeIfAbsent(actor, key -> new EnumMap<>(InteractionHand.class))
                .computeIfAbsent(hand, key -> new Motion());
    }

    public static void onSwing(LivingEntity entity, InteractionHand hand) {
        if (poses != null && entity instanceof AbstractClientPlayer actor
                && actor.getItemInHand(hand).getItem() instanceof CoralSwordItem) {
            var motion = motion(actor, hand);
            if (!motion.charging) motion.action = new Action("thrust", actor.tickCount, null);
        }
    }

    @SubscribeEvent
    public static void onRelease(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide && event.getEntity() instanceof CoralBubbleProjectile bubble) {
            PENDING_RELEASES.add(bubble);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;

        if (level == null || poses == null) {
            PENDING_RELEASES.clear();
            return;
        }
        // The Forge spawn hook can fire before the packet's owner and hand data have been read.
        PENDING_RELEASES.removeIf(bubble -> {
            if (bubble.level() != level || bubble.flightTicks() >= clip("release").duration()) return true;
            if (!(bubble.getOwner() instanceof AbstractClientPlayer actor)) return bubble.isRemoved();
            var motion = motion(actor, bubble.releaseHand());
            motion.charging = false;
            motion.action = new Action("release", actor.tickCount - bubble.flightTicks(), motion.chargePose);
            return true;
        });
        for (var actor : level.players()) {
            for (var hand : InteractionHand.values()) {
                var stack = actor.getItemInHand(hand);
                if (!(stack.getItem() instanceof CoralSwordItem)) {
                    var motions = MOTIONS.get(actor);
                    if (motions != null) motions.remove(hand);
                    continue;
                }
                var motion = motion(actor, hand);
                boolean busy = stack.is(ModItems.CURSED_CORAL_SWORD.get()) && actor.isUsingItem()
                        && actor.getUsedItemHand() == hand && ItemStack.isSameItem(stack, actor.getUseItem());
                if (motion.action != null && actor.tickCount - motion.action.start >= clip(motion.action.name).duration()) {
                    motion.action = null;
                }
                if (busy && (motion.action == null || !motion.action.name.equals("release"))) {
                    motion.charging = true;
                    motion.action = null;
                    motion.chargePose = chargePose(actor.getTicksUsingItem());
                } else if (motion.charging) {
                    motion.charging = false;
                    motion.action = new Action("cancel", actor.tickCount, motion.chargePose);
                }
            }
        }
    }

    private static CoralSwordPoses.Clip clip(String name) {
        return poses.clips().get(name);
    }

    private static Pose chargePose(float ticks) {
        float duration = CoralSwordItem.CHARGE_TICKS;
        if (ticks >= duration) return clip("charged_hold").sample(ticks - duration);
        float start = duration * 0.25F;
        if (ticks < start) return clip("charge_start").sample(ticks * clip("charge_start").duration() / start);
        return clip("charge").sample((ticks - start) * clip("charge").duration() / (duration - start));
    }

    @Nullable
    private static Sample sample(AbstractClientPlayer actor, InteractionHand hand, float partial, boolean idle) {
        if (poses == null) return null;
        Motion motion = motion(actor, hand);
        if (motion.charging) {
            float age = actor.getTicksUsingItem() + partial;
            return new Sample(chargePose(age), Mth.clamp(age / 1.5F, 0, 1), age, "charge");
        }
        Action action = motion.action;
        if (action != null) {
            var clip = clip(action.name);
            float time = Math.max(0, actor.tickCount - action.start + partial);
            if (time < clip.duration()) {
                Pose target = clip.sample(time);
                if (action.from != null && action.name.equals("cancel")) {
                    target = action.from.lerp(clip("idle").sample(0), time / clip.duration());
                } else if (action.from != null && time < 2) {
                    target = action.from.lerp(target, time / 2);
                }
                float fade = Mth.clamp(Math.min(time, clip.duration() - time) / 1.25F, 0, 1);
                if (action.from != null) fade = Mth.clamp((clip.duration() - time) / 1.25F, 0, 1);
                return new Sample(target, fade, time, action.name);
            }
        }
        return idle ? new Sample(clip("idle").sample(actor.tickCount + partial), 0, 0, "idle") : null;
    }

    private static HumanoidArm armFor(AbstractClientPlayer actor, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? actor.getMainArm() : actor.getMainArm().getOpposite();
    }

    private static Pose forArm(Pose pose, HumanoidArm arm) {
        return arm == HumanoidArm.LEFT ? pose.mirror() : pose;
    }

    public static boolean overridesSwing(LivingEntity actor) {
        return poses != null && actor instanceof AbstractClientPlayer && actor.swinging && actor.swingingArm != null
                && actor.getItemInHand(actor.swingingArm).getItem() instanceof CoralSwordItem;
    }

    public static void poseThirdPerson(HumanoidModel<?> model, LivingEntity entity) {
        if (!(entity instanceof AbstractClientPlayer actor)) return;
        for (var hand : InteractionHand.values()) {
            if (!(actor.getItemInHand(hand).getItem() instanceof CoralSwordItem)) continue;
            var sample = sample(actor, hand, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), false);
            if (sample == null) continue;
            var side = armFor(actor, hand);
            var arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
            Vec3 grip = forArm(sample.pose, side).grip();
            double dx = -grip.x - arm.x;
            double dy = 2.0 - grip.y - arm.y;
            double dz = -grip.z - arm.z;
            arm.xRot = Mth.lerp(sample.weight, arm.xRot, (float) Math.atan2(dz, Math.hypot(dx, dy)));
            arm.yRot = Mth.lerp(sample.weight, arm.yRot, 0);
            arm.zRot = Mth.lerp(sample.weight, arm.zRot, (float) Math.atan2(-dx, dy));
        }
    }

    public static boolean renderThirdPerson(HumanoidModel<?> model, LivingEntity entity, ItemStack stack, HumanoidArm arm,
                                           PoseStack matrices, MultiBufferSource buffers, int light) {
        if (!(entity instanceof AbstractClientPlayer actor) || !(stack.getItem() instanceof CoralSwordItem)) return false;
        var hand = arm == actor.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var sample = sample(actor, hand, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false), false);
        if (sample == null || sample.weight == 0) return false;
        ModelPart part = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        matrices.pushPose();
        model.translateToHand(arm, matrices);
        matrices.translate(0, 0.55, 0);
        matrices.mulPose(new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).invert());
        drawSword(stack, arm, forArm(sample.pose, arm), sample, matrices, buffers, light, true);
        matrices.popPose();
        return true;
    }

    @SubscribeEvent
    public static void renderHand(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var actor = mc.player;
        var stack = event.getItemStack();
        if (actor == null || actor.isSpectator() || actor.isScoping() || event.isCanceled()
                || !(stack.getItem() instanceof CoralSwordItem)) return;
        var sample = sample(actor, event.getHand(), event.getPartialTick(), true);
        if (sample == null) return;
        var arm = armFor(actor, event.getHand());
        var pose = forArm(sample.pose, arm);
        var matrices = event.getPoseStack();
        var buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        event.setCanceled(true);
        matrices.pushPose();
        matrices.translate(0, -0.08 - 0.28 * event.getEquipProgress(), -0.38);
        if (!actor.isInvisible() && mc.getEntityRenderDispatcher().getRenderer(actor) instanceof PlayerRenderer renderer) {
            var model = renderer.getModel();
            boolean left = arm == HumanoidArm.LEFT;
            FlintlockClient.drawArm(actor, left ? model.leftArm : model.rightArm, left ? model.leftSleeve : model.rightSleeve,
                    left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE, pose.grip(), Vec3.ZERO,
                    left ? -1 : 1, matrices, buffers, light);
        }
        matrices.translate(pose.grip().x / 16, pose.grip().y / 16, -pose.grip().z / 16);
        drawSword(stack, arm, pose, sample, matrices, buffers, light, false);
        matrices.popPose();
    }

    private static void drawSword(ItemStack stack, HumanoidArm arm, Pose pose, Sample sample,
                                  PoseStack matrices, MultiBufferSource buffers, int light, boolean third) {
        Vec3 angle = pose.angles();
        double elevation = Math.toRadians(angle.x);
        double yaw = Math.toRadians(angle.y);
        float sign = third ? -1 : 1;
        matrices.mulPose(new Quaternionf().rotationTo(0, 1, 0,
                sign * (float) (Math.sin(yaw) * Math.cos(elevation)), sign * (float) Math.sin(elevation),
                -(float) (Math.cos(yaw) * Math.cos(elevation))));
        matrices.mulPose(Axis.YP.rotationDegrees((float) angle.z));
        matrices.scale(poses.scale(), poses.scale(), poses.scale());
        Vec3 origin = new Vec3(8, 8, 8).subtract(poses.anchor()).scale(1.0 / 16);
        matrices.translate(origin.x, origin.y, origin.z);
        var mc = Minecraft.getInstance();
        var model = mc.getModelManager().getModel(stack.is(ModItems.CURSED_CORAL_SWORD.get()) ? CURSED_MODEL : CORAL_MODEL);
        mc.getItemRenderer().render(stack, ItemDisplayContext.NONE, arm == HumanoidArm.LEFT, matrices, buffers,
                light, OverlayTexture.NO_OVERLAY, model);
        if (stack.is(ModItems.CURSED_CORAL_SWORD.get())) drawTipBubbles(sample, matrices, buffers, light);
    }

    private static void drawTipBubbles(Sample sample, PoseStack pose, MultiBufferSource buffers, int light) {
        var settings = poses.bubbles();
        float age = sample.age;
        boolean pulse = sample.name.equals("release") && age >= settings.releaseTick() && age < settings.releaseTick() + 1.8F;
        if (!pulse && !sample.name.equals("charge")) return;
        float rate = age < CoralSwordItem.CHARGE_TICKS
                ? Mth.lerp(age / CoralSwordItem.CHARGE_TICKS, settings.chargeStart(), settings.chargeFull()) : settings.hold();
        int particles = pulse ? settings.count() : Math.round(rate * settings.travelTicks());
        Vec3 tip = poses.tips().get("cursed_coral_sword").subtract(8, 8, 8).scale(1.0 / 16);
        for (int i = 0; i < particles; i++) {
            float phase = pulse ? (age - settings.releaseTick()) * 0.5F : (age / settings.travelTicks() + 0.31F * i) % 1;
            double radius = settings.chargeRadius() / 16.0 * (pulse ? phase : 1 - phase);
            double angle = age * 0.6 + i * 2.4;
            pose.pushPose();
            pose.translate(tip.x + Math.cos(angle) * radius, tip.y + (pulse ? phase * 0.42 : 0.1 * (1 - phase)),
                    tip.z + Math.sin(angle) * radius);
            pose.mulPose(Axis.XP.rotationDegrees(35));
            pose.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(angle)));
            CoralBubbleRenderer.quad(pose, buffers, 0.024F, light, pulse ? 1 - phase : 0.65F);
            pose.popPose();
        }
    }

    private static final class Motion {
        private boolean charging;
        @Nullable private Pose chargePose;
        @Nullable private Action action;
    }

    private record Action(String name, int start, @Nullable Pose from) {}
    private record Sample(Pose pose, float weight, float age, String name) {}
}
