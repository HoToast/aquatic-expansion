package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AtlantisGuardGameTests {
    @GameTest(template = "predator_waterway", batch = "atlantis_skeleton_guards")
    public static void atlantisGuardsUseScaleAndPersistInLitWater(GameTestHelper test) {
        var random = RandomSource.create(5);
        String[] scales = {"SMALL", "MEDIUM", "LARGE", "EXTRA_LARGE"};
        int[][] limits = {{0, 1, 1, 2}, {1, 2, 2, 3}, {2, 4, 3, 5}, {4, 6, 5, 8}};
        for (int i = 0; i < scales.length; i++) {
            for (int roll = 0; roll < 100; roll++) {
                var counts = AtlantisGuards.rollCounts(scales[i], random);
                var cap = limits[i];
                test.assertTrue(counts.drowned() >= cap[0] && counts.drowned() <= cap[1]
                                && counts.skeletonFish() >= cap[2] && counts.skeletonFish() <= cap[3],
                        "Wrong guard count for " + scales[i]);
            }
        }

        var level = test.getLevel();
        var center = test.absolutePos(new BlockPos(3, 2, 4));
        var chunk = new ChunkPos(center);
        var templateManager = level.getStructureManager();
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "atlantis/infrastructure/plazas/square");
        var size = new BlockPos(templateManager.get(id).orElseThrow().getSize());
        var module = new AtlantisCatalog.Module(id, AtlantisCatalog.Category.INFRASTRUCTURE, 0, size, 0, List.of());
        var origin = new BlockPos(chunk.getMiddleBlockX() - size.getX() / 2, center.getY(), chunk.getMiddleBlockZ() - size.getZ() / 2);
        var lot = module.at(origin, Rotation.NONE);
        var plan = new AtlantisPlanner.Plan(AtlantisPlanner.Scale.MEDIUM, 16, 16, List.of(lot));
        var piece = new AtlantisPiece(templateManager, lot, plan, AtlantisCatalog.current().loot, 195);
        var clip = new BoundingBox(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
        var room = new AABB(clip.minX(), origin.getY() + 1, clip.minZ(), clip.maxX() + 1, origin.getY() + 6, clip.maxZ() + 1);
        for (var pos : BlockPos.betweenClosed(clip.minX(), origin.getY() + 1, clip.minZ(),
                clip.maxX(), origin.getY() + 6, clip.maxZ())) {
            level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        }
        for (var pos : BlockPos.betweenClosed(clip.minX(), origin.getY(), clip.minZ(), clip.maxX(), origin.getY(), clip.maxZ())) {
            level.setBlockAndUpdate(pos, Blocks.GLOWSTONE.defaultBlockState());
        }
        test.runAfterDelay(8, () -> {
            AtlantisGuards.place(level, clip, chunk, new PiecesContainer(List.of(piece)), 195);
            var guards = level.getEntitiesOfClass(Mob.class, room, mob -> mob.getType() == ModEntityTypes.SKELETON_FISH.get()
                    || mob.getType() == EntityType.DROWNED);
            long fish = guards.stream().filter(mob -> mob.getType() == ModEntityTypes.SKELETON_FISH.get()).count();
            long drowned = guards.size() - fish;
            test.assertTrue(fish >= 2 && fish <= 3 && drowned >= 1 && drowned <= 2, "Medium ruin must create both types in water");
            for (var guard : guards) {
                var saved = guard.saveWithoutId(new CompoundTag());
                test.assertTrue(guard.isPersistenceRequired() && saved.getBoolean("PersistenceRequired"), "A guardian must persist");
                guard.discard();
            }
            test.succeed();
        });
    }
}
