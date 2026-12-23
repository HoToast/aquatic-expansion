package aquaticexpansion.item;

import aquaticexpansion.client.renderer.HarpoonItemRenderer;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** Ammunition only. Does not inherit throwing, loading or dispenser actions from HarpoonItem. */
public final class SteelHarpoonItem extends Item {
    public SteelHarpoonItem() {
        super(new Properties().stacksTo(64));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return HarpoonItemRenderer.instance();
            }
        });
    }
}
