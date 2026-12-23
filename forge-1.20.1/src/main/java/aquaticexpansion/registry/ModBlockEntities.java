package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.industry.MachineEntity;
import aquaticexpansion.block.NavalMineBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, AquaticExpansion.MOD_ID);

    public static final RegistryObject<BlockEntityType<NavalMineBlockEntity>> NAVAL_MINE =
            BLOCK_ENTITIES.register("naval_mine", () ->
                    BlockEntityType.Builder.of(NavalMineBlockEntity::new, ModBlocks.NAVAL_MINE.get()).build(null));

    public static final RegistryObject<BlockEntityType<MachineEntity>> SUPPLY_MACHINE =
            BLOCK_ENTITIES.register("supply_machine", () -> BlockEntityType.Builder.of(MachineEntity::new,
                    ModBlocks.OIL_REFINERY.get(), ModBlocks.AIR_COMPRESSOR.get()).build(null));

    private ModBlockEntities() {}

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
    }
}
