package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.authlib.GameProfile;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegalAngelfishGameTest {
    private static final String TANK = "sea_urchin_contact";
    private static final List<String> PRESETS = List.of("emperor", "majestic", "blue_ring", "blue_face", "french", "regal");

    @GameTest(template = TANK)
    public static void naturalAngelfishIndependentlySelectAllSixPresets(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        var position = test.absolutePos(new BlockPos(6, 3, 4));
        Set<String> seen = new HashSet<>();
        boolean mixedPack = false;
        for (int pack = 0; pack < 48; pack++) {
            SpawnGroupData group = null;
            Set<String> packPresets = new HashSet<>();
            for (int member = 0; member < 2; member++) {
                var fish = type.create(level);
                fish.setPos(position.getCenter());
                group = EventHooks.finalizeMobSpawn(fish, level, level.getCurrentDifficultyAt(position),
                        MobSpawnType.NATURAL, group);
                packPresets.add(fish.variantId());
            }
            seen.addAll(packPresets);
            mixedPack |= packPresets.size() > 1;
        }
        test.assertTrue(MarineAngelfish.VARIANTS.equals(PRESETS) && seen.equals(Set.copyOf(PRESETS)) && mixedPack,
                "Natural spawn initialization did not select all six stable presets independently: " + seen);
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void angelfishSavesPreserveLegacyIdsAndRegalThroughMaturity(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        for (String name : PRESETS) {
            CompoundTag saved = new CompoundTag();
            saved.putString("Variant", name);
            saved.putInt("Age", -1);
            var juvenile = type.create(level);
            juvenile.readAdditionalSaveData(saved);
            test.assertTrue(juvenile.isBaby() && juvenile.variantId().equals(name), "Read changed preset " + name);
            var restored = type.create(level);
            restored.load(juvenile.saveWithoutId(new CompoundTag()));
            restored.aiStep();
            test.assertTrue(!restored.isBaby() && restored.variantId().equals(name), "Growth changed preset " + name);
        }
        var legacy = type.create(level);
        CompoundTag badSave = new CompoundTag();
        badSave.putString("Variant", "unknown_preset");
        legacy.readAdditionalSaveData(badSave);
        test.assertTrue(legacy.variantId().equals("emperor"), "Unknown preset did not fall back to Emperor");
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 175)
    public static void mixedAngelfishParentsHaveOffspringWithAParentPreset(GameTestHelper test) {
        breed(test, "emperor");
    }

    @GameTest(template = TANK, timeoutTicks = 175)
    public static void twoRegalAngelfishHaveRegalOffspring(GameTestHelper test) {
        breed(test, "regal");
    }

    private static void breed(GameTestHelper test, String secondPreset) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(4, 1, 2), new BlockPos(8, 5, 6))) {
            boolean wall = pos.getY() == 1 || pos.getY() == 5 || pos.getX() == 4 || pos.getX() == 8
                    || pos.getZ() == 2 || pos.getZ() == 6;
            test.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
        var level = test.getLevel();
        var type = ModEntityTypes.MARINE_ANGELFISH.get();
        var first = test.spawn(type, 5.6F, 3, 4.5F);
        var second = test.spawn(type, 6.9F, 3, 4.5F);
        first.setVariant("regal");
        first.setCustomName(Component.literal("Patchy"));
        second.setVariant(secondPreset);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "regal_qa"), net.minecraft.server.level.ClientInformation.createDefault());
        for (MarineAngelfish parent : List.of(first, second)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TUBE_CORAL));
            test.assertTrue(parent.interact(player, InteractionHand.MAIN_HAND).consumesAction()
                    && player.getMainHandItem().isEmpty(), "A parent did not accept coral");
        }
        AABB bounds = AABB.encapsulatingFullBlocks(test.absolutePos(new BlockPos(4, 1, 2)), test.absolutePos(new BlockPos(9, 6, 7)));
        test.succeedWhen(() -> {
            var juveniles = level.getEntitiesOfClass(MarineAngelfish.class, bounds, MarineAngelfish::isBaby);
            test.assertTrue(juveniles.size() == 1, "Expected one angelfish offspring");
            var baby = juveniles.get(0);
            test.assertTrue(baby.variantId().equals("regal") || baby.variantId().equals(secondPreset),
                    "The baby did not inherit either parent's appearance");
            test.assertTrue(baby.getCustomName() == null && baby.appearanceId().equals(baby.variantId()),
                    "A named parent's appearance overlay must not be inherited");
            var restored = type.create(level);
            restored.load(baby.saveWithoutId(new CompoundTag()));
            test.assertTrue(restored.isBaby() && restored.variantId().equals(baby.variantId()),
                    "The baby lost its appearance or age during save/load");
        });
    }
}
