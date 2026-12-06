package aquaticexpansion.item;

import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;

public final class ReefFishBucketItem extends MobBucketItem {
    private final List<String> variants;

    public ReefFishBucketItem(Supplier<? extends EntityType<? extends AbstractBreedableMarineFish>> type,
                              List<String> variants, Properties properties) {
        super(type, () -> Fluids.WATER, () -> SoundEvents.BUCKET_EMPTY_FISH, properties);
        this.variants = variants;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        String variant = AbstractBreedableMarineFish.getStoredVariant(stack.getTag(), variants);
        if (variant != null) {
            tooltip.add(Component.translatable(getDescriptionId() + ".variant." + variant)
                    .withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        }
    }
}
