package aquaticexpansion.entity.fish;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.item.enchantment.EnchantmentHelper;

import net.minecraft.core.Holder;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

public final class AntarcticToothfish extends AbstractMarinePredator {
    public static final String ID = "antarctic_toothfish";
    public static final float WIDTH = 1.20F;
    public static final float HEIGHT = 0.60F;

    private static final ResourceKey<DamageType> BITE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_bite"));
    private static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, ID + "_prey"));
    private static final double NORMAL_BITE_DAMAGE = 4.0;
    private static final double CRUISE_SPEED = 1.0;
    private static final double CHASE_SPEED = 1.8;
    private static final double SEARCH_RANGE = 12.0;
    private static final double CHASE_RANGE = 24.0;
    private static final double BITE_RANGE = 1.8;
    private static final int BITE_INTERVAL = 30;
    private static final int PREDATION_KILL_COOLDOWN_TICKS = 1200;
    private static final double FLEE_SPEED = 1.4;
    private static final int FLEE_TICKS = 100;
    private static final int BELOW_SEA_LEVEL = 5;
    private static final byte BITE_EVENT = 64;
    // Use the grouper's search cadence and recovery, with enough time to swim the pursuit range.
    private static final HuntSettings HUNT = new HuntSettings(PREY, SEARCH_RANGE, 30, 1.0F,
            CHASE_SPEED, BITE_RANGE, 200, 300, 500, CHASE_RANGE);

    @Nullable private WaterFleeGoal.Threat injury;
    private long nextBiteAt;
    private int clientBiteStartedAt = Integer.MIN_VALUE;

    public AntarcticToothfish(EntityType<? extends AntarcticToothfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.40)
                .add(Attributes.ATTACK_DAMAGE, NORMAL_BITE_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, CHASE_RANGE + SWIM_PATH_PADDING);
    }

    public static boolean checkSpawnRules(EntityType<AntarcticToothfish> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        return pos.getY() <= level.getSeaLevel() - BELOW_SEA_LEVEL
                && level.getFluidState(pos.above()).is(FluidTags.WATER)
                && level.getFluidState(pos.below()).is(FluidTags.WATER)
                && WaterColumn.isDeep(level, pos);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED, this::injuryThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        addPredationGoal(1, HUNT);
        goalSelector.addGoal(2, new RandomSwimmingGoal(this, CRUISE_SPEED, 8) {
            @Override
            protected Vec3 getPosition() {
                Vec3 pos = super.getPosition();
                return pos != null && pos.y <= level().getSeaLevel() - BELOW_SEA_LEVEL ? pos : null;
            }
        });
    }

    @Override
    protected boolean isAllowedPrey(LivingEntity prey) {
        return !(prey instanceof Player) && injuryThreat() == null;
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
    public double getAttributeValue(Holder<Attribute> attribute) {
        double value = super.getAttributeValue(attribute);
        if (attribute != Attributes.ATTACK_DAMAGE) {
            return value;
        }
        return value + switch (level().getDifficulty()) {
            case EASY -> -1;
            case HARD -> 1;
            default -> 0;
        };
    }

    @Override
    protected boolean tryBite(Entity target) {
        long now = level().getGameTime();
        if (target instanceof Player || now < nextBiteAt) {
            return false;
        }
        nextBiteAt = now + BITE_INTERVAL;
        level().broadcastEntityEvent(this, BITE_EVENT);
        return doHurtTarget(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (target instanceof Player) {
            return false;
        }
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITE_DAMAGE);
        var source = new DamageSource(type, this);
        if (!target.hurt(source, (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
            return false;
        }
        if (level() instanceof ServerLevel server) EnchantmentHelper.doPostAttackEffects(server, target, source);
        setLastHurtMob(target);
        return true;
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

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean hurt = super.hurt(damage, amount);
        if (hurt && !level().isClientSide && isAlive() && damage.getEntity() instanceof Player) {
            injury = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, damage),
                    level().getGameTime() + FLEE_TICKS);
            setTarget(null);
            getNavigation().stop();
        }
        return hurt;
    }

    @Nullable
    private WaterFleeGoal.Threat injuryThreat() {
        return injury != null && injury.expiresAt() > level().getGameTime() ? injury : null;
    }
}
