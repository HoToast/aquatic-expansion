package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.TropicalFish;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FishDimensionsGameTest {
    @GameTest(template = "sea_urchin_contact")
    public static void tropicalFishBoundsScaleOnceForEveryPattern(GameTestHelper test) {
        TropicalFish fish = test.spawn(EntityType.TROPICAL_FISH, 8.5F, 2, 4.5F);
        checkBounds(test, fish, 0.85F);
        for (TropicalFish.Pattern pattern : TropicalFish.Pattern.values()) {
            fish.setVariant(pattern);
            fish.refreshDimensions();
            checkBounds(test, fish, 0.85F);
        }
        test.succeed();
    }

    @GameTest(template = "sea_urchin_contact")
    public static void otherFishKeepTheirCollisionSizes(GameTestHelper test) {
        for (EntityType<?> type : List.of(EntityType.COD, ModEntityTypes.MARINE_ANGELFISH.get(),
                ModEntityTypes.GROUPER.get(), ModEntityTypes.LIONFISH.get(),
                ModEntityTypes.BLACKTIP_REEF_SHARK.get(), ModEntityTypes.MACKEREL.get())) {
            Entity fish = test.spawn(type, 8.5F, 2, 4.5F);
            checkBounds(test, fish, 1.0F);
            if (fish instanceof AbstractBreedableMarineFish youngFish) {
                youngFish.setBaby(true);
                checkBounds(test, fish, 0.5F);
            }
            fish.discard();
        }
        test.succeed();
    }

    @GameTest(template = "sea_urchin_contact")
    public static void cuttlefishResizeAndLegacyHealth(GameTestHelper test) {
        var type = ModEntityTypes.CUTTLEFISH.get();
        var adult = test.spawn(type, 5.5F, 3, 4.5F);
        test.assertTrue(adult.getHealth() == 8 && adult.getMaxHealth() == 8, "New cuttlefish did not start at 8 HP");
        checkCuttlefishSize(test, adult, 0.78125, 0.3125);

        adult.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10);
        adult.setHealth(9);
        var olderSave = adult.saveWithoutId(new CompoundTag());
        var restored = type.create(test.getLevel());
        restored.load(olderSave);
        test.assertTrue(restored.getHealth() == 8 && restored.getMaxHealth() == 8, "Legacy health was not capped");
        olderSave.putFloat("Health", 4);
        restored.load(olderSave);
        test.assertTrue(restored.getHealth() == 4, "Loading healed an injured cuttlefish");
        olderSave.putFloat("Health", 0);
        restored.load(olderSave);
        test.assertTrue(restored.getHealth() == 0, "Loading revived a dead cuttlefish");

        var bucketTag = new CompoundTag();
        bucketTag.putFloat("Health", 9);
        bucketTag.putInt("Age", -1200);
        var released = type.create(test.getLevel());
        released.loadFromBucketTag(bucketTag);
        test.assertTrue(released.getHealth() == 8 && released.isBaby(), "Legacy bucket lost age or bypassed 8 HP");
        checkCuttlefishSize(test, released, 0.390625, 0.15625);
        test.succeed();
    }

    private static void checkCuttlefishSize(GameTestHelper test, Cuttlefish fish, double width, double height) {
        var box = fish.getBoundingBox();
        test.assertTrue(Math.abs(box.getXsize() - width) < 0.0001 && Math.abs(box.getZsize() - width) < 0.0001
                        && Math.abs(box.getYsize() - height) < 0.0001,
                "Unexpected adult or juvenile cuttlefish dimensions: " + box);
    }

    private static void checkBounds(GameTestHelper test, Entity entity, float scale) {
        var box = entity.getBoundingBox();
        double width = entity.getType().getWidth() * scale;
        double height = entity.getType().getHeight() * scale;
        test.assertTrue(Math.abs(box.getXsize() - width) < 0.0001
                        && Math.abs(box.getZsize() - width) < 0.0001
                        && Math.abs(box.getYsize() - height) < 0.0001,
                "Unexpected collision box for " + EntityType.getKey(entity.getType()) + ": " + box);
    }
}
