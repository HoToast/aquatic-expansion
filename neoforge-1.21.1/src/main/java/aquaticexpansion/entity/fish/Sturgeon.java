package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biomes;

public final class Sturgeon extends AbstractBreedableMarineFish {
    public static final String ID = "sturgeon";
    public static final float WIDTH = 0.95F;
    public static final float HEIGHT = 0.42F;
    private static final List<String> VARIANTS = List.of("default");
    private static final TagKey<Item> FISH_MEAT = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "fish_meat_breeding"));
    private static final double BASE_SPEED = 0.22;
    private static final double CRUISE_SPEED = 1.0;
    private static final double FLEE_SPEED = 1.6;
    private static final int FLEE_TICKS = 100;

    @Nullable private WaterFleeGoal.Threat threat;

    public Sturgeon(EntityType<? extends Sturgeon> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.ARMOR, 2.0)
                .add(Attributes.MOVEMENT_SPEED, BASE_SPEED);
    }

    public static boolean checkSpawnRules(EntityType<Sturgeon> type, LevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return true;
        }
        var water = level.getFluidState(pos);
        return level.getBiome(pos).is(Biomes.FROZEN_RIVER) && water.is(FluidTags.WATER)
                && water.getHeight(level, pos) >= HEIGHT
                && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    @Override
    protected List<String> variants() {
        return VARIANTS;
    }

    @Override
    protected boolean supportsBreeding() {
        return false;
    }

    // Fish meat still accelerates growth of juveniles from existing worlds and buckets.
    @Override
    protected boolean isSpeciesBreedingFood(ItemStack stack) {
        return stack.is(FISH_MEAT);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return new ItemStack(ModItems.STURGEON_BUCKET.get());
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0, new WaterFleeGoal(this, CRUISE_SPEED, FLEE_SPEED, this::activeThreat, running -> { }));
        goalSelector.addGoal(2, new RiverbedSwimmingGoal(this, CRUISE_SPEED,
                () -> isAlive() && isInWater() && activeThreat() == null));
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
        float before = getHealth() + getAbsorptionAmount();
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive() && !isNoAi() && getHealth() + getAbsorptionAmount() < before) {
            threat = new WaterFleeGoal.Threat(PredatorAvoidance.damageOrigin(this, source),
                    level().getGameTime() + FLEE_TICKS);
            getNavigation().stop();
            if (isInWater()) {
                setMotion(Motion.FLEE);
            }
        }
        return hurt;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            boolean fleeing = isAlive() && !isNoAi() && isInWater() && activeThreat() != null;
            setMotion(fleeing ? Motion.FLEE : Motion.SWIM);
        }
    }
}
