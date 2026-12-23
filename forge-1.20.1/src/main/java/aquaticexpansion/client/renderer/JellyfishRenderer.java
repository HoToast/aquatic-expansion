package aquaticexpansion.client.renderer;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.model.JellyfishModel;
import aquaticexpansion.entity.fish.Jellyfish;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class JellyfishRenderer extends MobRenderer<Jellyfish, JellyfishModel> {
    private final ResourceLocation texture;

    private JellyfishRenderer(EntityRendererProvider.Context context, Jellyfish.Species species) {
        super(context, new JellyfishModel(species), 0);
        texture = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                "textures/entity/" + species.id + "/default.png");
    }

    @SubscribeEvent
    public static void registerRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.SPOTTED_JELLYFISH.get(),
                context -> new JellyfishRenderer(context, Jellyfish.Species.SPOTTED));
        event.registerEntityRenderer(ModEntityTypes.IMMORTAL_JELLYFISH.get(),
                context -> new JellyfishRenderer(context, Jellyfish.Species.IMMORTAL));
        event.registerEntityRenderer(ModEntityTypes.LIONS_MANE_JELLYFISH.get(),
                context -> new JellyfishRenderer(context, Jellyfish.Species.LIONS_MANE));
        event.registerEntityRenderer(ModEntityTypes.GIANT_PHANTOM_JELLYFISH.get(),
                context -> new JellyfishRenderer(context, Jellyfish.Species.GIANT_PHANTOM));
    }

    @Override
    public boolean shouldRender(Jellyfish jelly, Frustum frustum, double x, double y, double z) {
        if (!jelly.shouldRender(x, y, z)) return false;
        double radius = switch (jelly.species()) {
            case GIANT_PHANTOM -> jelly.isStranded() ? 9 : 4.1;
            case LIONS_MANE -> jelly.isStranded() ? 5.5 : 3;
            default -> 1.3;
        };
        AABB bounds = jelly.getBoundingBox().inflate(radius, 0.9, radius);
        return frustum.isVisible(bounds.expandTowards(0, -jelly.species().drop, 0));
    }

    @Override
    protected void setupRotations(Jellyfish jelly, PoseStack stack, float age, float yaw, float partialTick) {
        float facing = jelly.isInWater() ? Mth.rotLerp(partialTick, jelly.yRotO, jelly.getYRot()) : yaw;
        super.setupRotations(jelly, stack, age, facing, partialTick);
        // The authored origin is below the arms. Keep the physical box on the bell.
        if (!jelly.isStranded()) stack.translate(0, -jelly.species().drop, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(Jellyfish jelly) {
        return texture;
    }
}
