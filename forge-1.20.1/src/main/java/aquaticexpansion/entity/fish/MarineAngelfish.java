package aquaticexpansion.entity.fish;

import aquaticexpansion.config.ReefFishConfig;
import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class MarineAngelfish extends AbstractBreedableMarineFish {
    private static final double CRUISE_SPEED_MODIFIER = 1.0;

    public static final List<String> VARIANTS = List.of("emperor", "majestic", "blue_ring", "blue_face", "french", "regal");
    public static final String PATCHOULI_APPEARANCE = "patchouli";
    private static final int FLEE_TICKS = 40;
    private static final int DISPLAY_CONTACT_INTERVAL = 12;
    private static final double DISPLAY_CONTACT_DISTANCE_SQUARED = 2.25;
    private static final List<Block> BREEDING_CORALS = List.of(
            Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL, Blocks.BUBBLE_CORAL,
            Blocks.FIRE_CORAL, Blocks.HORN_CORAL, Blocks.TUBE_CORAL_FAN,
            Blocks.BRAIN_CORAL_FAN, Blocks.BUBBLE_CORAL_FAN, Blocks.FIRE_CORAL_FAN, Blocks.HORN_CORAL_FAN);

    @Nullable
    private WaterFleeGoal.Threat displacementThreat;
    private DisplaceGoal displaceGoal;

    public MarineAngelfish(EntityType<? extends MarineAngelfish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, 0.55);
    }

    @Override
    protected List<String> variants() {
        return VARIANTS;
    }

    public String appearanceId() {
        Component customName = getCustomName();
        if (customName != null) {
            String name = customName.getString().toLowerCase(Locale.ROOT);
            if (name.equals("patchy") || name.equals("patchouli")) {
                return PATCHOULI_APPEARANCE;
            }
        }
        return variantId();
    }

    @Override
    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return BREEDING_CORALS.stream().anyMatch(coral -> stack.is(coral.asItem()));
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ModItems.MARINE_ANGELFISH_BUCKET.get().getDefaultInstance();
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        displaceGoal = new DisplaceGoal();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.25, this::activeDisplacementThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        goalSelector.addGoal(2, displaceGoal);
        goalSelector.addGoal(3, new RandomSwimmingGoal(this, CRUISE_SPEED_MODIFIER, 40));
    }

    @Nullable
    private WaterFleeGoal.Threat activeDisplacementThreat() {
        return displacementThreat != null && displacementThreat.expiresAt() > level().getGameTime()
                ? displacementThreat : null;
    }

    private boolean canDisplace(MarineAngelfish other) {
        double range = ReefFishConfig.ANGELFISH_RANGE.get();
        return other != this && other.isAlive() && other.isInWater() && !other.isBaby()
                && distanceToSqr(other) <= range * range;
    }

    void receiveDisplacement(MarineAngelfish source) {
        if (level().isClientSide || isBaby() || !isAlive() || !isInWater() || !source.canDisplace(this)) {
            return;
        }
        // Display contacts are social signals, so no hurt, knockback or combat hooks run.
        if (motion() == Motion.DISPLACE) {
            displaceGoal.target = source;
        } else {
            displacementThreat = new WaterFleeGoal.Threat(source.position(), level().getGameTime() + FLEE_TICKS);
        }
    }

    private final class DisplaceGoal extends Goal {
        @Nullable
        private MarineAngelfish target;
        private long nextDisplayAt;
        private long endsAt;
        private long nextContactAt;
        private long nextPathAt;

        private DisplaceGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (isBaby() || !isInWater() || isInLove() || activeDisplacementThreat() != null) {
                return false;
            }
            long now = level().getGameTime();
            if (nextDisplayAt == 0) {
                scheduleNextDisplay(now);
            }
            if (now < nextDisplayAt) {
                return false;
            }
            nextDisplayAt = now + 20;
            target = level().getEntitiesOfClass(MarineAngelfish.class,
                            getBoundingBox().inflate(ReefFishConfig.ANGELFISH_RANGE.get()),
                            other -> canDisplace(other) && hasLineOfSight(other))
                    .stream().min(Comparator.comparingDouble(MarineAngelfish.this::distanceToSqr)).orElse(null);
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && !isBaby() && isInWater() && !isInLove()
                    && level().getGameTime() < endsAt && canDisplace(target);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            long now = level().getGameTime();
            endsAt = now + ReefFishConfig.ANGELFISH_DISPLAY_TICKS.get();
            nextContactAt = now;
            nextPathAt = now;
            setMotion(Motion.DISPLACE);
        }

        @Override
        public void tick() {
            if (target == null || !canDisplace(target)) {
                return;
            }
            long now = level().getGameTime();
            getLookControl().setLookAt(target);
            if (distanceToSqr(target) <= DISPLAY_CONTACT_DISTANCE_SQUARED && hasLineOfSight(target)) {
                getNavigation().stop();
                if (now >= nextContactAt) {
                    nextContactAt = now + DISPLAY_CONTACT_INTERVAL;
                    target.receiveDisplacement(MarineAngelfish.this);
                }
            } else if (now >= nextPathAt) {
                nextPathAt = now + 10;
                getNavigation().moveTo(target, 1.05);
            }
        }

        @Override
        public void stop() {
            target = null;
            getNavigation().stop();
            setMotion(Motion.SWIM);
            scheduleNextDisplay(level().getGameTime());
        }

        private void scheduleNextDisplay(long now) {
            nextDisplayAt = now + ReefFishConfig.ANGELFISH_REST_TICKS.get()
                    + getRandom().nextInt(ReefFishConfig.ANGELFISH_REST_JITTER_TICKS.get() + 1);
        }
    }
}
