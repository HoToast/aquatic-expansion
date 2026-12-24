package aquaticexpansion.entity.fish;

import net.minecraft.world.entity.SpawnPlacements;

import net.minecraft.core.component.DataComponents;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PredatorBalanceGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK)
    public static void tigerSharkBitesUseDifficultyDamageAndRespectArmor(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.TIGER_SHARK.get();
        var normal = type.create(level);
        var legacy = type.create(level);
        legacy.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(9.0);
        var saved = legacy.saveWithoutId(new CompoundTag());
        saved.putBoolean("Curious", true);
        var curious = type.create(level);
        curious.load(saved);
        test.assertTrue(!normal.isCurious() && curious.isCurious()
                        && curious.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) == 12.0,
                "Loading a legacy tiger shark must update the old base damage and retain its personality");

        var previous = level.getDifficulty();
        try {
            int damage = 9;
            for (var difficulty : List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD)) {
                level.getServer().setDifficulty(difficulty, true);
                for (var shark : List.of(normal, curious)) {
                    var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                    test.assertTrue(shark.doHurtTarget(player) && player.getHealth() == 20 - damage,
                            "Incorrect tiger shark bite damage at " + difficulty);
                }
                damage += 3;
            }
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            var armored = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            armored.getAttribute(Attributes.ARMOR).setBaseValue(20.0);
            test.assertTrue(normal.doHurtTarget(armored) && armored.getHealth() > 8 && armored.getHealth() < 20,
                    "Armor must still reduce tiger shark bite damage");
            var boat = EntityType.BOAT.create(level);
            test.assertTrue(curious.doHurtTarget(boat) && boat.getDamage() == 30.0F,
                    "Boat damage must retain its separate value");
        } finally {
            level.getServer().setDifficulty(previous, true);
        }
        test.succeed();
    }

    @GameTest(template = TANK, timeoutTicks = 340)
    public static void grouperInkInterruptsOnlyTheCuttlefishItWasHunting(GameTestHelper test) {
        fillWaterway(test);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 8, 1), new BlockPos(27, 11, 7))) {
            test.setBlock(pos, Blocks.WATER);
        }
        var grouper = still(test.spawn(ModEntityTypes.GROUPER.get(), 2.5F, 9, 4.5F));
        var cuttlefish = still(test.spawn(ModEntityTypes.CUTTLEFISH.get(), 13.5F, 9, 4.5F));
        long[] until = {0L};
        Goal hunt = goal(grouper, 2);
        var data = new CompoundTag();
        grouper.addAdditionalSaveData(data);
        data.putLong("NextHuntAt", 1L);
        grouper.readAdditionalSaveData(data);
        test.runAtTickTime(3, () -> {
            test.assertTrue(hunt.canUse(), "Grouper did not detect a cuttlefish at eleven blocks");
            hunt.start();
            float health = cuttlefish.getHealth();
            hunt.tick();
            test.assertTrue(!grouper.getNavigation().isDone(), "Hunt did not pursue prey through the open water column");
            test.assertTrue(grouper.motion() == AbstractBreedableMarineFish.Motion.AMBUSH && cuttlefish.getHealth() == health,
                    "Detection distance also extended the strike");
            cuttlefish.setPos(grouper.getX() + 1.4, grouper.getY(), grouper.getZ());
            hunt.tick();
            test.assertTrue(grouper.motion() == AbstractBreedableMarineFish.Motion.STRIKE,
                    "Grouper should still use its close-range strike");
            test.assertTrue(cuttlefish.hurt(test.getLevel().damageSources().mobAttack(grouper), 1), "Fixture hit was rejected");
        });
        test.runAtTickTime(6, () -> {
            test.assertTrue(!hunt.canContinueToUse() && grouper.motion() == AbstractBreedableMarineFish.Motion.SWIM
                            && grouper.getNavigation().isDone() && read(hunt, "prey") == null,
                    "Ink should immediately stop the strike and clear the current prey");
            var blindness = grouper.getEffect(MobEffects.BLINDNESS);
            test.assertTrue(blindness != null && blindness.getAmplifier() == 0 && blindness.getDuration() >= 195
                            && blindness.getDuration() <= 200, "Ink did not apply ten seconds of Blindness I");
            hunt.stop();

            var saved = grouper.saveWithoutId(new CompoundTag());
            var entries = saved.getList("CuttlefishInkAvoidance", Tag.TAG_COMPOUND);
            test.assertTrue(entries.size() == 1 && entries.getCompound(0).getUUID("Source").equals(cuttlefish.getUUID()),
                    "The avoidance should apply to the ink source only");
            until[0] = entries.getCompound(0).getLong("Until");
            test.assertTrue(until[0] - test.getLevel().getGameTime() >= 295
                            && until[0] - test.getLevel().getGameTime() <= 300, "Wrong ink avoidance duration");
            var bucket = grouper.getBucketItemStack();
            grouper.saveToBucketTag(bucket);
            test.assertTrue(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag().getList("CuttlefishInkAvoidance", Tag.TAG_COMPOUND).equals(entries),
                    "Bucket lost the target-specific timer");
            var restored = ModEntityTypes.GROUPER.get().create(test.getLevel());
            restored.load(saved);
            test.assertTrue(!eligiblePrey(restored, cuttlefish), "World save lost the ink source exclusion");
            restored.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            test.assertTrue(!eligiblePrey(restored, cuttlefish), "Bucket load lost the ink source exclusion");
        });
        test.runAtTickTime(33, () -> {
            var mackerel = still(test.spawn(ModEntityTypes.MACKEREL.get(), 3.2F, 9, 4.5F));
            test.runAtTickTime(36, () -> verifyDifferentPreyDuringInk(test, grouper, cuttlefish, mackerel, hunt));
        });
        test.runAtTickTime(300, () -> test.assertTrue(test.getLevel().getGameTime() < until[0]
                        && !eligiblePrey(grouper, cuttlefish), "The same cuttlefish became eligible early"));
        test.runAtTickTime(307, () -> {
            test.assertTrue(test.getLevel().getGameTime() >= until[0] && eligiblePrey(grouper, cuttlefish),
                    "The same cuttlefish should become eligible after 300 ticks");
            test.succeed();
        });
    }

    private static void verifyDifferentPreyDuringInk(GameTestHelper test, Grouper grouper, Cuttlefish cuttlefish,
                                                     Mackerel mackerel, Goal hunt) {
        test.assertTrue(!eligiblePrey(grouper, cuttlefish), "The source was permitted before the lockout expired");
        test.assertTrue(hunt.canUse(), "Ink from one cuttlefish blocked a different eligible prey");
        hunt.start();
        hunt.tick();
        test.assertTrue(!mackerel.isAlive() && mackerel.getMaxHealth() == 3, "Grouper failed to deal its three-point strike");
        hunt.stop();
        var saved = grouper.saveWithoutId(new CompoundTag());
        long cooldown = saved.getLong("NextHuntAt") - test.getLevel().getGameTime();
        test.assertTrue(cooldown == 1200 && !hunt.canUse(), "Expected 1200 ticks after a kill, got " + cooldown);
        var bucket = grouper.getBucketItemStack();
        grouper.saveToBucketTag(bucket);
        var released = ModEntityTypes.GROUPER.get().create(test.getLevel());
        released.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
        long remaining = released.saveWithoutId(new CompoundTag()).getLong("NextHuntAt") - test.getLevel().getGameTime();
        test.assertTrue(remaining == 1200, "Bucket truncated the kill cooldown to " + remaining);
    }

    @GameTest(template = TANK)
    public static void grouperUsesOpenWaterPlacementAndRetainsItsPrey(GameTestHelper test) {
        fillWaterway(test);
        var grouper = still(test.spawn(ModEntityTypes.GROUPER.get(), 2.5F, 2, 4.5F));
        var cod = still(test.spawn(EntityType.COD, 14.5F, 2, 4.5F));
        var tropical = still(test.spawn(EntityType.TROPICAL_FISH, 8.5F, 2, 4.5F));
        var excluded = still(test.spawn(ModEntityTypes.MARINE_ANGELFISH.get(), 4.5F, 2, 4.5F));
        var bream = still(test.spawn(ModEntityTypes.SEA_BREAM.get(), 5.5F, 2, 4.5F));
        var level = test.getLevel();
        var type = ModEntityTypes.GROUPER.get();
        int seaLevel = level.getSeaLevel();
        var openWater = test.absolutePos(new BlockPos(5, 2, 4)).atY(seaLevel - 23);
        for (int dy = -10; dy <= 22; dy++) {
            level.setBlockAndUpdate(openWater.above(dy), Blocks.WATER.defaultBlockState());
        }
        test.assertTrue(type.getCategory() == MobCategory.WATER_AMBIENT
                        && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, openWater, level.random)
                        && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, openWater.above(18), level.random),
                "Expected open water to be eligible both below and within the vanilla surface-fish band");
        level.setBlockAndUpdate(openWater.above(), Blocks.STONE.defaultBlockState());
        test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, openWater, level.random),
                "Grouper accepted a site with no water above");
        level.setBlockAndUpdate(openWater.above(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(openWater.below(), Blocks.STONE.defaultBlockState());
        test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, openWater, level.random),
                "Grouper accepted a site with no water below");
        test.runAtTickTime(4, () -> {
            test.assertTrue(eligiblePrey(grouper, cod) && eligiblePrey(grouper, tropical)
                            && !eligiblePrey(grouper, excluded), "Unexpected prey on the original diet or outside it");
            test.assertTrue(bream.isInWater() && !eligiblePrey(grouper, bream),
                    "Grouper must ignore nearby sea bream in water");
            cod.setPos(cod.getX() + 1, cod.getY(), cod.getZ());
            test.assertTrue(!eligiblePrey(grouper, cod), "Prey beyond twelve blocks was accepted");
            test.succeed();
        });
    }

    @GameTest(template = TANK)
    public static void blacktipAndTigerAcquirePreyAndProbesAtTwentyFourBlocks(GameTestHelper test) {
        fillWaterway(test);
        var blacktip = still(test.spawn(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 2.5F, 4, 4.5F));
        var target = still(test.spawn(EntityType.COD, 27.5F, 4, 4.5F));
        test.runAtTickTime(4, () -> {
            checkLegacyNavigationRange(test, blacktip, 24, 26);
            checkSharkRange(test, blacktip, target, goal(blacktip, 1));
            blacktip.discard();
        });
        test.runAtTickTime(5, () -> {
            target.discard();
            var tiger = still(test.spawn(ModEntityTypes.TIGER_SHARK.get(), 2.5F, 4, 4.5F));
            var bluefin = still(test.spawn(ModEntityTypes.TUNA.get(), 27.5F, 4, 4.5F));
            test.runAtTickTime(8, () -> {
                checkLegacyNavigationRange(test, tiger, 24, 26);
                checkSharkRange(test, tiger, bluefin, goal(tiger, 2));
                checkTigerProbe(test, tiger, bluefin);
            });
        });
    }

    private static void checkSharkRange(GameTestHelper test, AbstractSharkEntity shark, LivingEntity target, Goal hunt) {
        target.setPos(shark.getX() + 25.0, shark.getY(), shark.getZ());
        ready(shark, hunt, "nextSearchTick");
        test.assertTrue(!hunt.canUse(), "Shark accepted a target beyond 24 blocks");
        target.setPos(shark.getX() + 24.0, shark.getY(), shark.getZ());
        ready(shark, hunt, "nextSearchTick");
        test.assertTrue(hunt.canUse(), "Shark did not acquire an unobstructed target at 24 blocks" + pathDetails(shark, target));
        hunt.start();
        test.assertTrue(shark.getTarget() == target, "Shark did not lock the in-range prey");
        hunt.stop();
    }

    private static void checkTigerProbe(GameTestHelper test, TigerShark tiger, LivingEntity target) {
        Goal tigerProbe = goal(tiger, 1);
        var animal = still(test.spawn(EntityType.DROWNED, 26.5F, 4, 4.5F));
        target.discard();
        var tag = tiger.saveWithoutId(new CompoundTag());
        tag.putBoolean("Curious", false);
        tag.putLong("NextProbeAt", 1L);
        tiger.readAdditionalSaveData(tag);
        tiger.getRandom().setSeed(4096);
        test.assertTrue(!tigerProbe.canUse(), "A normal tiger shark started a probe");
        test.runAtTickTime(11, () -> {
            tag.putBoolean("Curious", true);
            tiger.readAdditionalSaveData(tag);
            tiger.getRandom().setSeed(4096);
            test.assertTrue(tigerProbe.canUse(), "A curious tiger shark did not detect a distant water target" + pathDetails(tiger, animal));
            tigerProbe.start();
            test.assertTrue(read(tigerProbe, "attackTarget") == animal && tigerProbe.canContinueToUse(),
                    "A curious tiger shark acquired the wrong target");
            tigerProbe.stop();
            animal.discard();
            tiger.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK)
    public static void curiousTigerSharkSearchesPastBlockedCandidates(GameTestHelper test) {
        fillWaterway(test);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 8, 0), new BlockPos(38, 8, 8))) {
            test.setBlock(pos, Blocks.STONE);
        }
        // The water-filled slit gives line of sight but is too narrow for a tiger shark.
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(1, 2, 4), new BlockPos(37, 7, 4))) {
            test.setBlock(pos, Blocks.STONE);
        }
        test.setBlock(new BlockPos(7, 4, 4), Blocks.WATER);
        var tiger = still(test.spawn(ModEntityTypes.TIGER_SHARK.get(), 7.5F, 4, 6.5F));
        var target = still(test.spawn(EntityType.DROWNED, 31.5F, 4, 6.5F));
        var blocked = new ArrayList<Mob>();
        for (int i = 0; i < 4; i++) {
            blocked.add(still(test.spawn(EntityType.COD, 7.5F, 4, 1.2F + i * 0.45F)));
        }
        for (int i = 0; i < 8; i++) {
            blocked.add(still(test.spawn(EntityType.COD, 10.5F + i, 4, 1.5F)));
        }
        for (Mob decoy : blocked) {
            decoy.noPhysics = true;
        }
        Goal probe = goal(tiger, 1);
        test.runAtTickTime(5, () -> {
            try {
                for (int i = 0; i < blocked.size(); i++) {
                    Mob decoy = blocked.get(i);
                    test.assertTrue(decoy.isInWater() && tiger.distanceToSqr(decoy) < 24 * 24,
                            "Decoy must be in water and closer than the real target");
                    test.assertTrue(tiger.hasLineOfSight(decoy) == (i < 4), "Decoy has unexpected visibility: " + i);
                    if (i < 4) {
                        var path = tiger.getNavigation().createPath(decoy, 1);
                        test.assertTrue(path == null || !path.canReach(), "The shark can path through the slit: " + i);
                    }
                }
                var tag = tiger.saveWithoutId(new CompoundTag());
                tag.putBoolean("Curious", true);
                tag.putLong("NextProbeAt", 1L);
                long now = test.getLevel().getGameTime();
                target.setPos(tiger.getX() + 25, tiger.getY(), tiger.getZ());
                tiger.readAdditionalSaveData(tag);
                tiger.getRandom().setSeed(4096);
                test.assertTrue(!probe.canUse() && !probe.canUse(), "Probe accepted a target past 24 blocks");

                target.setPos(tiger.getX() + 24, tiger.getY(), tiger.getZ());
                tiger.readAdditionalSaveData(tag);
                tiger.getRandom().setSeed(0);
                test.assertTrue(!probe.canUse() && !probe.canUse(), "Probe bypassed the encounter roll");
                test.assertTrue(tiger.saveWithoutId(new CompoundTag()).getLong("NextProbeAt") == now + 320,
                        "An unsuccessful roll must wait for the 320-tick interval");

                tiger.readAdditionalSaveData(tag);
                tiger.getRandom().setSeed(4096);
                test.assertTrue(!probe.canUse(), "The first check must stop after four failed paths");
                tiger.getRandom().setSeed(0);
                test.assertTrue(probe.canUse() && read(probe, "attackTarget") == target,
                        "Probe did not resume the same successful roll and find the target at 24 blocks");
                probe.start();
                test.assertTrue(probe.canContinueToUse() && !tiger.getNavigation().isDone(),
                        "The selected target must start an attack path");
                probe.stop();
                test.assertTrue(tiger.saveWithoutId(new CompoundTag()).getLong("NextProbeAt") == now + 1200
                                && !probe.canUse() && tiger.motion() == AbstractSharkEntity.Motion.SWIM,
                        "Finishing a probe must restore cruising and enforce the 1200-tick cooldown");
                test.succeed();
            } finally {
                blocked.forEach(Mob::discard);
                target.discard();
                tiger.discard();
            }
        });
    }

    @GameTest(template = TANK, timeoutTicks = 90)
    public static void blacktipBitesMackerelAndAlertsItsSchool(GameTestHelper test) {
        fillWaterway(test);
        var shark = still(test.spawn(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 3.5F, 4, 4.5F));
        var prey = still(test.spawn(ModEntityTypes.MACKEREL.get(), 5.0F, 4, 4.5F));
        var mate = still(test.spawn(ModEntityTypes.MACKEREL.get(), 8.5F, 4, 4.5F));
        var tag = mate.saveWithoutId(new CompoundTag());
        tag.putUUID("School", prey.schoolId());
        mate.readAdditionalSaveData(tag);
        var other = still(test.spawn(ModEntityTypes.MACKEREL.get(), 11.5F, 4, 4.5F));
        var preyTag = TagKey.create(Registries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "blacktip_reef_shark_prey"));
        var preyTypes = BuiltInRegistries.ENTITY_TYPE.getTag(preyTag).orElseThrow().stream()
                .map(holder -> holder.value()).collect(Collectors.toSet());
        test.assertTrue(preyTypes.equals(Set.of(EntityType.COD, EntityType.TROPICAL_FISH,
                ModEntityTypes.CUTTLEFISH.get(), ModEntityTypes.MACKEREL.get(), ModEntityTypes.SWIMMING_CRAB.get())), "Unexpected reef shark diet");
        test.assertTrue(Math.abs(shark.getBbWidth() - 1.35F) < 1e-6 && Math.abs(shark.getBbHeight() - 0.90F) < 1e-6
                        && shark.getMaxHealth() == 18 && test.getLevel().noCollision(shark),
                "The reef shark did not receive exactly the new collision dimensions");
        Goal hunt = goal(shark, 1);
        test.runAtTickTime(4, () -> {
            ready(shark, hunt, "nextSearchTick");
            test.assertTrue(hunt.canUse(), "Reef shark did not select a nearby mackerel");
            hunt.start();
            test.assertTrue(shark.getTarget() == prey, "Reef shark selected the wrong mackerel");
            hunt.tick();
            var schools = SchoolThreats.get(test.getLevel());
            long now = test.getLevel().getGameTime();
            test.assertTrue(!prey.isAlive() && schools.activeThreat(mate.schoolId(), now) != null
                            && schools.activeThreat(other.schoolId(), now) == null,
                    "The bite did not kill the prey or alert only its school");
            hunt.stop();
            test.succeed();
        });
    }

    @GameTest(template = TANK)
    public static void angelfishTagsResolveTheExistingEntityAndRawFish(GameTestHelper test) {
        var angelfish = ModEntityTypes.MARINE_ANGELFISH.get();
        for (String tag : List.of("angelfish", "tiger_shark_prey", "giant_grouper_prey", "barracuda_prey")) {
            test.assertTrue(angelfish.is(TagKey.create(Registries.ENTITY_TYPE,
                    ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, tag))), "Missing angelfish from " + tag);
        }
        var raw = ModItems.RAW_MARINE_ANGELFISH.get().getDefaultInstance();
        for (String tag : List.of("raw_angelfish", "fish_meat_breeding")) {
            test.assertTrue(raw.is(TagKey.create(Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, tag))), "Missing raw angelfish from " + tag);
        }
        test.succeed();
    }

    @GameTest(template = TANK)
    public static void barracudaDetectsAllActiveAttackSourcesWithinThirtyTwoBlocks(GameTestHelper test) {
        fillWaterway(test);
        var fish = still(test.spawn(ModEntityTypes.BARRACUDA.get(), 2.5F, 4, 4.5F));
        var squid = still(test.spawn(EntityType.GLOW_SQUID, 35.5F, 4, 4.5F));
        var cod = still(test.spawn(EntityType.COD, 36.0F, 4, 4.5F));
        var attracted = still(test.spawn(EntityType.DROWNED, 34.0F, 4, 5.0F));
        Goal attack = goal(fish, 0);
        test.runAtTickTime(5, () -> {
            checkLegacyNavigationRange(test, fish, 14, 34);
            long time = test.getLevel().getGameTime();
            set(attack, "nextReflectionAt", time + 600);
            ready(fish, attack, "nextHuntAt");
            test.assertTrue(!attack.canUse(), "Glow squid beyond the ordinary 32-block hunting range was detected");
            squid.setPos(fish.getX() + 32.0, fish.getY(), fish.getZ());
            set(attack, "nextReflectionAt", time);
            test.assertTrue(!squid.hasEffect(MobEffects.GLOWING) && !attack.canUse(),
                    "Glow squid bypassed the hunt interval through its native glow");
            set(attack, "nextHuntAt", time);
            fish.getRandom().setSeed(0);
            test.assertTrue(!attack.canUse(), "Glow squid bypassed the ordinary hunt chance");
            ready(fish, attack, "nextHuntAt");
            test.assertTrue(attack.canUse(), "Glow squid was rejected as ordinary prey" + pathDetails(fish, squid));
            attack.start();
            test.assertTrue(fish.getTarget() == squid, "Did not select the glow squid");
            attack.stop();
            test.assertTrue(!attack.canUse(), "Glow squid bypassed the post-hunt cooldown");
            squid.discard();

            cod.setPos(fish.getX() + 31.5, fish.getY(), fish.getZ());
            ready(fish, attack, "nextHuntAt");
            test.assertTrue(attack.canUse(), "Ordinary prey at 31.5 blocks was rejected" + pathDetails(fish, cod));
            attack.start();
            test.assertTrue(fish.getTarget() == cod, "Did not select the ordinary prey");
            attack.stop();
            cod.discard();

            set(attack, "nextReflectionAt", time);
            attracted.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
            test.assertTrue(attack.canUse(), "Glowing target inside 32 blocks was rejected");
            attack.start();
            test.assertTrue(fish.getTarget() == attracted, "Did not select the Glowing target");
            attack.stop();

            attracted.removeEffect(MobEffects.GLOWING);
            set(attack, "nextReflectionAt", time);
            test.assertTrue(!attack.canUse(), "A target without metal or Glowing caused attraction");
            for (var item : List.of(Items.GOLDEN_SWORD, ModItems.SEA_PLATINUM_SWORD.get())) {
                attracted.setItemSlot(EquipmentSlot.MAINHAND, item.getDefaultInstance());
                set(attack, "nextReflectionAt", time);
                for (long seed = 0; ; seed++) {
                    if (RandomSource.create(seed).nextInt(1000) < 75) {
                        fish.getRandom().setSeed(seed);
                        break;
                    }
                }
                test.assertTrue(attack.canUse(), "Equipped metal target inside 32 blocks was rejected");
                attack.start();
                test.assertTrue(fish.getTarget() == attracted, "Did not select the metal target");
                attack.stop();
            }
            var attacker = still(test.spawn(EntityType.DROWNED, 7.0F, 4, 4.5F));
            test.runAtTickTime(9, () -> {
                set(attack, "nextReflectionAt", test.getLevel().getGameTime());
                attracted.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
                test.assertTrue(attack.canUse(), "Could not start the attraction chase before retaliation");
                attack.start();
                test.assertTrue(fish.hurt(test.getLevel().damageSources().mobAttack(attacker), 1)
                                && !attack.canContinueToUse(),
                        "A hit did not interrupt the current attraction attack");
                attack.stop();
                test.assertTrue(attack.canUse(), "Could not switch to the attacker");
                attack.start();
                test.assertTrue(fish.getTarget() == attacker, "Retaliation did not take priority over Glowing");
                attack.stop();
                test.succeed();
            });
        });
    }

    @GameTest(template = TANK, timeoutTicks = 260)
    public static void enlargedBlacktipSwimsThroughATwoBlockWaterway(GameTestHelper test) {
        fillWaterway(test);
        for (BlockPos cell : BlockPos.betweenClosed(new BlockPos(6, 2, 1), new BlockPos(12, 7, 7))) {
            if (cell.getZ() < 4 || cell.getZ() > 5) {
                test.setBlock(cell, Blocks.STONE);
            }
        }
        var shark = test.spawn(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), 3.5F, 4, 5.0F);
        shark.goalSelector.removeAllGoals(goal -> true);
        var level = test.getLevel();
        var destination = test.absolutePos(new BlockPos(18, 4, 4));
        var wetSpawn = test.absolutePos(new BlockPos(3, 4, 5));
        test.assertTrue(SpawnPlacements.checkSpawnRules(ModEntityTypes.BLACKTIP_REEF_SHARK.get(), level, MobSpawnType.NATURAL, wetSpawn, level.random),
                "The enlarged shark's registered spawn predicate rejected open water");
        test.runAtTickTime(4, () -> {
            var path = shark.getNavigation().createPath(destination, 0);
            test.assertTrue(path != null && path.canReach() && shark.getNavigation().moveTo(path, 1.0),
                    "The enlarged shark could not plan the narrow channel");
        });
        test.succeedWhen(() -> {
            var relative = test.relativeVec(shark.position());
            test.assertTrue(relative.x > 13.75 && shark.isInWater() && level.noCollision(shark),
                    "Shark did not clear the two-block channel. Position " + relative + ", blocked="
                            + shark.horizontalCollision + ", path complete=" + shark.getNavigation().isDone());
        });
    }

    private static void checkLegacyNavigationRange(GameTestHelper test, Mob fish, double oldRange, double newRange) {
        var range = fish.getAttribute(Attributes.FOLLOW_RANGE);
        range.setBaseValue(oldRange);
        fish.load(fish.saveWithoutId(new CompoundTag()));
        test.assertTrue(range.getBaseValue() == newRange, "A v1.1.0 save clipped the effective search range");
    }

    private static boolean eligiblePrey(Grouper fish, LivingEntity prey) {
        try {
            var predicate = Grouper.class.getDeclaredMethod("isValidPrey", LivingEntity.class);
            predicate.setAccessible(true);
            return (boolean) predicate.invoke(fish, prey);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void ready(Mob mob, Goal goal, String name) {
        set(goal, name, mob.level().getGameTime());
        mob.getRandom().setSeed(4096);
    }

    private static void set(Goal goal, String name, long value) {
        try {
            var field = goal.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setLong(goal, value);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static Object read(Goal goal, String name) {
        try {
            var field = goal.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(goal);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static Goal goal(Mob fish, int priority) {
        return fish.goalSelector.getAvailableGoals().stream().filter(goal -> goal.getPriority() == priority)
                .findFirst().orElseThrow().getGoal();
    }

    private static <T extends Mob> T still(T entity) {
        entity.setNoAi(true);
        entity.setNoGravity(true);
        return entity;
    }

    private static void fillWaterway(GameTestHelper test) {
        for (BlockPos cell : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(38, 7, 8))) {
            boolean wall = cell.getX() == 0 || cell.getX() == 38 || cell.getZ() == 0 || cell.getZ() == 8;
            test.setBlock(cell, wall || cell.getY() == 1 ? Blocks.STONE : Blocks.WATER);
        }
    }

    private static String pathDetails(Mob fish, LivingEntity target) {
        var path = fish.getNavigation().createPath(target, 1);
        return " (distance=" + fish.distanceTo(target) + ", inWater=" + target.isInWater()
                + ", sight=" + fish.hasLineOfSight(target) + ", path=" + (path != null && path.canReach()) + ")";
    }
}
