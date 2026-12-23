package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Jellyfish extends AbstractMarineFish {
    public enum Species {
        SPOTTED("spotted_jellyfish", 6, 0.60F, 0.42F, 0.46, 0),
        IMMORTAL("immortal_jellyfish", 4, 0.46F, 0.48F, 0.66, 0),
        LIONS_MANE("lions_mane_jellyfish", 16, 1.90F, 0.86F, 4.32, 2),
        GIANT_PHANTOM("giant_phantom_jellyfish", 30, 2.58F, 1.18F, 7.95, 3);

        private static final TagKey<Biome> MIDNIGHT = TagKey.create(Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "midnight_jellyfish_habitat"));
        public final String id;
        public final float width;
        public final float height;
        public final double drop;
        private final int health;
        private final int damage;

        Species(String id, int health, float width, float height, double drop, int damage) {
            this.id = id;
            this.health = health;
            this.width = width;
            this.height = height;
            this.drop = drop;
            this.damage = damage;
        }

        public AttributeSupplier attributes() {
            return createMobAttributes().add(Attributes.MAX_HEALTH, health)
                    .add(Attributes.MOVEMENT_SPEED, 0.1).build();
        }

        public boolean checkSpawnRules(EntityType<Jellyfish> type, LevelAccessor level, MobSpawnType reason,
                                       BlockPos pos, RandomSource random) {
            if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
            if (this == GIANT_PHANTOM && random.nextInt(10) < 6) return false;
            var biome = level.getBiome(pos);
            boolean habitat = switch (this) {
                case SPOTTED -> biome.is(Biomes.OCEAN) || biome.is(Biomes.DEEP_OCEAN)
                        || biome.is(Biomes.LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_LUKEWARM_OCEAN)
                        || biome.is(Biomes.WARM_OCEAN);
                case LIONS_MANE -> biome.is(Biomes.OCEAN) || biome.is(Biomes.DEEP_OCEAN)
                        || biome.is(Biomes.COLD_OCEAN) || biome.is(Biomes.DEEP_COLD_OCEAN)
                        || biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN);
                case IMMORTAL, GIANT_PHANTOM -> biome.is(MIDNIGHT);
            };
            return habitat && hasRoom(level, type.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
        }

        // Origin is under the bell. Reserve water for the arms without making them solid.
        private boolean hasRoom(LevelAccessor level, AABB bell) {
            AABB column = bell.expandTowards(0, -drop, 0).inflate(0, 0.02, 0);
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(column.minX, column.minY, column.minZ),
                    BlockPos.containing(column.maxX, column.maxY, column.maxZ))) {
                if (!level.hasChunkAt(pos) || !level.getFluidState(pos).is(FluidTags.WATER)) return false;
            }
            return level.noCollision(column);
        }
    }

    private static final ResourceKey<DamageType> STING = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "jellyfish_sting"));
    // Approximate lengths around the bell from the sixteen authored strand chains, in blocks.
    private static final double[] STRANDS = {3.45, 2.52, 4.10, 3.09, 4.31, 2.95, 3.67, 2.30,
            3.95, 3.31, 2.73, 4.24, 3.23, 3.74, 2.59, 4.03};
    private final Map<Integer, Long> cooldowns = new HashMap<>();
    private final Species species;

    public Jellyfish(EntityType<? extends Jellyfish> type, Level level, Species species) {
        super(type, level);
        this.species = species;
    }

    public Species species() {
        return species;
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return switch (species) {
            case SPOTTED, IMMORTAL -> 5;
            case LIONS_MANE -> 2;
            case GIANT_PHANTOM -> 1;
        };
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new RandomSwimmingGoal(this, 1.0, 45) {
            @Override
            protected Vec3 getPosition() {
                Vec3 destination = super.getPosition();
                if (destination == null) return null;
                AABB bell = getBoundingBox().move(destination.subtract(position()));
                return species.hasRoom(level(), bell) ? destination : null;
            }
        });
    }

    @Override
    protected double strandedHopScale() {
        return 0;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || species.damage == 0 || !isAlive()) return;
        long now = level().getGameTime();
        if (!cooldowns.isEmpty()) cooldowns.values().removeIf(until -> now >= until);
        if (!isInWater()) return;

        double reach = species == Species.LIONS_MANE ? 1.05 : 2.15;
        AABB below = new AABB(getX() - reach, getY() - species.drop, getZ() - reach,
                getX() + reach, getY(), getZ() + reach);
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, below,
                victim -> victim.isAlive() && !victim.isSpectator() && !(victim instanceof Jellyfish)
                        && victim.getMaxHealth() < 30 && !cooldowns.containsKey(victim.getId()))) {
            Vec3 contact = contactPoint(target.getBoundingBox());
            if (contact == null || !level().getFluidState(BlockPos.containing(contact)).is(FluidTags.WATER)) continue;
            if (level().clip(new ClipContext(position(), contact, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
            var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(STING);
            if (target.hurt(new DamageSource(type, contact), species.damage)) {
                cooldowns.put(target.getId(), now + 20);
            }
        }
    }

    // Intersect a horizontal slice of the victim with the strand curtain or four separate ribbons.
    private Vec3 contactPoint(AABB box) {
        double top = Math.min(box.maxY, getY());
        double bottom = Math.max(box.minY, getY() - species.drop + 0.15);
        if (top <= bottom) return null;
        double y = (top + bottom) * 0.5;
        double depth = getY() - y;
        if (species == Species.LIONS_MANE) {
            double heading = Math.toRadians(getYRot());
            for (int i = 0; i < STRANDS.length; i++) {
                double end = getY() - STRANDS[i];
                if (top <= end) continue;
                double angle = heading - i * Math.PI / 8;
                Vec3 point = new Vec3(getX() + 0.72 * Math.cos(angle), (top + Math.max(end, bottom)) * 0.5,
                        getZ() + 0.72 * Math.sin(angle));
                if (box.distanceToSqr(point) <= 0.13 * 0.13) return point;
            }
            return null;
        }
        double radius = 0.62 + Math.min(1, depth) * 0.38 + depth * 0.075;
        double angle = Math.toRadians(getYRot()) - 0.32;
        double dx = Math.cos(angle) * radius;
        double dz = Math.sin(angle) * radius;
        for (int arm = 0; arm < 4; arm++) {
            Vec3 point = new Vec3(getX() + dx, y, getZ() + dz);
            if (box.distanceToSqr(point) <= 0.22 * 0.22) return point;
            double previousX = dx;
            dx = -dz;
            dz = previousX;
        }
        return null;
    }
}
