package aquaticexpansion;

import aquaticexpansion.advancement.OceanAdvancements;
import aquaticexpansion.config.DrownedCaptainConfig;
import aquaticexpansion.config.MakoClientConfig;
import aquaticexpansion.config.ReefFishConfig;
import aquaticexpansion.config.WaterAmbientCapConfig;
import aquaticexpansion.item.CutlassItem;
import aquaticexpansion.item.DrakeskinArmorMaterial;
import aquaticexpansion.item.PressureSuitArmorMaterial;
import aquaticexpansion.item.SeaPlatinumArmorMaterial;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;

@Mod(AquaticExpansion.MOD_ID)
public final class AquaticExpansion {
    public static final String MOD_ID = "aquatic_expansion";

    public AquaticExpansion(IEventBus modBus, ModContainer container) {
        ModBlocks.register(modBus);
        ModBlockEntities.register(modBus);
        MachineMenu.register(modBus);
        MakoMenu.register(modBus);
        ModFeatures.register(modBus);
        ModStructures.register(modBus);
        DrakeskinArmorMaterial.register(modBus);
        ModEnchantments.register(modBus);
        OceanAdvancements.register(modBus);
        modBus.addListener(CallOfTheDeepNetwork::register);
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
        container.registerConfig(ModConfig.Type.CLIENT, MakoClientConfig.SPEC, MOD_ID + "-mako-client.toml");
        container.registerConfig(ModConfig.Type.SERVER, WaterAmbientCapConfig.SPEC);
    }

    private static void applyItemComponents(ModifyDefaultComponentsEvent event) {
        event.modify(ModItems.CORAL_SWORD.get(), components -> components.set(DataComponents.MAX_DAMAGE, 232));
        event.modify(ModItems.CURSED_CORAL_SWORD.get(), components -> components.set(DataComponents.MAX_DAMAGE, 567));
        event.modify(ModItems.RUSTED_CUTLASS.get(),
                components -> components.set(DataComponents.MAX_DAMAGE, CutlassItem.RUSTED_DURABILITY));
    }

    private static void scaleTropicalFishBounds(EntityEvent.Size event) {
        if (event.getEntity().getType() == EntityType.TROPICAL_FISH) {
            event.setNewSize(event.getNewSize().scale(0.85F));
        }
    }
}
