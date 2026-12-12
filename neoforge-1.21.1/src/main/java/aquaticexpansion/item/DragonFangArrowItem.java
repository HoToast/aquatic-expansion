package aquaticexpansion.item;

import aquaticexpansion.entity.projectile.DragonFangArrow;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class DragonFangArrowItem extends ArrowItem {
    public DragonFangArrowItem() {
        super(new Properties());
    }

    @Override
    public AbstractArrow createArrow(Level level, ItemStack stack, LivingEntity shooter, @Nullable ItemStack weapon) {
        return new DragonFangArrow(level, shooter, stack.copyWithCount(1), weapon);
    }

    @Override
    public boolean isInfinite(ItemStack ammo, ItemStack bow, LivingEntity player) {
        return false;
    }
}
