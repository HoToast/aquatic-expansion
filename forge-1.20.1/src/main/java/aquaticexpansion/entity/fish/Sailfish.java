package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Sailfish extends AbstractMarinePredator {
    public static final String ID = "sailfish";
    public static final float WIDTH = 1.15F;
    public static final float HEIGHT = 1.06F;
    private static final int FLEE_TICKS = 100;
    private static final int BITE_INTERVAL = 20;
    private static final int PREDATION_KILL_COOLDOWN_TICKS = 1200;
    private static final double SEARCH_RANGE = 16.0;
    private static final double CHASE_RANGE = 32.0;
    private static final double CRUISE_SPEED = 1.0;
    private static final byte BITE_EVENT = 64;
    private static final float BITE_ANIMATION_TICKS = 5.06F;
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "sailfish_prey"));
    private static final TagKey<EntityType<?>> PREDATORS = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "sailfish_predators"));
    // Match the existing pelagic predator's search and recovery cadence.
    private static final HuntSettings HUNT = new HuntSettings(PREY, SEARCH_RANGE, 240, 0.20F,
            2.0, 1.8, 160, 900, 1200, CHASE_RANGE);

    private final PredatorAvoidance avoidance = new PredatorAvoidance(PREDATORS);
    private final SailfishRam ram = new SailfishRam(this);
    @Nullable private WaterFleeGoal.Threat injury;
    private long nextBiteAt;
    private int clientBiteStartedAt = Integer.MIN_VALUE;
    private float previousSailOpenness = 1.0F;
    private float sailOpenness = 1.0F;

    public Sailfish(EntityType<? extends Sailfish> type, Level level) {
        super(type, level);
    }

    @Override
    protected double strandedHopScale() {
        return 0.5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 1.05)
                .add(Attributes.ATTACK_DAMAGE, 4.0).add(Attributes.FOLLOW_RANGE, CHASE_RANGE + SWIM_PATH_PADDING);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, 2.0, this::activeThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        addPredationGoal(1, HUNT);
        addCruiseGoal(2, CRUISE_SPEED);
    }

    @Nullable
    private WaterFleeGoal.Threat activeThreat() {
        if (injury != null && injury.expiresAt() > level().getGameTime()) {
            return injury;
        }
        injury = null;
        return avoidance.activeThreat(this);
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hurt = super.hurt(damage, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            injury = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, damage),
                    level().getGameTime() + FLEE_TICKS);
            setTarget(null);
            getNavigation().stop();
        }
        return hurt;
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return !(prey instanceof Player);
    }

    @Override
    protected int predationBiteLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected int predationKillCooldownTicks() {
        return PREDATION_KILL_COOLDOWN_TICKS;
    }

    @Override
    protected boolean tryBite(Entity target) {
        long now = level().getGameTime();
        if (now < nextBiteAt || ram.hitThisTick(target, now)) {
            return false;
        }
        nextBiteAt = now + BITE_INTERVAL;
        ram.recordBite(target, now);
        level().broadcastEntityEvent(this, BITE_EVENT);
        return doHurtTarget(target);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == BITE_EVENT) {
            clientBiteStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientBiteStartedAt;
    }

    public boolean isSailFolding() {
        float biteTicks = biteAnimationTicks(tickCount);
        return !isStranded() && (motion() == Motion.PREDATE || motion() == Motion.FLEE
                || biteTicks >= 0.0F && biteTicks < BITE_ANIMATION_TICKS);
    }

    public float sailOpenness(float partialTick) {
        return Mth.lerp(partialTick, previousSailOpenness, sailOpenness);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            previousSailOpenness = sailOpenness;
            sailOpenness = isSailFolding() ? Mth.approach(sailOpenness, 0.0F, 1.0F / 3.2F)
                    : Mth.approach(sailOpenness, 1.0F, 1.0F / 6.4F);
        }
    }

    @Override
    public void travel(Vec3 input) {
        Vec3 start = position();
        super.travel(input);
        if (!level().isClientSide && isAlive()) {
            ram.afterTravel(start);
        }
    }
}
