package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.ModItems;
import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;

/** One lifecycle per fish. Negative Age counts up to adulthood, positive Age counts down to fertility. */
public final class FishBreeding extends Goal {
    public interface Participant {
        FishBreeding aquaticExpansion$breeding();
    }

    private static final int COOLDOWN = 6000;
    private static final int LOVE_DURATION = 600;
    private final PathfinderMob fish;
    private final EntityDataAccessor<Boolean> baby;
    @Nullable private final AbstractBreedableMarineFish variantFish;
    @Nullable private FishBreeding mate;
    private int age;
    private int loveTicks;
    private int courtship;

    public FishBreeding(PathfinderMob fish, EntityDataAccessor<Boolean> baby) {
        this.fish = fish;
        this.baby = baby;
        this.variantFish = fish instanceof AbstractBreedableMarineFish existing ? existing : null;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    public void setBaby(boolean young) {
        setAge(young ? AgeableMob.BABY_START_AGE : 0);
    }

    private void setAge(int value) {
        age = Math.max(AgeableMob.BABY_START_AGE, Math.min(COOLDOWN, value));
        fish.getEntityData().set(baby, age < 0);
        if (age != 0) loveTicks = 0;
    }

    public void save(CompoundTag tag, boolean bucket) {
        tag.putInt("Age", age);
        if (!bucket) tag.putInt("InLove", loveTicks);
    }

    public void load(CompoundTag tag, boolean bucket) {
        setAge(tag.getInt("Age"));
        boolean restoreLove = !bucket && age == 0 && (variantFish == null || variantFish.supportsBreeding());
        loveTicks = restoreLove ? Math.max(0, Math.min(LOVE_DURATION, tag.getInt("InLove"))) : 0;
    }

    public void updateAge() {
        if (fish.level().isClientSide || !fish.isAlive()) return;
        if (age > 0 || age < 0 && canGrow()) setAge(age + (age < 0 ? 1 : -1));
        if (loveTicks > 0) loveTicks--;
    }

    private boolean canGrow() {
        return variantFish == null || variantFish.canGrowHere();
    }

    private boolean inHabitat() {
        return variantFish == null ? fish.isInWater() : variantFish.inBreedingHabitat();
    }

    public InteractionResult feed(Player player, InteractionHand hand, InteractionResult previous) {
        var stack = player.getItemInHand(hand);
        if (previous.consumesAction() || !fish.isAlive()) return previous;
        boolean commonFood = stack.is(ModItems.FISH_FOOD.get());
        if (variantFish == null) {
            if (!commonFood) return previous;
        } else if (fish.isBaby()) {
            if (commonFood || !variantFish.isSpeciesBreedingFood(stack)) return previous;
        } else if (!variantFish.isBreedingFood(stack)) {
            return previous;
        }
        if (commonFood && !inHabitat()) return previous;
        if (!(fish.level() instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (age > 0 || loveTicks > 0 || age < 0 && !canGrow()) return InteractionResult.PASS;

        if (!player.getAbilities().instabuild) stack.shrink(1);
        if (age < 0) {
            int growth = commonFood ? 20 * AgeableMob.getSpeedUpSecondsWhenFeeding(-age) : Math.max(1, -age / 10);
            setAge(Math.min(0, age + growth));
        } else {
            loveTicks = LOVE_DURATION;
        }
        fish.setPersistenceRequired();
        server.sendParticles(age < 0 && commonFood ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.HEART,
                fish.getX(), fish.getY(0.75), fish.getZ(), 7, 0.3, 0.2, 0.3, 0.02);
        return InteractionResult.CONSUME;
    }

    boolean inLove() {
        return age == 0 && loveTicks > 0;
    }

    private boolean ready() {
        if (!inLove() || !fish.isAlive() || !inHabitat()) return false;
        if (variantFish != null) return variantFish.canBreedInCurrentState();
        // The other parent can still be running its courtship goal when this fish flees.
        if (fish instanceof AbstractFeedableSchoolFish schoolFish && fish.level() instanceof ServerLevel level
                && SchoolThreats.get(level).activeThreat(schoolFish.schoolId(), level.getGameTime()) != null) {
            return false;
        }
        for (var goal : fish.goalSelector.getAvailableGoals()) {
            if (goal.isRunning() && (goal.getGoal() instanceof WaterFleeGoal || goal.getGoal() instanceof PanicGoal)) {
                return false;
            }
        }
        return true;
    }

    private boolean compatible(FishBreeding other) {
        return other != this && other.fish.getType() == fish.getType() && other.ready()
                && fish.distanceToSqr(other.fish) <= 36 && !PelagicDepth.unsafeTarget(fish, other.fish);
    }

    @Override
    public boolean canUse() {
        if (!ready()) return false;
        mate = fish.level().getEntitiesOfClass(PathfinderMob.class, fish.getBoundingBox().inflate(6),
                        mob -> mob.getType() == fish.getType() && mob instanceof Participant)
                .stream().map(mob -> ((Participant) mob).aquaticExpansion$breeding())
                .filter(this::compatible).min(Comparator.comparingDouble(other -> fish.distanceToSqr(other.fish)))
                .orElse(null);
        return mate != null;
    }

    @Override
    public boolean canContinueToUse() {
        return mate != null && courtship < 80 && ready() && compatible(mate);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        courtship = 0;
    }

    public boolean courting() {
        return mate != null && inLove();
    }

    @Override
    public void tick() {
        if (mate == null || !ready() || !compatible(mate)) return;
        fish.getLookControl().setLookAt(mate.fish);
        if (courtship++ % 10 == 0) fish.getNavigation().moveTo(mate.fish, 1.0);
        if (courtship >= 60 && fish.distanceToSqr(mate.fish) <= 4 && fish.level() instanceof ServerLevel server) {
            breed(server, mate);
        }
    }

    private void breed(ServerLevel server, FishBreeding partner) {
        if (!(fish.getType().create(server) instanceof PathfinderMob child)) return;
        if (child instanceof AbstractBreedableMarineFish young && variantFish != null && partner.variantFish != null) {
            young.setVariant(fish.getRandom().nextBoolean() ? variantFish.variantId() : partner.variantFish.variantId());
        }
        child.setBaby(true);
        child.setPersistenceRequired();
        child.moveTo(fish.getX(), fish.getY(), fish.getZ(), fish.getYRot(), 0);
        if (!server.addFreshEntity(child)) return;
        // Commit both parents together before the other parent's next goal tick.
        setAge(COOLDOWN);
        partner.setAge(COOLDOWN);
        server.sendParticles(ParticleTypes.HEART, fish.getX(), fish.getY(0.75), fish.getZ(), 7, 0.3, 0.2, 0.3, 0.02);
        if (variantFish == null && server.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            ExperienceOrb.award(server, child.position(), 1 + fish.getRandom().nextInt(7));
        }
    }

    @Override
    public void stop() {
        fish.getNavigation().stop();
        mate = null;
    }
}
