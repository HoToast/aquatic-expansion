package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;

public final class Lionfish extends AbstractBreedableMarineFish {
    public static final String ID = "lionfish";
    public static final float WIDTH = 1.125F;
    public static final float HEIGHT = 0.75F;
    private static final List<String> VARIANTS = List.of("default");
    private static final TagKey<Item> FISH_MEAT = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "fish_meat_breeding"));
    private static final int CONTACT_COOLDOWN_TICKS = 20;
    private static final byte BITE_EVENT = 64;

    // Provisional hunt and movement tuning. Approach uses the same speed as cruise.
    private static final double CRUISE_SPEED = 1.0;
    private static final double TEST_BITE_DAMAGE = 2.0;
    private static final double TEST_SEARCH_RANGE = 4.0;
    private static final double TEST_BITE_REACH = 1.25;
    private static final int TEST_SEARCH_INTERVAL = 100;
    private static final float TEST_HUNT_CHANCE = 0.25F;
    private static final int TEST_HUNT_LIMIT = 140;
    private static final int TEST_MIN_HUNT_COOLDOWN = 600;
    private static final int TEST_MAX_HUNT_COOLDOWN = 900;
    private static final int PATH_UPDATE_TICKS = 10;
    private static final int BITE_WINDUP_TICKS = 4;

    private final Map<UUID, Long> nextStingTick = new HashMap<>();
    private int clientBiteStartedAt = Integer.MIN_VALUE;

    public Lionfish(EntityType<? extends Lionfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 8.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30).add(Attributes.ATTACK_DAMAGE, TEST_BITE_DAMAGE);
    }

    @Override
    protected List<String> variants() {
        return VARIANTS;
    }

    @Override
    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return stack.is(FISH_MEAT);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.LIONFISH_BUCKET.get());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2, new HuntTropicalFishGoal());
        goalSelector.addGoal(3, new RandomSwimmingGoal(this, CRUISE_SPEED, 35));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && isAlive()) {
            setMotion(isInWater() && !isNoAi() && !getNavigation().isDone() ? Motion.SWIM : Motion.IDLE);
            stingOverlappingBodies();
        }
    }

    private void stingOverlappingBodies() {
        long now = level().getGameTime();
        nextStingTick.values().removeIf(expiry -> now >= expiry);
        var bounds = getBoundingBox();
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, bounds,
                candidate -> candidate != this && candidate.isAlive() && !candidate.isSpectator()
                        && bounds.intersects(candidate.getBoundingBox()))) {
            if (nextStingTick.putIfAbsent(target.getUUID(), now + CONTACT_COOLDOWN_TICKS) == null) {
                int duration = level().getDifficulty() == Difficulty.HARD ? 150 : 80;
                target.addEffect(new MobEffectInstance(MobEffects.POISON, duration), this);
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, duration), this);
                playSound(SoundEvents.THORNS_HIT, 1.0F, 1.0F);
            }
        }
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

    private final class HuntTropicalFishGoal extends Goal {
        @Nullable
        private LivingEntity prey;
        @Nullable
        private Path path;
        private long nextSearchAt;
        private long endsAt;
        private long nextPathAt;
        private long biteAt;
        private boolean finished;

        private HuntTropicalFishGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!canHunt() || getTarget() != null) {
                return false;
            }
            long now = level().getGameTime();
            if (nextSearchAt == 0) {
                nextSearchAt = now + 1 + getRandom().nextInt(TEST_SEARCH_INTERVAL);
            }
            if (now < nextSearchAt) {
                return false;
            }
            nextSearchAt = now + TEST_SEARCH_INTERVAL;
            if (getRandom().nextFloat() >= TEST_HUNT_CHANCE) {
                return false;
            }
            prey = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TEST_SEARCH_RANGE),
                            candidate -> validPrey(candidate) && getSensing().hasLineOfSight(candidate))
                    .stream().min(Comparator.comparingDouble(Lionfish.this::distanceToSqr)).orElse(null);
            path = null;
            if (prey == null) {
                return false;
            }
            if (withinReach(prey)) {
                return true;
            }
            path = getNavigation().createPath(prey, 0);
            return path != null && path.canReach();
        }

        @Override
        public void start() {
            setTarget(prey);
            long now = level().getGameTime();
            nextPathAt = now + PATH_UPDATE_TICKS;
            endsAt = now + TEST_HUNT_LIMIT;
            biteAt = 0;
            finished = getTarget() != prey || (path != null && !getNavigation().moveTo(path, CRUISE_SPEED));
        }

        @Override
        public boolean canContinueToUse() {
            return !finished && prey != null && getTarget() == prey && canHunt() && validPrey(prey)
                    && level().getGameTime() < endsAt;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (!canContinueToUse()) {
                return;
            }
            LivingEntity target = prey;
            getLookControl().setLookAt(target);
            long now = level().getGameTime();
            boolean canBite = withinReach(target) && getSensing().hasLineOfSight(target);
            if (biteAt != 0) {
                if (now >= biteAt) {
                    if (canBite) {
                        doHurtTarget(target);
                    }
                    finished = true;
                }
                return;
            }
            if (canBite) {
                biteAt = now + BITE_WINDUP_TICKS;
                getNavigation().stop();
                level().broadcastEntityEvent(Lionfish.this, BITE_EVENT);
            } else if (now >= nextPathAt) {
                nextPathAt = now + PATH_UPDATE_TICKS;
                Path approach = getNavigation().createPath(target, 0);
                finished = approach == null || !approach.canReach()
                        || !getNavigation().moveTo(approach, CRUISE_SPEED);
            }
        }

        @Override
        public void stop() {
            if (getTarget() == prey) {
                setTarget(null);
            }
            prey = null;
            path = null;
            getNavigation().stop();
            nextSearchAt = level().getGameTime()
                    + getRandom().nextIntBetweenInclusive(TEST_MIN_HUNT_COOLDOWN, TEST_MAX_HUNT_COOLDOWN);
        }

        private boolean canHunt() {
            return isInWater() && !isBaby() && !isInLove();
        }

        private boolean validPrey(LivingEntity target) {
            return target.getType() == EntityType.TROPICAL_FISH && target.isAlive() && target.isInWater()
                    && canAttack(target) && distanceToSqr(target) <= TEST_SEARCH_RANGE * TEST_SEARCH_RANGE;
        }

        private boolean withinReach(LivingEntity target) {
            return target.getBoundingBox().distanceToSqr(getBoundingBox().getCenter())
                    <= TEST_BITE_REACH * TEST_BITE_REACH;
        }
    }
}
