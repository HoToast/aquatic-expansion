package aquaticexpansion.item;

import aquaticexpansion.entity.projectile.DragonFangArrow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class DragonFangArrowItem extends ArrowItem {
    public DragonFangArrowItem() {
        super(new Properties());
    }

    @Override
    public AbstractArrow createArrow(Level level, ItemStack stack, LivingEntity shooter) {
        return new DragonFangArrow(level, shooter);
    }

    @Override
    public boolean isInfinite(ItemStack ammo, ItemStack bow, Player player) {
        return false;
    }
}
