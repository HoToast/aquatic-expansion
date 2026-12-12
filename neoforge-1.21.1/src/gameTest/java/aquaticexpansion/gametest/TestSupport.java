package aquaticexpansion.gametest;

import net.minecraft.world.item.alchemy.Potion;

import net.minecraft.world.level.chunk.status.ChunkStatus;

import net.minecraft.world.level.chunk.status.ChunkPyramid;

import net.minecraft.world.level.chunk.ChunkAccess;

import net.minecraft.util.StaticCache2D;

import net.minecraft.server.level.WorldGenRegion;

import net.minecraft.server.level.GenerationChunkHolder;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.LootTable;

public final class TestSupport {
    public static net.minecraft.server.level.ServerPlayer survivalPlayer(ServerLevel level) {
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "AquaticTest");
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player, cookie) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet, @javax.annotation.Nullable net.minecraft.network.PacketSendListener listener) {}
        };
        player.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    private TestSupport() {
    }

    public static Holder<Enchantment> enchantment(ServerLevel level, ResourceKey<Enchantment> key) {
        return level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }

    public static PotionContents potionContents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }

    public static void applyEquipment(LivingEntity entity, ItemStack stack, EquipmentSlot slot) {
        stack.forEachModifier(slot, (attribute, modifier) -> {
            var instance = entity.getAttribute(attribute);
            if (instance != null) {
                instance.addOrUpdateTransientModifier(modifier);
            }
        });
    }

    public static boolean hasModifiers(ItemStack stack, EquipmentSlot slot) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
                .anyMatch(entry -> entry.slot().test(slot));
    }

    public static ItemStack brew(ServerLevel level, ItemStack input, ItemStack reagent) {
        return level.potionBrewing().hasMix(input, reagent) ? level.potionBrewing().mix(reagent, input) : ItemStack.EMPTY;
    }

    public static Holder<Potion> potion(ItemStack stack) {
        return potionContents(stack).potion().orElse(null);
    }

    public static WorldGenRegion worldGenRegion(ServerLevel level, ChunkAccess chunk) {
        var pos = chunk.getPos();
        var cache = StaticCache2D.<GenerationChunkHolder>create(pos.x, pos.z, 0, (x, z) -> new GenerationChunkHolder(pos) {
            @Override public int getTicketLevel() { return 0; }
            @Override public int getQueueLevel() { return 0; }
            @Override public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
        });
        return new WorldGenRegion(level, cache, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES), chunk);
    }

    public static JsonElement lootJson(ServerLevel level, LootTable table) {
        return LootTable.DIRECT_CODEC.encodeStart(
                level.registryAccess().createSerializationContext(JsonOps.INSTANCE), table).getOrThrow();
    }
}
