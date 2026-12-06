package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.item.SeaUrchinBucketItem;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModSoundEvents;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class SeaUrchin extends AbstractBucketableMarineFish {
    public static final String ID = "sea_urchin";
    public static final float WIDTH = 0.52F;
    public static final float HEIGHT = 0.38F;

    private static final double TEST_CRAWL_SPEED = 0.025;
    private static final int CONTACT_COOLDOWN = 20;
    private static final ResourceKey<DamageType> CONTACT_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "sea_urchin_contact"));
    private static final EntityDataAccessor<Boolean> CRAWLING =
            SynchedEntityData.defineId(SeaUrchin.class, EntityDataSerializers.BOOLEAN);
    private final Map<UUID, Long> contactCooldowns = new HashMap<>();
    private long nextCrawlSearch;
    private int motionStartedAt;

    public SeaUrchin(EntityType<? extends SeaUrchin> type, Level level) {
        super(type, level);
        moveControl = new CrawlMoveControl();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.MAX_HEALTH, 4.0)
                .add(Attributes.MOVEMENT_SPEED, TEST_CRAWL_SPEED);
    }

    public static boolean checkSpawnRules(EntityType<SeaUrchin> type, LevelAccessor level,
                                          MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!SeabedNavigation.hasSeabed(level, pos) || !level.getFluidState(pos.above()).is(FluidTags.WATER)) {
            return false;
        }
        // Suitable bare seabeds remain eligible; plants improve the local acceptance rate.
        return random.nextInt(3) != 0 || hasVegetation(level, pos);
    }

    private static boolean hasVegetation(LevelAccessor level, BlockPos pos) {
        int plants = 0;
        for (BlockPos nearby : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 2, 2))) {
            var state = level.getBlockState(nearby);
            if ((state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT) || state.is(Blocks.SEAGRASS)
                    || state.is(Blocks.TALL_SEAGRASS)) && ++plants >= 2) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return 8;
    }

    @Override
    protected boolean flopsWhenStranded() {
        return false;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new SeabedNavigation(this, level);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        long now = level().getGameTime();
        if (!isInWater() || !onGround() || !getNavigation().isDone() || now < nextCrawlSearch) {
            return;
        }
        nextCrawlSearch = now + 60 + random.nextInt(61);
        Set<BlockPos> destinations = new HashSet<>();
        BlockPos origin = blockPosition();
        for (int sample = 0; sample < 12; sample++) {
            BlockPos candidate = origin.offset(random.nextInt(7) - 3, random.nextInt(3) - 1,
                    random.nextInt(7) - 3);
            if (!candidate.equals(origin) && SeabedNavigation.hasSeabed(level(), candidate)) {
                destinations.add(candidate);
            }
        }
        if (!destinations.isEmpty()) {
            var path = getNavigation().createPath(destinations, 0);
            if (path != null && path.canReach()) {
                getNavigation().moveTo(path, 1.0);
            }
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            super.travel(input);
            return;
        }
        Vec3 velocity = getDeltaMovement();
        double sink = Math.max(-0.30, Math.min(0.0, velocity.y) - 0.04);
        setDeltaMovement(velocity.x, sink, velocity.z);
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CRAWLING, false);
    }

    @Override
    public void aiStep() {
        Vec3 before = position();
        super.aiStep();
        if (!level().isClientSide && isAlive()) {
            entityData.set(CRAWLING, isInWater() && !isNoAi()
                    && position().subtract(before).horizontalDistanceSqr() > 1.6E-5);
            damageTouchingEntities();
        }
    }

    private void damageTouchingEntities() {
        long now = level().getGameTime();
        contactCooldowns.values().removeIf(expiry -> expiry <= now);
        var bounds = getBoundingBox();
        var targets = level().getEntitiesOfClass(LivingEntity.class, bounds,
                target -> target.getType() != getType() && target.isAlive() && !target.isSpectator()
                        && !(target instanceof HumpheadWrasse wrasse && wrasse.isHunting(this))
                        && bounds.intersects(target.getBoundingBox()));
        if (targets.isEmpty()) {
            return;
        }
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CONTACT_DAMAGE);
        // This environmental hit has no melee attacker, so it does not invoke attack retaliation.
        var source = new DamageSource(type, position());
        for (LivingEntity target : targets) {
            if (contactCooldowns.putIfAbsent(target.getUUID(), now + CONTACT_COOLDOWN) == null) {
                target.hurt(source, 1.0F);
            }
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (CRAWLING.equals(key) && level().isClientSide) {
            motionStartedAt = tickCount;
        }
    }

    public Motion motion() {
        return entityData.get(CRAWLING) ? Motion.CRAWL : Motion.IDLE;
    }

    public float motionTicks(float ageInTicks) {
        return Math.max(0.0F, ageInTicks - motionStartedAt);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.WATER_BUCKET) || held.is(ModItems.SEA_URCHIN_BUCKET.get())) {
            return SeaUrchinBucketItem.capture(this, player, hand);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public ItemStack getBucketItemStack() {
        return SeaUrchinBucketItem.filledBucket(this);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSoundEvents.SEA_URCHIN_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSoundEvents.SEA_URCHIN_DEATH.get();
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.EVENTS;
    }

    @Override
    protected void doWaterSplashEffect() {
    }

    private final class CrawlMoveControl extends MoveControl {
        private CrawlMoveControl() {
            super(SeaUrchin.this);
        }

        @Override
        public void tick() {
            if (!isInWater()) {
                return;
            }
            double dy = getDeltaMovement().y;
            double dx = wantedX - getX();
            double dz = wantedZ - getZ();
            double distance = Math.hypot(dx, dz);
            if (operation != Operation.MOVE_TO || getNavigation().isDone() || distance < 1.0E-5) {
                setDeltaMovement(0.0, dy, 0.0);
                return;
            }
            operation = Operation.WAIT;
            double fraction = Math.min(getAttributeValue(Attributes.MOVEMENT_SPEED) * speedModifier / distance, 1.0);
            setYRot(rotlerp(getYRot(), (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F, 14.0F));
            setDeltaMovement(dx * fraction, dy, dz * fraction);
        }
    }

    public enum Motion {
        IDLE, CRAWL
    }
}
