package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import aquaticexpansion.gametest.TestSupport;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CombustibleIceOreGameTest {
    @GameTest(template = "sea_platinum_test")
    public static void combustibleIceOreHarvest(GameTestHelper test) {
        var level = test.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        var relative = new BlockPos(2, 2, 2);
        var pos = test.absolutePos(relative);
        var near = new AABB(pos).inflate(1);
        var ice = ModItems.COMBUSTIBLE_ICE.get();
        for (var ore : List.of(ModBlocks.COMBUSTIBLE_ICE_ORE.get(), ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get())) {
            var state = ore.defaultBlockState();
            test.setBlock(relative, ore);
            test.assertTrue(ore.asItem().getDefaultInstance().getMaxStackSize() == 64 && state.getLightEmission() == 0
                    && state.is(BlockTags.NEEDS_IRON_TOOL) && state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                    && ore.getExplosionResistance() == 3.0F
                    && state.getDestroySpeed(level, pos) == (ore == ModBlocks.COMBUSTIBLE_ICE_ORE.get() ? 3.0F : 4.5F),
                    "Unexpected ore properties");
            for (var tool : List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.DIAMOND_SHOVEL)) {
                test.setBlock(relative, ore);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                test.assertTrue(player.gameMode.destroyBlock(pos), "Ore did not break");
                test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, near).isEmpty(), "Invalid tool produced loot");
                test.assertTrue(experience(test, near) == 0, "Invalid tool produced XP");
            }
            test.setBlock(relative, ore);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            test.assertTrue(player.gameMode.destroyBlock(pos), "Iron pickaxe failed");
            var dropped = level.getEntitiesOfClass(ItemEntity.class, near);
            test.assertTrue(dropped.size() == 1 && dropped.get(0).getItem().is(ice)
                    && dropped.get(0).getItem().getCount() == 1, "Expected precisely one combustible ice");
            dropped.forEach(Entity::discard);
            int xp = experience(test, near);
            test.assertTrue(xp >= 1 && xp <= 3, "Expected 1–3 mining XP, observed " + xp);

            var fortune = new ItemStack(Items.IRON_PICKAXE);
            fortune.enchant(TestSupport.enchantment(level, Enchantments.FORTUNE), 3);
            boolean increased = false;
            for (int i = 0; i < 48; i++) {
                var rolls = Block.getDrops(state, level, pos, null, player, fortune);
                test.assertTrue(rolls.size() == 1 && rolls.get(0).is(ice)
                        && rolls.get(0).getCount() >= 1 && rolls.get(0).getCount() <= 4, "Invalid Fortune III result");
                increased |= rolls.get(0).getCount() > 1;
            }
            test.assertTrue(increased, "Fortune III never yielded extra ice");

            var silk = new ItemStack(Items.IRON_PICKAXE);
            silk.enchant(TestSupport.enchantment(level, Enchantments.SILK_TOUCH), 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, silk);
            test.setBlock(relative, ore);
            test.assertTrue(player.gameMode.destroyBlock(pos), "Silk Touch failed");
            dropped = level.getEntitiesOfClass(ItemEntity.class, near);
            test.assertTrue(dropped.size() == 1 && dropped.get(0).getItem().is(ore.asItem())
                    && dropped.get(0).getItem().getCount() == 1, "Silk Touch must drop the matching mineral block");
            dropped.forEach(Entity::discard);
            test.assertTrue(experience(test, near) == 0, "Silk Touch awarded XP");
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test")
    public static void combustibleIceOreCooking(GameTestHelper test) {
        var relative = new BlockPos(2, 2, 2);
        var pos = test.absolutePos(relative);
        var player = FakePlayerFactory.get(test.getLevel(),
                new GameProfile(UUID.randomUUID(), "OreCookingTest"));
        var xpPos = pos.above();
        var xpCenter = Vec3.atCenterOf(xpPos);
        player.setPos(xpCenter.x, xpCenter.y, xpCenter.z);
        for (var ore : List.of(ModBlocks.COMBUSTIBLE_ICE_ORE.get(), ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get())) {
            for (Block machine : List.of(Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER)) {
                test.setBlock(relative, Blocks.AIR);
                test.setBlock(relative, machine);
                var furnace = (AbstractFurnaceBlockEntity) test.getBlockEntity(relative);
                furnace.setItem(0, new ItemStack(ore));
                furnace.setItem(1, new ItemStack(Items.COAL));
                int ticks = machine == Blocks.BLAST_FURNACE ? 100 : 200;
                for (int i = 0; i < ticks; i++) {
                    test.assertTrue(furnace.getItem(2).isEmpty(), "Ore cooked too early");
                    AbstractFurnaceBlockEntity.serverTick(test.getLevel(), pos, test.getBlockState(relative), furnace);
                }
                var result = furnace.getItem(2);
                if (machine == Blocks.SMOKER) {
                    test.assertTrue(result.isEmpty() && furnace.getItem(0).is(ore.asItem()), "Smoker accepted ore");
                } else {
                    test.assertTrue(result.is(ModItems.COMBUSTIBLE_ICE.get()) && result.getCount() == 1
                            && furnace.getItem(0).isEmpty(), "Expected one combustible ice on tick " + ticks);
                    // Same reward path as taking the output. It also clears used recipes
                    // before replacing this furnace with the next fixture.
                    furnace.awardUsedRecipesAndPopExperience(player);
                    int xp = experience(test, new AABB(xpPos).inflate(1));
                    test.assertTrue(xp == 1, "Expected one " + machine + " cooking XP, got " + xp);
                }
                furnace.clearContent();
            }
        }
        test.succeed();
    }

    private static int experience(GameTestHelper test, AABB near) {
        var orbs = test.getLevel().getEntitiesOfClass(ExperienceOrb.class, near);
        int xp = orbs.stream().mapToInt(ExperienceOrb::getValue).sum();
        orbs.forEach(Entity::discard);
        return xp;
    }
}
