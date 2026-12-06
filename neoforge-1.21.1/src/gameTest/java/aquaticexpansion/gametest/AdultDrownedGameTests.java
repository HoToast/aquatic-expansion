package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.monster.AbstractAdultDrowned;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie.ZombieGroupData;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AdultDrownedGameTests {
    @GameTest(template = "sea_platinum_test", batch = "shipwreck_crew")
    public static void sailorAndCaptainRemainAdultAcrossSpawnAndLoad(GameTestHelper test) {
        checkAdultCrew(test, ModEntityTypes.DROWNED_SAILOR.get(), ModItems.DROWNED_SAILOR_SPAWN_EGG.get());
        checkAdultCrew(test, ModEntityTypes.DROWNED_CAPTAIN.get(), ModItems.DROWNED_CAPTAIN_SPAWN_EGG.get());
        test.succeed();
    }

    private static void checkAdultCrew(GameTestHelper test, EntityType<? extends AbstractAdultDrowned> type, SpawnEggItem egg) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(2, 2, 2));
        var difficulty = level.getCurrentDifficultyAt(origin);
        var ordinary = EntityType.DROWNED.create(level);
        ordinary.setBaby(true);
        test.assertTrue(ordinary.isBaby(), "The vanilla drowned must still support babies");
        var babySpeed = ordinary.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().iterator().next();
        var babyGroup = new ZombieGroupData(true, true);
        for (var reason : new MobSpawnType[]{MobSpawnType.STRUCTURE, MobSpawnType.NATURAL, MobSpawnType.SPAWN_EGG,
                MobSpawnType.COMMAND, MobSpawnType.SPAWNER, MobSpawnType.DISPENSER}) {
            var crew = type.create(level);
            crew.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0, 0);
            test.assertTrue(!crew.isBaby(), type + " must be adult before spawn initialization");
            crew.setBaby(true);
            var group = crew.finalizeSpawn(level, difficulty, reason, babyGroup);
            test.assertTrue(group == babyGroup && !crew.isBaby() && !crew.isPassenger(),
                    type + " must remain adult with the vanilla baby group for " + reason);

            var weapon = crew.getMainHandItem().getItem();
            crew.getAttribute(Attributes.MOVEMENT_SPEED).addPermanentModifier(babySpeed);
            var data = crew.saveWithoutId(new CompoundTag());
            data.putBoolean("IsBaby", true);
            var restored = type.create(level);
            restored.load(data);
            var size = restored.getDimensions(Pose.STANDING);
            test.assertTrue(!restored.isBaby() && !restored.saveWithoutId(new CompoundTag()).getBoolean("IsBaby")
                            && size.width() == type.getWidth() && size.height() == type.getHeight()
                            && restored.getAttributeValue(Attributes.MOVEMENT_SPEED)
                            == restored.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)
                            && restored.getMainHandItem().is(weapon),
                    type + " must load command and saved baby NBT as an adult without losing its weapon");
        }

        var stack = egg.getDefaultInstance();
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.ENTITY_DATA,
                stack, data -> data.putBoolean("IsBaby", true));
        var spawned = type.spawn(level, stack, null, origin, MobSpawnType.SPAWN_EGG, false, false);
        test.assertTrue(spawned != null && !spawned.isBaby(), type + " egg must produce one adult, including with custom NBT");
        var baby = egg.spawnOffspringFromSpawnEgg(test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL), spawned, type,
                level, spawned.position(), stack);
        test.assertTrue(baby.isEmpty() && stack.getCount() == 1, type + " adult must not accept an egg to produce a baby");
        spawned.discard();
    }

    @GameTest(template = "sea_platinum_test")
    public static void fishermanRemainsAdultAcrossSpawnAndLoad(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.DROWNED_FISHERMAN.get();
        var origin = test.absolutePos(new BlockPos(2, 2, 2));
        var difficulty = level.getCurrentDifficultyAt(origin);
        var fisherman = type.create(level);
        fisherman.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);

        var babyGroup = new ZombieGroupData(true, true);
        var sharedGroup = fisherman.finalizeSpawn(level, difficulty, MobSpawnType.NATURAL, babyGroup);
        test.assertTrue(!fisherman.isBaby() && !fisherman.isPassenger() && sharedGroup == babyGroup,
                "Fisherman must remain adult and preserve the original group data for ordinary drowned");

        var ordinary = EntityType.DROWNED.create(level);
        ordinary.setBaby(true);
        test.assertTrue(ordinary.isBaby(), "Vanilla drowned should still support babies");
        var babySpeed = ordinary.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().iterator().next();
        var originalItem = fisherman.getMainHandItem().getItem();
        fisherman.getAttribute(Attributes.MOVEMENT_SPEED).addPermanentModifier(babySpeed);
        var legacyData = fisherman.saveWithoutId(new CompoundTag());
        legacyData.putBoolean("IsBaby", true);

        // The summon command's custom entity data uses this same load path.
        var restored = type.create(level);
        restored.load(legacyData);
        var size = restored.getDimensions(Pose.STANDING);
        test.assertTrue(!restored.isBaby() && size.width() == type.getWidth() && size.height() == type.getHeight()
                        && restored.getAttributeValue(Attributes.MOVEMENT_SPEED)
                        == restored.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)
                        && restored.getMainHandItem().is(originalItem)
                        && !restored.saveWithoutId(new CompoundTag()).getBoolean("IsBaby"),
                "Loading a legacy baby must restore adult size and speed, keeping its weapon");

        var egg = ModItems.DROWNED_FISHERMAN_SPAWN_EGG.get();
        var stack = egg.getDefaultInstance();
        var offspring = egg.spawnOffspringFromSpawnEgg(test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL), restored, type,
                level, restored.position(), stack);
        test.assertTrue(offspring.isEmpty() && stack.getCount() == 1,
                "Using an egg on a fisherman must neither create a baby nor consume the egg");
        test.succeed();
    }
}
