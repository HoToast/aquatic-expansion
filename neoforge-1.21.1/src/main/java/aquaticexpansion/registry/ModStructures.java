package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.AbandonedMinefieldPiece;
import aquaticexpansion.worldgen.AbandonedMinefieldStructure;
import aquaticexpansion.worldgen.CoastalCampGround;
import aquaticexpansion.worldgen.CoastalCampStructure;
import aquaticexpansion.worldgen.ResearchStationPiece;
import aquaticexpansion.worldgen.ResearchStationStructure;
import aquaticexpansion.worldgen.SubmarineWreckStructure;
import aquaticexpansion.worldgen.SubmarineOutfitting;
import aquaticexpansion.worldgen.WhaleFallStructure;
import aquaticexpansion.worldgen.WhaleFallSeating;
import aquaticexpansion.worldgen.atlantis.AtlantisPiece;
import aquaticexpansion.worldgen.atlantis.AtlantisStructure;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModStructures {
    private static final DeferredRegister<StructureType<?>> TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, AquaticExpansion.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, AquaticExpansion.MOD_ID);
    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
            DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, AquaticExpansion.MOD_ID);

    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<WhaleFallSeating>> WHALE_FALL_SEATING =
            PROCESSORS.register("whale_fall_seating", () -> () -> MapCodec.unit(WhaleFallSeating.INSTANCE));
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<CoastalCampGround>> COASTAL_CAMP_GROUND =
            PROCESSORS.register("coastal_camp_ground", () -> () -> MapCodec.unit(CoastalCampGround.INSTANCE));
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<ResearchStationPiece.MachineFacing>> STATION_MACHINE_FACING =
            PROCESSORS.register("station_machine_facing", () -> () -> MapCodec.unit(ResearchStationPiece.MachineFacing.INSTANCE));

    public static final DeferredHolder<StructureType<?>, StructureType<ResearchStationStructure>> RESEARCH_STATION =
            TYPES.register("research_station", () -> () -> ResearchStationStructure.CODEC);
    public static final DeferredHolder<StructureType<?>, StructureType<WhaleFallStructure>> WHALE_FALL =
            TYPES.register("whale_fall", () -> () -> WhaleFallStructure.CODEC);
    public static final DeferredHolder<StructureType<?>, StructureType<CoastalCampStructure>> COASTAL_CAMP =
            TYPES.register("coastal_camp", () -> () -> CoastalCampStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> RESEARCH_STATION_PIECE =
            PIECES.register("research_station", () -> (context, tag) -> new ResearchStationPiece(context.structureTemplateManager(), tag));
    public static final DeferredHolder<StructureType<?>, StructureType<AtlantisStructure>> SUNKEN_POLIS =
            TYPES.register("sunken_polis", () -> () -> AtlantisStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> ATLANTIS_MODULE =
            PIECES.register("atlantis_module", () -> (context, tag) -> new AtlantisPiece(context.structureTemplateManager(), tag));
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<AtlantisPiece.Flooding>> ATLANTIS_FLOODING =
            PROCESSORS.register("atlantis_flooding", () -> () -> MapCodec.unit(AtlantisPiece.Flooding.INSTANCE));

    public static final DeferredHolder<StructureType<?>, StructureType<AbandonedMinefieldStructure>> ABANDONED_MINEFIELD =
            TYPES.register("abandoned_minefield", () -> () -> AbandonedMinefieldStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> ABANDONED_MINEFIELD_PIECE =
            PIECES.register("abandoned_minefield", () -> (context, tag) -> new AbandonedMinefieldPiece(tag));

    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<SubmarineOutfitting>> SUBMARINE_OUTFITTING =
            PROCESSORS.register("submarine_outfitting", () -> () -> MapCodec.unit(SubmarineOutfitting.INSTANCE));
    public static final DeferredHolder<StructureType<?>, StructureType<SubmarineWreckStructure>> SUBMARINE_WRECK =
            TYPES.register("submarine_wreck", () -> () -> SubmarineWreckStructure.CODEC);

    private ModStructures() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
        PROCESSORS.register(bus);
    }
}
