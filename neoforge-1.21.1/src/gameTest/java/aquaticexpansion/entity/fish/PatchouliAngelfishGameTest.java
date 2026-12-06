package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PatchouliAngelfishGameTest {
    private static final String TANK = "sea_urchin_contact";

    @GameTest(template = TANK)
    public static void patchouliNamesAreExactAndPreserveEveryPreset(GameTestHelper test) {
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        for (String preset : MarineAngelfish.VARIANTS) {
            var fish = type.create(test.getLevel());
            fish.setVariant(preset);
            for (String name : List.of("Patchy", "Patchouli", "pAtChY", "PATCHOULI")) {
                fish.setCustomName(Component.literal(name));
                test.assertTrue(fish.appearanceId().equals(MarineAngelfish.PATCHOULI_APPEARANCE)
                        && fish.variantId().equals(preset), "Name did not overlay " + preset + ": " + name);
            }
            for (String name : List.of("Patchy Jr", " Patchouli", "Patchy ", "Patchoulı", "Regal")) {
                fish.setCustomName(Component.literal(name));
                test.assertTrue(fish.appearanceId().equals(preset), "Unexpected match: " + name);
            }
            fish.setCustomName(null);
            test.assertTrue(fish.appearanceId().equals(preset), "Removing the custom name changed the original preset");
        }
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void patchouliUsesExistingSaveBucketAndNameSync(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        var first = type.create(level);
        first.setVariant("blue_ring");
        first.setBaby(true);
        first.setCustomName(Component.literal("pATCHouli"));
        var saved = first.saveWithoutId(new CompoundTag());
        test.assertTrue(saved.getString("Variant").equals("blue_ring"), "Save contained the overlay instead of the preset");
        var loaded = type.create(level);
        loaded.load(saved);
        assertNamedJuvenile(test, loaded);

        var cell = new BlockPos(8, 2, 4);
        test.setBlock(cell, Blocks.WATER);
        var worldCell = test.absolutePos(cell);
        loaded.setPos(Vec3.atBottomCenterOf(worldCell));
        level.addFreshEntity(loaded);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "patchouli_qa"), net.minecraft.server.level.ClientInformation.createDefault());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(loaded.interact(player, InteractionHand.MAIN_HAND).consumesAction() && loaded.isRemoved(),
                "Named angelfish did not enter the bucket");
        var bucket = ModItems.MARINE_ANGELFISH_BUCKET.get();
        var captured = player.getMainHandItem();
        test.assertTrue(captured.is(bucket) && captured.getHoverName().getString().equals("pATCHouli")
                        && captured.get(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA).copyTag().getString("Variant").equals("blue_ring"),
                "Bucket lost the custom name or preset");
        bucket.checkExtraContent(player, level, captured, worldCell);
        var released = level.getEntitiesOfClass(MarineAngelfish.class, new AABB(worldCell).inflate(0.5));
        test.assertTrue(released.size() == 1 && released.get(0).fromBucket(), "Expected one released fish");
        var fish = released.get(0);
        try {
            assertNamedJuvenile(test, fish);
            var replica = type.create(level);
            syncNameAndPreset(fish, replica);
            assertNamedJuvenile(test, replica);
            fish.setCustomName(Component.literal("Blue"));
            syncNameAndPreset(fish, replica);
            test.assertTrue(fish.appearanceId().equals("blue_ring") && replica.appearanceId().equals("blue_ring"),
                    "Rename did not restore the original appearance locally and after synchronization");
        } finally {
            fish.discard();
        }
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void patchouliIsExcludedFromNaturalSpawnAndRegularEggs(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        var floor = test.absolutePos(new BlockPos(5, 2, 4));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hit = new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false);
        for (int attempt = 0; attempt < 24; attempt++) {
            var fish = type.create(level);
            fish.setPos(Vec3.atBottomCenterOf(floor.above()));
            EventHooks.finalizeMobSpawn(fish, level, level.getCurrentDifficultyAt(floor),
                    MobSpawnType.NATURAL, null);
            assertOrdinary(test, fish);
            var stack = ModItems.MARINE_ANGELFISH_SPAWN_EGG.get().getDefaultInstance();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            test.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Regular spawn egg did not spawn an angelfish");
            var spawned = level.getEntitiesOfClass(MarineAngelfish.class, new AABB(floor.above()));
            test.assertTrue(spawned.size() == 1, "Expected one angelfish from each egg");
            assertOrdinary(test, spawned.get(0));
            spawned.get(0).discard();
        }
        test.succeed();
    }

    private static void assertNamedJuvenile(GameTestHelper test, MarineAngelfish fish) {
        test.assertTrue(fish.isBaby() && fish.variantId().equals("blue_ring")
                        && fish.appearanceId().equals(MarineAngelfish.PATCHOULI_APPEARANCE),
                "Named juvenile lost its age, name or underlying preset");
    }

    private static void assertOrdinary(GameTestHelper test, MarineAngelfish fish) {
        test.assertTrue(fish.getCustomName() == null && MarineAngelfish.VARIANTS.contains(fish.variantId())
                        && fish.variantId().equals(fish.appearanceId()), "An ordinary spawn rolled the name overlay");
    }

    private static void syncNameAndPreset(MarineAngelfish fish, MarineAngelfish replica) {
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(Unpooled.buffer(), fish.registryAccess());
        try {
            ClientboundSetEntityDataPacket.STREAM_CODEC.encode(buffer, new ClientboundSetEntityDataPacket(fish.getId(), fish.getEntityData().packDirty()));
            replica.getEntityData().assignValues(ClientboundSetEntityDataPacket.STREAM_CODEC.decode(buffer).packedItems());
        } finally {
            buffer.release();
        }
    }
}
