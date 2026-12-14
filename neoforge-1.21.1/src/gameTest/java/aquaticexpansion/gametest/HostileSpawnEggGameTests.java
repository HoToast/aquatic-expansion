package aquaticexpansion.gametest;

import net.minecraft.world.item.ItemStack;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HostileSpawnEggGameTests {
    @GameTest(template = "sea_platinum_test")
    public static void hostileEggsAppearInBothTabsAndSpawnTheirMobs(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        verifyEgg(test, ModItems.DROWNED_SAILOR_SPAWN_EGG.get(), ModEntityTypes.DROWNED_SAILOR.get(), 0x596C85, 0xC4BFA9);
        verifyEgg(test, ModItems.DROWNED_CAPTAIN_SPAWN_EGG.get(), ModEntityTypes.DROWNED_CAPTAIN.get(), 0x212F43, 0xAA8D58);
        verifyEgg(test, ModItems.GLYDE_SPAWN_EGG.get(), ModEntityTypes.GLYDE.get(), 0x8449BC, 0xF2B2E1);
        verifyEgg(test, ModItems.SKELETON_FISH_SPAWN_EGG.get(), ModEntityTypes.SKELETON_FISH.get(), 0x515B69, 0xA4D1C5);
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test")
    public static void pelagicEggsAppearInBothTabsAndSpawnOneFishEach(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        verifyEgg(test, ModItems.SKIPJACK_TUNA_SPAWN_EGG.get(), ModEntityTypes.SKIPJACK_TUNA.get(), 0xBBCDD5, 0x263650);
        verifyEgg(test, ModItems.SAILFISH_SPAWN_EGG.get(), ModEntityTypes.SAILFISH.get(), 0x284972, 0x78A9C8);
        verifyEgg(test, ModItems.TUNA_SPAWN_EGG.get(), ModEntityTypes.TUNA.get(), 0x193657, 0xB6CED8);
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test")
    public static void wrasseAndMakoEggsAppearInBothTabsAndSpawnOneFishEach(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        verifyEgg(test, ModItems.HUMPHEAD_WRASSE_SPAWN_EGG.get(), ModEntityTypes.HUMPHEAD_WRASSE.get(),
                0x2F8F87, 0xA4CB99);
        verifyEgg(test, ModItems.SHORTFIN_MAKO_SHARK_SPAWN_EGG.get(), ModEntityTypes.SHORTFIN_MAKO_SHARK.get(),
                0x213F61, 0xC7D3D3);
        test.succeed();
    }

    private static void verifyEgg(GameTestHelper test, SpawnEggItem egg, EntityType<? extends Mob> type,
                                  int baseColor, int patternColor) {
        var typeId = EntityType.getKey(type);
        var eggId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, typeId.getPath() + "_spawn_egg");
        test.assertTrue(BuiltInRegistries.ITEM.get(eggId) == egg && egg.getType(ItemStack.EMPTY) == type,
                eggId + " must be registered for " + typeId);
        test.assertTrue(egg.getColor(0) == baseColor && egg.getColor(1) == patternColor,
                eggId + " must use the delivered base and pattern colors");

        var modTabId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID);
        var modTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(modTabId);
        var spawnEggsTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.SPAWN_EGGS);
        test.assertTrue(modTab.getDisplayItems().stream().filter(stack -> stack.is(egg)).count() == 1
                        && spawnEggsTab.getDisplayItems().stream().filter(stack -> stack.is(egg)).count() == 1,
                eggId + " must appear once in both creative tabs");

        var floor = new BlockPos(2, 1, 2);
        test.setBlock(floor, Blocks.STONE);
        var ground = test.absolutePos(floor);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(ground.above()), Direction.UP, ground, false);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stack = egg.getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        test.assertTrue(egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                        && stack.isEmpty(), eggId + " must consume one egg on successful use");
        var spawned = test.getLevel().getEntitiesOfClass(Mob.class, new AABB(ground.above()));
        test.assertTrue(spawned.size() == 1 && spawned.get(0).getType() == type && !spawned.get(0).isBaby(),
                eggId + " must spawn exactly one adult of the selected type");
        spawned.get(0).discard();
    }
}
