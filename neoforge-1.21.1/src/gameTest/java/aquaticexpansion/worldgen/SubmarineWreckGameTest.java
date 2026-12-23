package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mixin.StructureTemplateAccess;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SubmarineWreckGameTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    @GameTest(template = "sea_platinum_test", batch = "submarine_wreck")
    public static void wreckFixturesRotateAndStayEmptyUntilOpened(GameTestHelper test) {
        var level = test.getLevel();
        var set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(id("submarine_wrecks"));
        test.assertTrue(set != null && set.structures().size() == 1
                && set.structures().get(0).structure().value().biomes().size() == 5
                && set.placement() instanceof RandomSpreadStructurePlacement grid
                && grid.spacing() == 40 && grid.separation() == 16, "Wreck placement");
        var target = test.absolutePos(new BlockPos(1, 2, 1));
        for (String variant : List.of("sunken", "breached", "severed")) {
            int command = switch (variant) { case "sunken" -> 20; case "breached" -> 16; default -> 21; };
            for (String suffix : List.of("", "_rolled")) {
                var template = level.getStructureManager().get(id("submarine_wreck/" + variant + suffix)).orElseThrow();
                for (var rotation : Rotation.values()) {
                    var settings = new StructurePlaceSettings().setRotation(rotation).setKnownShape(true)
                            .setBoundingBox(new BoundingBox(target)).addProcessor(SubmarineOutfitting.INSTANCE);
                    int oil = 0, air = 0, food = 0, supplies = 0, tech = 0;
                    for (var b : ((StructureTemplateAccess) template).aquaticExpansion$getPalettes().get(0).blocks()) {
                        if (b.nbt() == null) continue;
                        var origin = target.subtract(b.pos().rotate(rotation));
                        template.placeInWorld(level, origin, origin, settings, level.random, 18);
                        var live = level.getBlockState(target);
                        var facing = BlockStateProperties.HORIZONTAL_FACING;
                        test.assertTrue(live.is(b.state().getBlock()) && live.getValue(facing) ==
                                rotation.rotate(b.state().getValue(facing)), "Wrong facing " + variant + suffix + rotation);
                        var entity = level.getBlockEntity(target);
                        var blockId = BuiltInRegistries.BLOCK.getKey(live.getBlock());
                        if (blockId.equals(id("oil_refinery")) || blockId.equals(id("air_compressor"))) {
                            test.assertTrue(entity instanceof Container machine && machine.isEmpty()
                                    && entity.saveWithoutMetadata(level.registryAccess()).getInt("Kerosene") == 0
                                    && !live.getValue(BlockStateProperties.LIT), "Machine preloaded");
                            if (blockId.equals(id("oil_refinery"))) oil++;
                            else air++;
                        } else {
                            var chest = (ChestBlockEntity) entity;
                            String path = chest.saveWithoutMetadata(level.registryAccess()).getString("LootTable");
                            if (path.endsWith("/technology")) {
                                test.assertTrue(b.pos().getZ() == command, "Technology outside command room");
                                tech++;
                            }
                            if (path.endsWith("/food")) food++;
                            if (path.endsWith("/supplies")) supplies++;
                        }
                        level.setBlock(target, Blocks.WATER.defaultBlockState(), 18);
                    }
                    test.assertTrue(oil == 1 && air == 1 && tech == 1 && food == 1 && supplies >= 1 && supplies <= 3,
                            "Wrong fixtures " + variant + suffix + rotation);
                }
            }
        }
        System.out.println("WRECK_FIXTURES 6 x 4 passed");
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "submarine_wreck")
    public static void submarineLootRolls(GameTestHelper test) {
        var level = test.getLevel();
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        var fish = TagKey.create(Registries.ITEM, id("fish_food_raw_fish"));
        var rng = RandomSource.create(28461319L);
        for (String role : List.of("food", "supplies", "technology")) {
            var key = id("chests/submarine_wreck/" + role);
            var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(Registries.LOOT_TABLE, key));
            int blueprints = 0, arms = 0, both = 0, catches = 0, rolls = 0;
            for (int i = 0; i < 4096; i++) {
                var loot = table.getRandomItems(params, rng.nextLong());
                rolls += loot.size();
                if (role.equals("technology")) {
                    int bp = 0, arm = 0, steel = 0;
                    for (var stack : loot) {
                        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
                        if (itemId.equals(id("mako_01_blueprint"))) bp += stack.getCount();
                        if (itemId.equals(id("mako_01_standard_arm"))) arm += stack.getCount();
                        if (itemId.equals(id("steel_harpoon"))) steel += stack.getCount();
                    }
                    test.assertTrue(bp <= 1 && arm <= 1 && steel >= 8 && steel <= 24, "Technology rolls");
                    blueprints += bp;
                    arms += arm;
                    both += bp * arm;
                } else {
                    test.assertTrue(loot.size() >= 4 && loot.size() <= 6, "Wrong rolls " + role);
                    if (role.equals("food")) for (var stack : loot) {
                        if (stack.is(Items.BREAD) || stack.is(Items.COOKIE) || stack.is(Items.DRIED_KELP)
                                || stack.is(Items.POTION)) continue;
                        test.assertTrue(stack.is(fish) && stack.getCount() >= 2 && stack.getCount() <= 5, "Invalid catch");
                        catches++;
                    }
                }
            }
            if (role.equals("food")) test.assertTrue(Math.abs(catches / (double) rolls - 0.25) < 0.02, "Fish weight");
            if (role.equals("technology")) test.assertTrue(Math.abs(blueprints / 4096.0 - 0.75) < 0.04
                    && Math.abs(arms / 4096.0 - 0.35) < 0.04 && Math.abs(both / 4096.0 - 0.2625) < 0.04, "Independent pools");
            System.out.println("WRECK_LOOT " + role + " rolls=" + rolls + " fish=" + catches + " bp=" + blueprints
                    + " arm=" + arms + " both=" + both);
        }
        test.succeed();
    }
}
