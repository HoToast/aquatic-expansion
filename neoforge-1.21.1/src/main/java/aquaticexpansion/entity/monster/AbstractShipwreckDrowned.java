package aquaticexpansion.entity.monster;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public abstract class AbstractShipwreckDrowned extends AbstractAdultDrowned {
    private static final ResourceKey<DamageType> MELEE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "drowned_crew_melee"));

    protected AbstractShipwreckDrowned(EntityType<? extends AbstractShipwreckDrowned> type, Level level) {
        super(type, level);
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) {
            // Summoning with explicit NBT can skip finalizeSpawn.
            equipWeapons();
        }
    }

    @Override
    protected final void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        equipWeapons();
    }

    @Override
    protected final void populateDefaultEquipmentEnchantments(ServerLevelAccessor level, RandomSource random, DifficultyInstance difficulty) {
    }

    protected abstract void equipWeapons();

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData group) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, group);
        if (getOffhandItem().is(Items.NAUTILUS_SHELL)) {
            setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        return result;
    }

    @Override
    public final boolean wantsToPickUp(ItemStack stack) {
        return false;
    }

    @Override
    protected final void handleAttributes(float specialMultiplier) {
        // Zombie leaders receive a random health boost and reinforcement chance.
        getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(0.0);
    }

    @Override
    protected final float getEquipmentDropChance(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? 0.0F : super.getEquipmentDropChance(slot);
    }

    protected final boolean hurtWithBlade(Entity target, float easy, float normal, float hard) {
        float damage = switch (level().getDifficulty()) {
            case EASY -> easy;
            case HARD -> hard;
            default -> normal;
        };
        // The difficulty table already includes scaling. The damage type preserves ordinary melee defenses.
        var type = level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(MELEE);
        var source = new DamageSource(type, this);
        if (!target.hurt(source, damage)) {
            return false;
        }
        if (level() instanceof ServerLevel serverLevel) {
            EnchantmentHelper.doPostAttackEffects(serverLevel, target, source);
        }
        setLastHurtMob(target);
        return true;
    }

    protected final void dropWithLooting(ItemStack stack, int looting, float baseChance, float perLevel) {
        if (!stack.isEmpty() && random.nextFloat() < baseChance + looting * perLevel) {
            // The captain keeps the same visible item throughout its death animation.
            spawnAtLocation(stack.copy());
        }
    }
}
