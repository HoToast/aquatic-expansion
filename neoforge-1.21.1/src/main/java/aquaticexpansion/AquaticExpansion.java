package aquaticexpansion;

import aquaticexpansion.config.ReefFishConfig;
import aquaticexpansion.config.DrownedCaptainConfig;
import aquaticexpansion.network.FlintlockNetwork;
import aquaticexpansion.network.ParalysisNetwork;
import aquaticexpansion.world.BaseFishSpawnWeight;
import aquaticexpansion.registry.ModStructures;
import aquaticexpansion.item.PressureSuitArmorMaterial;
import aquaticexpansion.world.SquidSpawnWeight;
import aquaticexpansion.config.WaterAmbientCapConfig;
import aquaticexpansion.item.SeaPlatinumArmorMaterial;
import aquaticexpansion.item.CutlassItem;
import aquaticexpansion.loot.OceanFishing;
import aquaticexpansion.loot.UniformLootingBonus;
import aquaticexpansion.recipe.OrderedShapedRecipe;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModFeatures;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import aquaticexpansion.registry.ModSoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.component.DataComponents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

@Mod(AquaticExpansion.MOD_ID)
public final class AquaticExpansion {
    public static final String MOD_ID = "aquatic_expansion";

    public AquaticExpansion(IEventBus modBus, ModContainer container) {
        ModBlocks.register(modBus);
        ModFeatures.register(modBus);
        ModStructures.register(modBus);
        PressureSuitArmorMaterial.register(modBus);
        SeaPlatinumArmorMaterial.register(modBus);
        ModEntityTypes.register(modBus);
        ModItems.register(modBus);
        ModEffects.register(modBus);
        ModPotions.register(modBus);
        ModSoundEvents.register(modBus);
        OrderedShapedRecipe.register(modBus);
        UniformLootingBonus.register(modBus);
        OceanFishing.register(modBus);
        BaseFishSpawnWeight.register(modBus);
        SquidSpawnWeight.register(modBus);
        modBus.addListener(FlintlockNetwork::register);
        modBus.addListener(ParalysisNetwork::register);
        modBus.addListener(AquaticExpansion::applyItemComponents);
        container.registerConfig(ModConfig.Type.SERVER, DrownedCaptainConfig.SPEC, MOD_ID + "-drowned-captain.toml");
        NeoForge.EVENT_BUS.addListener(AquaticExpansion::scaleTropicalFishBounds);
        container.registerConfig(ModConfig.Type.COMMON, ReefFishConfig.SPEC);
        container.registerConfig(ModConfig.Type.SERVER, WaterAmbientCapConfig.SPEC);
    }

    private static void applyItemComponents(ModifyDefaultComponentsEvent event) {
        event.modify(ModItems.RUSTED_CUTLASS.get(),
                components -> components.set(DataComponents.MAX_DAMAGE, CutlassItem.RUSTED_DURABILITY));
    }

    private static void scaleTropicalFishBounds(EntityEvent.Size event) {
        if (event.getEntity().getType() == EntityType.TROPICAL_FISH) {
            event.setNewSize(event.getNewSize().scale(0.85F));
        }
    }
}
