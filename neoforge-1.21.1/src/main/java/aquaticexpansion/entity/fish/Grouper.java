package aquaticexpansion.entity.fish;

import net.minecraft.world.item.component.CustomData;

import net.minecraft.core.component.DataComponents;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

public final class Grouper extends AbstractBreedableMarineFish {
    public static final List<String> VARIANTS = List.of(
            "coral_trout", "humpback", "tiger", "bluespotted_hind", "honeycomb_grouper");
    private static final TagKey<Item> FISH_MEAT = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "fish_meat_breeding"));
    private static final int MIN_HUNT_COOLDOWN = 15 * 20;
    private static final int MAX_HUNT_COOLDOWN = 25 * 20;
    private static final int KILL_COOLDOWN = 60 * 20;
    private static final int APPROACH_TICKS = 40;
    private static final int APPROACH_REPATH_TICKS = 8;
    private static final int STRIKE_TICKS = 16;
    private static final byte STRIKE_ANIMATION_EVENT = 64;
    private static final int FLEE_TICKS = 60;
    private static final double CRUISE_SPEED_MODIFIER = 0.65;
    private static final double DETECT_DISTANCE = 12.0;
    private static final double STRIKE_DISTANCE_SQUARED = 9.0;
    private final InkAvoidance inkAvoidance = new InkAvoidance();
    private HuntGoal huntGoal;
    private long nextHuntAt;
    private int clientStrikeStartedAt = Integer.MIN_VALUE;
    @Nullable
    private WaterFleeGoal.Threat personalThreat;

    public Grouper(EntityType<? extends Grouper> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 12).add(Attributes.ATTACK_DAMAGE, 3)
                .add(Attributes.MOVEMENT_SPEED, 0.55);
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation") // Called by the Forge spawn pipeline for each individual.
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                       @Nullable SpawnGroupData group) {
        SpawnGroupData spawnData = super.finalizeSpawn(level, difficulty, reason, group);
        if (reason == MobSpawnType.NATURAL && level.getBiome(blockPosition()).is(Biomes.MANGROVE_SWAMP)) {
            setBaby(random.nextBoolean());
        }
        return spawnData;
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
        return ModItems.GROUPER_BUCKET.get().getDefaultInstance();
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED_MODIFIER, 1.25, this::activeThreat,
                fleeing -> setMotion(fleeing ? Motion.FLEE : Motion.SWIM)));
        huntGoal = new HuntGoal();
        goalSelector.addGoal(2, huntGoal);
        goalSelector.addGoal(3, new RandomSwimmingGoal(this, CRUISE_SPEED_MODIFIER, 40));
    }

    @Override
    public boolean hurt(DamageSource damage, float amount) {
        boolean wasHurt = super.hurt(damage, amount);
        if (wasHurt && !level().isClientSide && isAlive()) {
            Entity attacker = damage.getEntity();
            Vec3 source = attacker == null ? damage.getSourcePosition() : attacker.position();
            if (source != null) {
                personalThreat = new WaterFleeGoal.Threat(source, level().getGameTime() + FLEE_TICKS);
                getNavigation().stop();
            }
        }
        return wasHurt;
    }

    void onCuttlefishInk(UUID source) {
        huntGoal.interruptForInk(source);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == STRIKE_ANIMATION_EVENT) {
            clientStrikeStartedAt = tickCount;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float biteAnimationTicks(float ageInTicks) {
        return ageInTicks - clientStrikeStartedAt;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("NextHuntAt", nextHuntAt);
        inkAvoidance.save(tag, level().getGameTime());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        nextHuntAt = tag.getLong("NextHuntAt");
        inkAvoidance.load(tag, level().getGameTime());
    }

    @Override
    public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        long now = level().getGameTime();
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
            tag.putInt("HuntCooldown", (int) Math.max(0, Math.min(KILL_COOLDOWN, nextHuntAt - now)));
            inkAvoidance.save(tag, now);
        });
    }

    @Override
    public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        long now = level().getGameTime();
        nextHuntAt = tag.contains("HuntCooldown") ? now
                + Math.max(0, Math.min(KILL_COOLDOWN, tag.getInt("HuntCooldown"))) : 0;
        inkAvoidance.load(tag, now);
    }

    @Nullable
    private WaterFleeGoal.Threat activeThreat() {
        return personalThreat != null && personalThreat.expiresAt() > level().getGameTime() ? personalThreat : null;
    }

    private boolean isValidPrey(LivingEntity entity) {
        EntityType<?> type = entity.getType();
        return (type == EntityType.COD || type == EntityType.TROPICAL_FISH
                || type == ModEntityTypes.CUTTLEFISH.get() || type == ModEntityTypes.MACKEREL.get()
                || type == ModEntityTypes.SWIMMING_CRAB.get()) && BurrowingCrab.visibleTo(this, entity)
                && entity.isAlive() && entity.isInWater() && distanceToSqr(entity) <= DETECT_DISTANCE * DETECT_DISTANCE
                && !inkAvoidance.isAvoided(entity.getUUID(), level().getGameTime());
    }

    private void scheduleHuntCooldown(long now) {
        nextHuntAt = now + getRandom().nextIntBetweenInclusive(MIN_HUNT_COOLDOWN, MAX_HUNT_COOLDOWN);
    }

    private final class HuntGoal extends Goal {
        @Nullable
        private LivingEntity prey;
        @Nullable
        private Vec3 strikeOrigin;
        private long endsAt;
        private long nextSearchAt;
        private long nextApproachPathAt;
        private boolean finished;
        private boolean interruptedByInk;

        private HuntGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            long now = level().getGameTime();
            if (isBaby() || !isInWater() || isInLove() || activeThreat() != null) {
                return false;
            }
            if (nextHuntAt == 0) {
                scheduleHuntCooldown(now);
            }
            if (now < nextHuntAt || now < nextSearchAt) {
                return false;
            }
            nextSearchAt = now + 30;
            prey = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(DETECT_DISTANCE),
                            candidate -> isValidPrey(candidate) && hasLineOfSight(candidate))
                    .stream().min(Comparator.comparingDouble(Grouper.this::distanceToSqr)).orElse(null);
            return prey != null;
        }

        @Override
        public boolean canContinueToUse() {
            return prey != null && !finished && isInWater() && !isBaby() && !isInLove()
                    && activeThreat() == null && level().getGameTime() < endsAt && isValidPrey(prey);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            finished = false;
            interruptedByInk = false;
            strikeOrigin = null;
            long now = level().getGameTime();
            endsAt = now + APPROACH_TICKS;
            nextApproachPathAt = now;
            getNavigation().stop();
            setMotion(Motion.AMBUSH);
        }

        @Override
        public void tick() {
            if (prey == null || finished || activeThreat() != null || !isValidPrey(prey)) {
                return;
            }
            getLookControl().setLookAt(prey);
            double distance = distanceToSqr(prey);
            if (distance > STRIKE_DISTANCE_SQUARED || !hasLineOfSight(prey)) {
                long now = level().getGameTime();
                if (strikeOrigin != null) {
                    finished = true;
                } else if (now >= nextApproachPathAt) {
                    nextApproachPathAt = now + APPROACH_REPATH_TICKS;
                    getNavigation().moveTo(prey, CRUISE_SPEED_MODIFIER);
                }
                return;
            }
            if (strikeOrigin == null) {
                strikeOrigin = position();
                endsAt = level().getGameTime() + STRIKE_TICKS;
                setMotion(Motion.STRIKE);
                // A close hit can finish the strike before the tracked motion reaches the client.
                level().broadcastEntityEvent(Grouper.this, STRIKE_ANIMATION_EVENT);
                getNavigation().moveTo(prey, 1.6);
            }
            if (distanceToSqr(strikeOrigin) > STRIKE_DISTANCE_SQUARED) {
                finished = true;
                return;
            }
            double contact = (getBbWidth() + prey.getBbWidth()) / 2.0 + 0.25;
            if (distance <= contact * contact) {
                if (prey.hurt(damageSources().mobAttack(Grouper.this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))
                        && prey.isDeadOrDying()) {
                    nextHuntAt = level().getGameTime() + KILL_COOLDOWN;
                }
                finished = true;
                getNavigation().stop();
            }
        }

        private void interruptForInk(UUID source) {
            if (prey != null && prey.getUUID().equals(source)) {
                inkAvoidance.avoid(source, level().getGameTime());
                interruptedByInk = !finished;
                finished = true;
                prey = null;
                strikeOrigin = null;
                getNavigation().stop();
                setMotion(Motion.SWIM);
            }
        }

        @Override
        public void stop() {
            prey = null;
            strikeOrigin = null;
            getNavigation().stop();
            setMotion(Motion.SWIM);
            // An interrupted hunt can pick a different prey on its next scheduled search.
            if (!interruptedByInk && nextHuntAt <= level().getGameTime()) {
                scheduleHuntCooldown(level().getGameTime());
            }
        }
    }
}
