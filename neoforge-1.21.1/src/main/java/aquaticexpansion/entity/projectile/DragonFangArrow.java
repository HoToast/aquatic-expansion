package aquaticexpansion.entity.projectile;

import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class DragonFangArrow extends AbstractArrow {
    public static final String ID = "dragon_fang_arrow";
    private static final double DAMAGE_MULTIPLIER = 1.5;
    private static final float AIR_INERTIA = 0.99F;

    public DragonFangArrow(EntityType<? extends DragonFangArrow> type, Level level) {
        super(type, level);
        setBaseDamage(getBaseDamage() * DAMAGE_MULTIPLIER);
    }

    public DragonFangArrow(Level level, LivingEntity shooter) {
        this(level, shooter, new ItemStack(ModItems.DRAGON_FANG_ARROW.get()), null);
    }

    public DragonFangArrow(Level level, LivingEntity shooter, ItemStack arrow, @Nullable ItemStack weapon) {
        super(ModEntityTypes.DRAGON_FANG_ARROW.get(), shooter, level, arrow, weapon);
        setBaseDamage(getBaseDamage() * DAMAGE_MULTIPLIER);
    }

    @Override
    protected float getWaterInertia() {
        return AIR_INERTIA;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(ModItems.DRAGON_FANG_ARROW.get());
    }
}
