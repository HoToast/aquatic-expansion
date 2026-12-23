package aquaticexpansion;

import aquaticexpansion.advancement.OceanAdvancements;
import aquaticexpansion.config.MakoClientConfig;
import aquaticexpansion.config.ReefFishConfig;
import aquaticexpansion.config.DrownedCaptainConfig;
import aquaticexpansion.config.WaterAmbientCapConfig;
import aquaticexpansion.loot.OceanFishing;
import aquaticexpansion.loot.UniformLootingBonus;
import aquaticexpansion.network.CallOfTheDeepNetwork;
import aquaticexpansion.network.FlintlockNetwork;
import aquaticexpansion.network.ParalysisNetwork;
import aquaticexpansion.recipe.OrderedShapedRecipe;
import aquaticexpansion.registry.ModBlockEntities;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.industry.MachineMenu;
import aquaticexpansion.mako.MakoMenu;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModEnchantments;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModFeatures;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import aquaticexpansion.registry.ModSoundEvents;
import aquaticexpansion.registry.ModStructures;
import aquaticexpansion.world.BaseFishSpawnWeight;
import aquaticexpansion.world.SquidSpawnWeight;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(AquaticExpansion.MOD_ID)
public final class AquaticExpansion {
    public static final String MOD_ID = "aquatic_expansion";

    @SuppressWarnings("removal") // Forge 1.20.1 exposes entity dimension changes through this event.
    private static void scaleTropicalFishBounds(EntityEvent.Size event) {
        if (event.getEntity().getType() == EntityType.TROPICAL_FISH) {
            event.setNewSize(event.getNewSize().scale(0.85F), true);
        }
    }

    public AquaticExpansion(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();
        modEventBus.addListener(OceanAdvancements::setup);
        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        MachineMenu.register(modEventBus);
        MakoMenu.register(modEventBus);
        ModFeatures.register(modEventBus);
        ModStructures.register(modEventBus);
        ModEntityTypes.register(modEventBus);
        ModItems.register(modEventBus);
        OrderedShapedRecipe.register(modEventBus);
        ModEffects.register(modEventBus);
        ModEnchantments.register(modEventBus);
        ModPotions.register(modEventBus);
        ModSoundEvents.register(modEventBus);
        FlintlockNetwork.register(modEventBus);
        modEventBus.addListener(ParalysisNetwork::register);
        modEventBus.addListener(CallOfTheDeepNetwork::register);
        UniformLootingBonus.register(modEventBus);
        OceanFishing.register(modEventBus);
        BaseFishSpawnWeight.register(modEventBus);
        SquidSpawnWeight.register(modEventBus);
        MinecraftForge.EVENT_BUS.addListener(AquaticExpansion::scaleTropicalFishBounds);
        context.registerConfig(ModConfig.Type.COMMON, ReefFishConfig.SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, MakoClientConfig.SPEC, MOD_ID + "-mako-client.toml");
        modEventBus.addListener(WaterAmbientCapConfig::onConfigChanged);
        context.registerConfig(ModConfig.Type.SERVER, WaterAmbientCapConfig.SPEC);
        context.registerConfig(ModConfig.Type.SERVER, DrownedCaptainConfig.SPEC, MOD_ID + "-drowned-captain.toml");
    }
}
