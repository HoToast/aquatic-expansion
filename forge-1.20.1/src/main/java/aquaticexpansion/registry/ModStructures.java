package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.ResearchStationPiece;
import aquaticexpansion.worldgen.ResearchStationStructure;
import aquaticexpansion.worldgen.WhaleFallStructure;
import aquaticexpansion.worldgen.WhaleFallSeating;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModStructures {
    private static final DeferredRegister<StructureType<?>> TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, AquaticExpansion.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, AquaticExpansion.MOD_ID);
    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
            DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, AquaticExpansion.MOD_ID);

    public static final RegistryObject<StructureProcessorType<WhaleFallSeating>> WHALE_FALL_SEATING =
            PROCESSORS.register("whale_fall_seating", () -> () -> Codec.unit(WhaleFallSeating.INSTANCE));

    public static final RegistryObject<StructureType<ResearchStationStructure>> RESEARCH_STATION =
            TYPES.register("research_station", () -> () -> ResearchStationStructure.CODEC);
    public static final RegistryObject<StructureType<WhaleFallStructure>> WHALE_FALL =
            TYPES.register("whale_fall", () -> () -> WhaleFallStructure.CODEC);
    public static final RegistryObject<StructurePieceType> RESEARCH_STATION_PIECE =
            PIECES.register("research_station", () -> (context, tag) -> new ResearchStationPiece(context.structureTemplateManager(), tag));

    private ModStructures() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
        PROCESSORS.register(bus);
    }
}
