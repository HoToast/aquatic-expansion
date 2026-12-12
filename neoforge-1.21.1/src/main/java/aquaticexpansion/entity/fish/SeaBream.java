package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

public final class SeaBream extends AbstractBreedableMarineFish {
    public static final String ID = "sea_bream";
    public static final List<String> VARIANTS = List.of("red", "black", "gilthead");
    public static final float WIDTH = 0.60F;
    public static final float HEIGHT = 0.35F;
    private static final int FLEE_TICKS = 100;
    private static final int TURN_TICKS = 18;
    @Nullable private WaterFleeGoal.Threat threat;
    private int clientTurnStart = -TURN_TICKS;
    private float clientTurnStrength;
    private int clientLastDryTick = -4;

    public SeaBream(EntityType<? extends SeaBream> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 6.0).add(Attributes.MOVEMENT_SPEED, 0.4);
    }

    public static boolean checkSpawnRules(EntityType<SeaBream> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        var water = level.getFluidState(pos);
        // Use the modified biome list for this individual, including at shallow mangrove shores.
        return water.is(FluidTags.WATER) && water.getHeight(level, pos) >= HEIGHT
                && level.getBiome(pos).value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                        .anyMatch(entry -> entry.type == type)
                && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 5;
    }

    @Override
    protected List<String> variants() {
        return VARIANTS;
    }

    @Override
    protected void selectRandomVariant() {
        int roll = getRandom().nextInt(10);
        setVariant(VARIANTS.get(roll < 4 ? 0 : roll < 7 ? 1 : 2));
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.SEA_BREAM_BUCKET.get());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, 1.0, 1.6, this::activeThreat, running -> { }));
        // Pairing has priority 1. Followers leave navigation to that goal when a mate is found.
        goalSelector.addGoal(2, new FollowShoalGoal());
        goalSelector.addGoal(3, new RiverbedSwimmingGoal(this, 1.0, this::canSchool));
    }

    private boolean canSchool() {
        return isAlive() && isInWater() && !isNoAi() && activeThreat() == null;
    }

    @Nullable
    private WaterFleeGoal.Threat activeThreat() {
        if (threat != null && level().getGameTime() >= threat.expiresAt()) {
            threat = null;
        }
        return threat;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive() && !isNoAi() && isInWater()) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, source),
                    level().getGameTime() + FLEE_TICKS);
            getNavigation().stop();
            setMotion(Motion.FLEE);
        }
        return hurt;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            setMotion(isAlive() && !isNoAi() && isInWater() && activeThreat() != null ? Motion.FLEE : Motion.SWIM);
        } else if (!isInWater() || isStranded()) {
            clientLastDryTick = tickCount;
            clientTurnStrength = 0;
            clientTurnStart = -TURN_TICKS;
        } else if (tickCount > 2 && tickCount - clientTurnStart >= TURN_TICKS) {
            float yaw = Mth.wrapDegrees(getYRot() - yRotO);
            if (Math.abs(yaw) >= 2.0F) {
                clientTurnStart = tickCount;
                clientTurnStrength = Mth.clamp(yaw / 10.0F, -1.0F, 1.0F);
            }
        }
    }

    public float swimBlend(float ageInTicks) {
        return Mth.clamp((ageInTicks - clientLastDryTick) / 4.0F, 0, 1);
    }

    public float turnStrength() {
        return clientTurnStrength;
    }

    public float turnTicks(float ageInTicks) {
        return ageInTicks - clientTurnStart;
    }

    // Follow a lower live entity id, so local groups can re-form without cyclic leaders or saved links.
    private final class FollowShoalGoal extends Goal {
        @Nullable private SeaBream leader;
        private int nextSearch;
        private int nextPath;

        FollowShoalGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!canSchool() || tickCount < nextSearch) {
                return false;
            }
            nextSearch = tickCount + 20;
            leader = level().getEntitiesOfClass(SeaBream.class, getBoundingBox().inflate(8),
                    fish -> fish.getId() < getId() && fish.canSchool() && distanceToSqr(fish) <= 64)
                    .stream().min(Comparator.comparingInt(SeaBream::getId)).orElse(null);
            return leader != null;
        }

        @Override
        public boolean canContinueToUse() {
            return leader != null && canSchool() && leader.canSchool() && distanceToSqr(leader) <= 144;
        }

        @Override
        public void tick() {
            if (leader == null || tickCount < nextPath) {
                return;
            }
            nextPath = tickCount + 10;
            double distance = distanceToSqr(leader);
            if (distance <= 2.25) {
                getNavigation().stop();
            } else if (!getNavigation().moveTo(leader, distance > 16 ? 1.25 : 1.0)) {
                nextSearch = tickCount + 40;
                leader = null;
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
            leader = null;
        }
    }
}
