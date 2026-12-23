package aquaticexpansion.advancement;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mako.MakoBlast;
import aquaticexpansion.registry.ModBlocks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class OceanAdvancements {
    private static final DeferredRegister<ItemSubPredicate.Type<?>> PREDICATES =
            DeferredRegister.create(Registries.ITEM_SUB_PREDICATE_TYPE, AquaticExpansion.MOD_ID);
    static {
        PREDICATES.register("bucket_variant", () -> new ItemSubPredicate.Type<>(Codec.STRING.xmap(BucketVariant::new, BucketVariant::id)));
    }

    private record BucketVariant(String id) implements ItemSubPredicate {
        public boolean matches(ItemStack stack) {
            var data = stack.get(DataComponents.BUCKET_ENTITY_DATA);
            return data != null && id.equals(data.copyTag().getString("Variant"));
        }
    }

    private static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, AquaticExpansion.MOD_ID);
    private static final DeferredHolder<CriterionTrigger<?>, TaggedLocation> LOCATION =
            TRIGGERS.register("tagged_location", TaggedLocation::new);
    private static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> UNSCOPED_RIFLE_KILL =
            TRIGGERS.register("unscoped_rifle_kill", PlayerTrigger::new);
    private static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> SEA_DRAKE_HUNT =
            TRIGGERS.register("sea_drake_harpoon_hunt", PlayerTrigger::new);
    private static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> MAKO_ACTIVATED =
            TRIGGERS.register("mako_activated", PlayerTrigger::new);
    private static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> MAKO_DRILLED_ORE =
            TRIGGERS.register("mako_drilled_ore", PlayerTrigger::new);
    private static final DeferredHolder<CriterionTrigger<?>, PlayerTrigger> MAKO_BANZAI =
            TRIGGERS.register("mako_banzai", PlayerTrigger::new);
    private OceanAdvancements() {}

    public static void register(IEventBus bus) {
        TRIGGERS.register(bus);
        PREDICATES.register(bus);
    }

    @SubscribeEvent
    public static void checkLocation(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) LOCATION.get().check(player);
    }

    public static void makoActivated(ServerPlayer pilot) {
        MAKO_ACTIVATED.get().trigger(pilot);
    }

    public static void makoDrilled(ServerPlayer pilot, BlockState mined) {
        if (mined.is(ModBlocks.SEA_PLATINUM_ORE.get()) || mined.is(ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE.get())
                || mined.is(ModBlocks.COMBUSTIBLE_ICE_ORE.get()) || mined.is(ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get())) {
            MAKO_DRILLED_ORE.get().trigger(pilot);
        }
    }

    @SubscribeEvent
    public static void onMakoBlast(MakoBlast.Resolved event) {
        // One report per hull. A pilot killed in this blast remains eligible until respawn.
        if (event.result.hostiles() < 6) return;
        event.result.driver().ifPresent(id -> {
            if (event.level.getPlayerByUUID(id) instanceof ServerPlayer pilot) {
                MAKO_BANZAI.get().trigger(pilot);
            }
        });
    }

    public static void unscopedRifleKill(ServerPlayer player) { UNSCOPED_RIFLE_KILL.get().trigger(player); }
    static void seaDrakeHunt(ServerPlayer player) { SEA_DRAKE_HUNT.get().trigger(player); }

    private static final class TaggedLocation extends SimpleCriterionTrigger<LocationInstance> {
        public Codec<LocationInstance> codec() { return LocationInstance.CODEC; }

        void check(ServerPlayer player) {
            var level = player.serverLevel();
            var pos = player.blockPosition();
            if (level.hasChunkAt(pos)) {
                trigger(player, test -> test.biome.map(tag -> level.getBiome(pos).is(tag)).orElseGet(() ->
                        level.structureManager().getStructureWithPieceAt(pos, test.structure.orElseThrow()).isValid()));
            }
        }
    }

    private record LocationInstance(Optional<ContextAwarePredicate> player, Optional<TagKey<Biome>> biome,
                                    Optional<TagKey<Structure>> structure) implements SimpleCriterionTrigger.SimpleInstance {
        private static final Codec<LocationInstance> CODEC = RecordCodecBuilder.<LocationInstance>create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(LocationInstance::player),
                TagKey.codec(Registries.BIOME).optionalFieldOf("biome_tag").forGetter(LocationInstance::biome),
                TagKey.codec(Registries.STRUCTURE).optionalFieldOf("structure_tag").forGetter(LocationInstance::structure))
                .apply(instance, LocationInstance::new)).validate(value -> value.biome.isPresent() == value.structure.isPresent()
                        ? DataResult.error(() -> "Expected exactly one biome_tag or structure_tag") : DataResult.success(value));
    }
}
