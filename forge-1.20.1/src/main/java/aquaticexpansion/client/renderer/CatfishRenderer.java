package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.CatfishModel;
import aquaticexpansion.entity.fish.Catfish;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CatfishRenderer extends MobRenderer<Catfish, CatfishModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
            "textures/entity/catfish/default.png");

    private CatfishRenderer(EntityRendererProvider.Context context) {
        super(context, new CatfishModel(), 0.30F);
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.CATFISH.get(), CatfishRenderer::new);
    }

    @Override
    protected void setupRotations(Catfish fish, PoseStack stack, float age, float yaw, float partialTick) {
        float facing = fish.isInWater() ? Mth.rotLerp(partialTick, fish.yRotO, fish.getYRot()) : yaw;
        super.setupRotations(fish, stack, age, facing, partialTick);
    }

    @Override
    public ResourceLocation getTextureLocation(Catfish fish) {
        return TEXTURE;
    }
}
