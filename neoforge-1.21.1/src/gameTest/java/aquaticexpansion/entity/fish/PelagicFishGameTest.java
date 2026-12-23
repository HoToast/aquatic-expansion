package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PelagicFishGameTest {
    private static final String TANK = "sea_urchin_contact";

    @GameTest(template = TANK, timeoutTicks = 30)
    public static void sailfishRamSweepsOnlyItsNoseAndResetsOnSeparation(GameTestHelper test) {
        fillTank(test);
        var sailfish = test.spawnWithNoFreeWill(ModEntityTypes.SAILFISH.get(), 5.5F, 3, 2.0F);
        sailfish.setNoGravity(true);
        sailfish.setYRot(0.0F);
        Vec3 start = sailfish.position();
        var ram = new SailfishRam(sailfish);
        var tail = target(test, 5.5F, 1.55F);
        var ahead = target(test, 5.5F, 4.0F);
        Vec3 aheadStart = ahead.position();
        var level = test.getLevel();

        test.runAtTickTime(2, () -> {
            Difficulty difficulty = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                test.assertTrue(sailfish.isInWater(), "Sailfish test must operate underwater");
                health(test, tail, 32, "The rear-contact fixture took environmental damage");
                move(ram, sailfish, start, 0.29);
                health(test, ahead, 32, "A sub-threshold contact hit the target");
                move(ram, sailfish, start, 3.0);
                health(test, ahead, 26, "Swept nose missed a target crossed between tick endpoints");
                health(test, tail, 32, "Tail contact caused ram damage");
                var source = ahead.getLastDamageSource();
                var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                test.assertTrue(source != null && source.getDirectEntity() == sailfish
                        && source.getLocalizedDeathMessage(player).equals(Component.translatable(
                                "death.attack.sailfish_ram.player_victim", player.getDisplayName())),
                        "Ram must retain the sailfish and use only the player's display name");
                test.assertTrue(source.getLocalizedDeathMessage(ahead).getContents() instanceof TranslatableContents text
                        && text.getKey().equals("death.attack.sailfish_ram"), "Non-player ram message changed");
            } finally {
                level.getServer().setDifficulty(difficulty, true);
            }
        });
        test.runAtTickTime(3, () -> {
            Difficulty difficulty = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                ahead.setPos(aheadStart);
                ahead.setDeltaMovement(Vec3.ZERO);
                ahead.invulnerableTime = 0;
                move(ram, sailfish, start.add(0.0, 0.0, 2.0), 0.3);
                health(test, ahead, 26, "Continuous body contact caused repeat damage");
                move(ram, sailfish, start, 0);
                move(ram, sailfish, start, 0.30);
                health(test, ahead, 20, "Separated target was not hit again at the threshold");
            } finally {
                level.getServer().setDifficulty(difficulty, true);
            }
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 30)
    public static void sailfishBiteAndRamCannotHitTheSameTargetInOneTick(GameTestHelper test) {
        fillTank(test);
        var fish = test.spawn(ModEntityTypes.SAILFISH.get(), 5.5F, 3, 2.0F);
        fish.goalSelector.removeAllGoals(goal -> true);
        fish.setNoGravity(true);
        var ahead = target(test, 5.5F, 4.0F);
        var level = test.getLevel();
        test.runAtTickTime(2, () -> {
            Difficulty difficulty = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                fish.setYRot(0.0F);
                test.assertTrue(fish.tryBite(ahead), "Sailfish bite was rejected");
                health(test, ahead, 28, "Sailfish bite did not do 4 HP");
                var bite = ahead.getLastDamageSource();
                test.assertTrue(bite != null && bite.getLocalizedDeathMessage(test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL))
                        .getContents() instanceof TranslatableContents text
                        && !text.getKey().startsWith("death.attack.sailfish_ram"), "Bite used the nose collision message");
                ahead.invulnerableTime = 0;
                fish.setDeltaMovement(0, 0, 0.30);
                fish.travel(Vec3.ZERO);
                health(test, ahead, 28, "Travel also applied a ram in the bite tick");
                test.assertTrue(!fish.tryBite(ahead), "A second bite bypassed the cooldown");
            } finally {
                level.getServer().setDifficulty(difficulty, true);
            }
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 1460)
    public static void sailfishStartsKillCooldownOnlyAfterLethalHuntDamage(GameTestHelper test) {
        fillTank(test);
        var level = test.getLevel();
        var fish = test.spawn(ModEntityTypes.SAILFISH.get(), 5.5F, 3, 2.0F);
        fish.setNoAi(true);
        fish.setNoGravity(true);
        var prey = test.spawnWithNoFreeWill(EntityType.COD, 5.5F, 3, 3.5F);
        prey.setNoGravity(true);
        prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(8);
        prey.setHealth(8);
        var nextPrey = EntityType.COD.create(level);
        nextPrey.setNoAi(true);
        nextPrey.setNoGravity(true);
        nextPrey.setPersistenceRequired();
        var ram = new SailfishRam(fish);
        var hunt = fish.goalSelector.getAvailableGoals().stream()
                .filter(goal -> goal.getPriority() == 1).findFirst().orElseThrow().getGoal();
        var flee = fish.goalSelector.getAvailableGoals().stream()
                .filter(goal -> goal.getPriority() == 0).findFirst().orElseThrow().getGoal();

        test.runAtTickTime(2, () -> test.assertTrue(!hunt.canUse(), "The first search should be delayed"));
        test.runAtTickTime(242, () -> {
            prey.setPos(fish.position().add(0, 0, 1.4));
            prey.setDeltaMovement(Vec3.ZERO);
            fish.getRandom().setSeed(4096);
            test.assertTrue(hunt.canUse(), "Sailfish should acquire the cod on a successful search roll");
            hunt.start();
            test.assertTrue(fish.getTarget() == prey, "The cod fixture should be the selected prey");
            hunt.tick();
            health(test, prey, 4, "Expected a nonlethal bite against the current prey");
            test.assertTrue(hunt.canContinueToUse() && fish.isSailFolding(),
                    "A nonlethal hit should leave the hunt active");
        });
        test.runAtTickTime(243, () -> {
            var previous = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                Vec3 start = fish.position();
                prey.setPos(start.add(0, 0, 1.5));
                prey.invulnerableTime = 0;
                move(ram, fish, start, 0.6);
                test.assertTrue(prey.isDeadOrDying() && !hunt.canContinueToUse(),
                        "A lethal ram against the current prey should finish the hunt");
            } finally {
                level.getServer().setDifficulty(previous, true);
            }
        });
        test.runAtTickTime(244, () -> {
            fish.getRandom().setSeed(163); // The normal retry roll would select the maximum of 1200.
            hunt.stop();
            test.assertTrue(fish.getTarget() == null && fish.motion() == Sailfish.Motion.SWIM && !fish.isSailFolding(),
                    "Sailfish should release the prey and cruise with the sail open");
            nextPrey.setPos(fish.position().add(1.5, 0, 0));
            level.addFreshEntity(nextPrey);
        });
        test.runAtTickTime(273, () -> {
            test.assertTrue(fish.hurt(level.damageSources().generic(), 1) && flee.canUse() && !hunt.canUse(),
                    "A triggered escape should remain available during the hunt cooldown");
            flee.start();
            test.assertTrue(fish.motion() == Sailfish.Motion.FLEE && fish.isSailFolding(),
                    "The fleeing sailfish should still fold its sail");
            flee.stop();
        });
        test.runAtTickTime(1442, () -> {
            fish.getRandom().setSeed(4096);
            test.assertTrue(!hunt.canUse() && fish.getTarget() == null, "No search should run before 1200 ticks");
        });
        test.runAtTickTime(1443, () -> {
            nextPrey.setPos(fish.position().add(1.4, 0, 0));
            fish.getRandom().setSeed(4096);
            test.assertTrue(hunt.canUse(), "Search should resume 1200 ticks from the kill, even after an escape");
            hunt.start();
            test.assertTrue(fish.getTarget() == nextPrey, "Sailfish should select the new eligible prey");
            hunt.stop();
            fish.discard();
            prey.discard();
            nextPrey.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, timeoutTicks = 140)
    public static void tunaInjuryAlertsOnlyItsOwnSchoolForOneHundredTicks(GameTestHelper test) {
        fillTank(test);
        // A breaching fish suspends its water-only flee goal even with an active school alarm.
        for (var roof : BlockPos.betweenClosed(0, 7, 0, 12, 7, 8)) {
            test.setBlock(roof, Blocks.GLASS);
        }
        var level = test.getLevel();
        var type = ModEntityTypes.SKIPJACK_TUNA.get();
        var leader = test.spawn(type, 5.5F, 3, 3.0F);
        var member = test.spawn(type, 7.5F, 3, 3.0F);
        var outsider = test.spawn(type, 8.5F, 3, 5.0F);
        var school = leader.finalizeSpawn(level, level.getCurrentDifficultyAt(leader.blockPosition()),
                MobSpawnType.NATURAL, null);
        member.finalizeSpawn(level, level.getCurrentDifficultyAt(member.blockPosition()),
                MobSpawnType.NATURAL, school);
        test.assertTrue(leader.schoolId().equals(member.schoolId()) && !leader.schoolId().equals(outsider.schoolId())
                && leader.getMaxSpawnClusterSize() == 6, "Incorrect school identity or size limit");
        test.runAtTickTime(4, () -> test.assertTrue(leader.hurt(level.damageSources().generic(), 1.0F),
                "Tuna did not take the test hit"));
        test.runAtTickTime(50, () -> {
            test.assertTrue(leader.isInWater() && member.isInWater() && outsider.isInWater(),
                    "All three skipjack must be submerged when checking flight");
            test.assertTrue(leader.isFleeing() && member.isFleeing() && !outsider.isFleeing(),
                    "Only the injured fish's own school should flee");
        });
        test.runAtTickTime(103, () -> {
            var alarms = SchoolThreats.get(level);
            long now = level.getGameTime();
            test.assertTrue(alarms.activeThreat(member.schoolId(), now) != null
                            && alarms.activeThreat(outsider.schoolId(), now) == null,
                    "Only the injured school should still be alerted after 99 ticks");
        });
        test.runAtTickTime(104, () -> test.assertTrue(
                SchoolThreats.get(level).activeThreat(member.schoolId(), level.getGameTime()) == null,
                "The school alarm must expire exactly 100 ticks after injury"));
        test.runAtTickTime(112, () -> {
            test.assertTrue(!leader.isFleeing() && !member.isFleeing() && !outsider.isFleeing(),
                    "The original alarm was rearmed or failed to expire");
            test.succeed();
        });
    }

    @GameTest(template = TANK)
    public static void pelagicAttributesFoodCookingAndSwiftnessRecipes(GameTestHelper test) {
        var level = test.getLevel();
        var tuna = ModEntityTypes.SKIPJACK_TUNA.get().create(level);
        var sailfish = ModEntityTypes.SAILFISH.get().create(level);
        test.assertTrue(tuna.getType().getCategory() == MobCategory.WATER_AMBIENT && tuna.getMaxHealth() == 8
                        && tuna.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.80
                        && tuna.getBucketItemStack().is(ModItems.SKIPJACK_TUNA_BUCKET.get()), "Bad tuna stats or bucket");
        test.assertTrue(sailfish.getType().getCategory() == MobCategory.WATER_AMBIENT && sailfish.getMaxHealth() == 20
                        && sailfish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 1.05, "Bad sailfish stats");
        test.assertTrue(!AbstractSharkEntity.class.isInstance(sailfish),
                "Sailfish should remain outside the shark hierarchy");
        checkFood(test, ModItems.RAW_SKIPJACK_TUNA.get(), 3, 0.1F);
        checkFood(test, ModItems.COOKED_SKIPJACK_TUNA.get(), 8, 0.8F);
        checkFood(test, ModItems.SAILFISH_FILLET.get(), 3, 0.1F);
        checkFood(test, ModItems.COOKED_SAILFISH_FILLET.get(), 8, 0.8F);
        var recipes = level.getRecipeManager();
        for (var cooked : List.of(ModItems.COOKED_SKIPJACK_TUNA, ModItems.COOKED_SAILFISH_FILLET)) {
            for (String method : List.of("smelting", "smoking", "campfire")) {
                var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID,
                        cooked.getId().getPath() + "_from_" + method);
                var recipe = recipes.byKey(id).map(holder -> holder.value()).orElse(null);
                test.assertTrue(recipe instanceof AbstractCookingRecipe cooking
                        && cooking.getResultItem(level.registryAccess()).is(cooked.get()), "Missing cooking recipe " + id);
            }
        }
        var potion = ModPotions.SWIFTNESS_III.get();
        var effect = potion.getEffects().get(0);
        test.assertTrue(effect.getEffect() == MobEffects.MOVEMENT_SPEED && effect.getAmplifier() == 2
                && effect.getDuration() == 1800, "Bad Swiftness III effect");
        for (Item form : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
            var base = PotionContents.createItemStack(form, Potions.SWIFTNESS);
            var brewed = test.getLevel().potionBrewing().mix(new ItemStack(ModItems.SAILFISH_FIN.get()), base);
            test.assertTrue(brewed.is(form) && aquaticexpansion.gametest.TestSupport.potionContents(brewed).potion().orElseThrow().value() == potion, "Missing brew for " + form);
            var brewing = test.getLevel().potionBrewing();
            test.assertTrue(!brewing.hasMix(brewed, new ItemStack(Items.REDSTONE))
                    && !brewing.hasMix(brewed, new ItemStack(Items.GLOWSTONE_DUST)), "Swiftness III should have no follow-up upgrade");
        }
        test.succeed();
    }

    private static void checkFood(GameTestHelper test, Item item, int nutrition, float saturation) {
        var properties = new ItemStack(item).get(DataComponents.FOOD);
        test.assertTrue(properties.nutrition() == nutrition && Math.abs(properties.saturation() - 2 * nutrition * saturation) < 0.0001F,
                "Wrong food stats for " + item);
    }

    private static LivingEntity target(GameTestHelper test, float x, float z) {
        var pig = test.spawnWithNoFreeWill(EntityType.PIG, x, 3, z);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(32);
        pig.setHealth(32);
        return pig;
    }

    private static void health(GameTestHelper test, LivingEntity entity, float expected, String message) {
        test.assertTrue(entity.getHealth() == expected, message + " (health " + entity.getHealth() + ")");
    }

    private static void move(SailfishRam ram, Sailfish sailfish, Vec3 from, double distance) {
        sailfish.setYRot(0.0F);
        sailfish.setPos(from.add(0.0, 0.0, distance));
        ram.afterTravel(from);
    }

    private static void fillTank(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(12, 6, 8))) {
            boolean wall = pos.getY() == 1 || pos.getX() == 0 || pos.getX() == 12 || pos.getZ() == 0 || pos.getZ() == 8;
            test.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
    }
}
