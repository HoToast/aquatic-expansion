package aquaticexpansion.client;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.item.HarpoonCrossbowItem;
import aquaticexpansion.registry.ModItems;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class HarpoonCrossbowClient {
    private HarpoonCrossbowClient() {}

    @SubscribeEvent
    public static void registerProperties(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var item = ModItems.HARPOON_CROSSBOW.get();
            ItemProperties.register(item, id("pulling"), (stack, level, user, seed) -> isPulling(stack, user) ? 1 : 0);
            ItemProperties.register(item, id("pull"), (stack, level, user, seed) -> isPulling(stack, user)
                    ? (float) user.getTicksUsingItem() / CrossbowItem.getChargeDuration(stack, user) : 0);
            ItemProperties.register(item, id("charged"), (stack, level, user, seed) -> CrossbowItem.isCharged(stack) ? 1 : 0);
            ItemProperties.register(item, id("harpoon_ammo"), (stack, level, user, seed) -> {
                var variant = HarpoonCrossbowItem.loadedVariant(stack);
                return variant == null ? 0 : variant.ordinal() + 1;
            });
        });
    }

    private static boolean isPulling(ItemStack stack, @Nullable LivingEntity user) {
        return user != null && user.isUsingItem() && user.getUseItem() == stack && !CrossbowItem.isCharged(stack);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name);
    }
}
