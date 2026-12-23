package aquaticexpansion.advancement;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoBlast;
import aquaticexpansion.registry.ModBlocks;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class OceanAdvancements {
    private static final TaggedLocation LOCATION = new TaggedLocation();
    private static final CombatTrigger UNSCOPED_RIFLE_KILL = new CombatTrigger("unscoped_rifle_kill");
    private static final CombatTrigger SEA_DRAKE_HUNT = new CombatTrigger("sea_drake_harpoon_hunt");
    private static final CombatTrigger MAKO_ACTIVATED = new CombatTrigger("mako_activated");
    private static final CombatTrigger MAKO_DRILLED_ORE = new CombatTrigger("mako_drilled_ore");
    private static final CombatTrigger MAKO_BANZAI = new CombatTrigger("mako_banzai");

    private OceanAdvancements() {}

    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CriteriaTriggers.register(LOCATION);
            CriteriaTriggers.register(UNSCOPED_RIFLE_KILL);
            CriteriaTriggers.register(SEA_DRAKE_HUNT);
            CriteriaTriggers.register(MAKO_ACTIVATED);
            CriteriaTriggers.register(MAKO_DRILLED_ORE);
            CriteriaTriggers.register(MAKO_BANZAI);
        });
    }

    @SubscribeEvent
    public static void checkLocation(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            LOCATION.check(player);
        }
    }

    public static void makoActivated(ServerPlayer pilot) {
        MAKO_ACTIVATED.complete(pilot);
    }

    public static void makoDrilled(ServerPlayer pilot, BlockState mined) {
        if (mined.is(ModBlocks.SEA_PLATINUM_ORE.get()) || mined.is(ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE.get())
                || mined.is(ModBlocks.COMBUSTIBLE_ICE_ORE.get()) || mined.is(ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get())) {
            MAKO_DRILLED_ORE.complete(pilot);
        }
    }

    @SubscribeEvent
    public static void onMakoBlast(MakoBlast.Resolved event) {
        // One report per hull. A pilot killed in this blast remains eligible until respawn.
        if (event.result.hostiles() < 6) return;
        event.result.driver().ifPresent(id -> {
            if (event.level.getPlayerByUUID(id) instanceof ServerPlayer pilot) {
                MAKO_BANZAI.complete(pilot);
            }
        });
    }

    public static void unscopedRifleKill(ServerPlayer player) {
        UNSCOPED_RIFLE_KILL.complete(player);
    }

    static void seaDrakeHunt(ServerPlayer player) {
        SEA_DRAKE_HUNT.complete(player);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    private static final class TaggedLocation extends SimpleCriterionTrigger<LocationInstance> {
        private static final ResourceLocation ID = id("tagged_location");

        @Override
        public ResourceLocation getId() {
            return ID;
        }

        @Override
        protected LocationInstance createInstance(JsonObject json, ContextAwarePredicate player,
                                                  DeserializationContext context) {
            if (json.has("biome_tag") == json.has("structure_tag")) {
                throw new JsonSyntaxException("Expected exactly one of biome_tag and structure_tag");
            }
            if (json.has("biome_tag")) {
                return new LocationInstance(player,
                        TagKey.create(Registries.BIOME, readTag(json, "biome_tag")), null);
            }
            return new LocationInstance(player, null,
                    TagKey.create(Registries.STRUCTURE, readTag(json, "structure_tag")));
        }

        private static ResourceLocation readTag(JsonObject json, String field) {
            return ResourceLocation.parse(GsonHelper.getAsString(json, field));
        }

        void check(ServerPlayer player) {
            trigger(player, instance -> instance.matches(player.serverLevel(), player.blockPosition()));
        }
    }

    private static final class LocationInstance extends AbstractCriterionTriggerInstance {
        private final TagKey<Biome> biome;
        private final TagKey<Structure> structure;

        LocationInstance(ContextAwarePredicate player, TagKey<Biome> biome, TagKey<Structure> structure) {
            super(TaggedLocation.ID, player);
            this.biome = biome;
            this.structure = structure;
        }

        boolean matches(ServerLevel level, BlockPos pos) {
            if (!level.hasChunkAt(pos)) {
                return false;
            }
            // Vanilla looks up starts using this chunk's existing structure references.
            return biome != null ? level.getBiome(pos).is(biome)
                    : level.structureManager().getStructureWithPieceAt(pos, structure).isValid();
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            JsonObject json = super.serializeToJson(context);
            if (biome != null) {
                json.addProperty("biome_tag", biome.location().toString());
            } else {
                json.addProperty("structure_tag", structure.location().toString());
            }
            return json;
        }
    }

    private static final class CombatTrigger extends SimpleCriterionTrigger<AbstractCriterionTriggerInstance> {
        private final ResourceLocation id;

        CombatTrigger(String name) {
            id = OceanAdvancements.id(name);
        }

        @Override
        public ResourceLocation getId() {
            return id;
        }

        @Override
        protected AbstractCriterionTriggerInstance createInstance(JsonObject json, ContextAwarePredicate player,
                                                                  DeserializationContext context) {
            return new AbstractCriterionTriggerInstance(id, player) {};
        }

        void complete(ServerPlayer player) {
            trigger(player, instance -> true);
        }
    }
}
