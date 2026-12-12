package aquaticexpansion.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.server.level.ClientInformation;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.MarineAngelfish;
import aquaticexpansion.entity.fish.SeaBream;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReefFishBucketGameTest {
    @GameTest(template = "sea_urchin_contact")
    public static void unmarkedBucketsRandomizeAndMarkedBucketsPreserveVariants(GameTestHelper test) {
        BlockPos cell = new BlockPos(8, 2, 4);
        test.setBlock(cell, Blocks.WATER);
        BlockPos absoluteCell = test.absolutePos(cell);
        checkBucket(test, absoluteCell, ModItems.MARINE_ANGELFISH_BUCKET.get(), MarineAngelfish.VARIANTS);
        checkBucket(test, absoluteCell, ModItems.SEA_BREAM_BUCKET.get(), SeaBream.VARIANTS);
        checkBucket(test, absoluteCell, ModItems.GROUPER_BUCKET.get(), Grouper.VARIANTS);
        test.succeed();
    }

    private static void checkBucket(GameTestHelper test, BlockPos cell, MobBucketItem bucket, List<String> variants) {
        var level = test.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "bucket_tooltip"), ClientInformation.createDefault());
        ItemStack generic = bucket.getDefaultInstance();
        test.assertTrue(generic.getTooltipLines(Item.TooltipContext.of(level), player, TooltipFlag.Default.NORMAL).size() == 1,
                "An unmarked bucket displays a fixed variant");

        ItemStack tropicalFishBucket = new ItemStack(Items.TROPICAL_FISH_BUCKET);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, tropicalFishBucket, tag -> tag.putInt("BucketVariantTag", 0));
        var vanillaVariantStyle = tropicalFishBucket.getTooltipLines(Item.TooltipContext.of(level), player, TooltipFlag.Default.NORMAL)
                .get(1).getStyle();

        var observed = new HashSet<String>();
        for (int trial = 0; trial < 96 && observed.size() < variants.size(); trial++) {
            var fish = release(test, cell, bucket, generic);
            observed.add(fish.variantId());
            fish.discard();
        }
        test.assertTrue(observed.equals(new HashSet<>(variants)), "Unmarked bucket did not release each variant: " + observed);

        for (String variant : variants) {
            ItemStack marked = bucket.getDefaultInstance();
            CustomData.update(DataComponents.BUCKET_ENTITY_DATA, marked, tag -> tag.putString("Variant", variant));
            CustomData.update(DataComponents.BUCKET_ENTITY_DATA, marked, tag -> tag.putInt("Age", -1200));
            var fish = release(test, cell, bucket, marked);
            test.assertTrue(fish.variantId().equals(variant) && fish.isBaby(),
                    "Bucket did not retain variant or age: " + variant);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(fish.interact(player, InteractionHand.MAIN_HAND).consumesAction() && fish.isRemoved(),
                    "Survival capture failed: " + variant);
            ItemStack recaptured = player.getMainHandItem();
            test.assertTrue(recaptured.is(bucket) && recaptured.has(DataComponents.BUCKET_ENTITY_DATA)
                            && variant.equals(recaptured.get(DataComponents.BUCKET_ENTITY_DATA).copyTag().getString("Variant")),
                    "Survival capture lost the fish variant: " + variant);
            var tooltip = recaptured.getTooltipLines(Item.TooltipContext.of(level), player, TooltipFlag.Default.NORMAL);
            test.assertTrue(tooltip.size() == 2, "Bucket lacks its variant line: " + variant);
            Component line = tooltip.get(1);
            test.assertTrue(line.getContents() instanceof TranslatableContents translation
                            && translation.getKey().equals(bucket.getDescriptionId() + ".variant." + variant)
                            && line.getStyle().equals(vanillaVariantStyle),
                    "Bucket variant line has the wrong translation or style: " + variant);
        }
    }

    private static AbstractBreedableMarineFish release(GameTestHelper test, BlockPos cell, MobBucketItem bucket,
                                                        ItemStack stack) {
        bucket.checkExtraContent(null, test.getLevel(), stack, cell);
        var fish = test.getLevel().getEntitiesOfClass(AbstractBreedableMarineFish.class, new AABB(cell).inflate(0.5));
        test.assertTrue(fish.size() == 1 && fish.get(0).fromBucket(), "Expected exactly one persistent fish");
        return fish.get(0);
    }
}


