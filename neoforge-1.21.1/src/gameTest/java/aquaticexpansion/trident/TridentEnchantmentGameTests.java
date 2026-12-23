package aquaticexpansion.trident;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEnchantments;
import aquaticexpansion.registry.ModEntityTypes;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.List;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.TicketType;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TridentEnchantmentGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    @GameTest(template = TEMPLATE)
    public static void tridentEnchantmentsUseVanillaAnvilAndTableRules(GameTestHelper test) {
        var wave = aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.WAVEBREAKER);
        var spirit = aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.SPIRIT_CONJURATION);
        test.assertTrue(wave.value().getMinCost(1) == 15 && wave.value().getMaxCost(1) == 40 && wave.value().getMinCost(2) == 25
                && wave.value().getMaxCost(2) == 50 && wave.value().getMaxLevel() == 2, "Incorrect Wavebreaker costs");
        test.assertTrue(spirit.value().getMinCost(1) == 16 && spirit.value().getMaxCost(1) == 41 && spirit.value().getMinCost(2) == 23
                && spirit.value().getMaxCost(2) == 48 && spirit.value().getMinCost(3) == 30 && spirit.value().getMaxCost(3) == 55
                && spirit.value().getMaxLevel() == 3, "Incorrect Spirit Conjuration costs");
        test.assertTrue(new EnchantmentInstance(wave, 1).getWeight().asInt() == 3
                && new EnchantmentInstance(spirit, 1).getWeight().asInt() == 2, "Incorrect registered candidate weights");
        test.assertTrue(net.minecraft.world.item.enchantment.Enchantment.areCompatible(wave, spirit) && net.minecraft.world.item.enchantment.Enchantment.areCompatible(spirit, wave) && !wave.is(net.minecraft.tags.EnchantmentTags.TREASURE)
                && !spirit.is(net.minecraft.tags.EnchantmentTags.TREASURE) && !wave.is(net.minecraft.tags.EnchantmentTags.CURSE) && !spirit.is(net.minecraft.tags.EnchantmentTags.CURSE) && wave.is(net.minecraft.tags.EnchantmentTags.TRADEABLE) && spirit.is(net.minecraft.tags.EnchantmentTags.TRADEABLE),
                "Wrong treasure, trading, or compatibility");
        for (var base : List.of(Enchantments.LOYALTY, Enchantments.RIPTIDE, Enchantments.IMPALING,
                Enchantments.CHANNELING, Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.VANISHING_CURSE)) {
            test.assertTrue(net.minecraft.world.item.enchantment.Enchantment.areCompatible(wave, aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), base)) && net.minecraft.world.item.enchantment.Enchantment.areCompatible(spirit, aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), base)), "An enchantment is unexpectedly incompatible");
        }
        test.assertTrue(!net.minecraft.world.item.enchantment.Enchantment.areCompatible(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.RIPTIDE), aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOYALTY))
                && !net.minecraft.world.item.enchantment.Enchantment.areCompatible(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.RIPTIDE), aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.CHANNELING)), "Vanilla conflicts changed");
        var trident = Items.TRIDENT.getDefaultInstance();
        var sword = Items.IRON_SWORD.getDefaultInstance();
        for (var enchantment : List.of(wave, spirit)) {
            test.assertTrue(!sword.supportsEnchantment(enchantment) && trident.supportsEnchantment(enchantment)
                    && enchantment.value().getAnvilCost() == 4, "Wrong anvil applicability");
            var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            var anvil = new AnvilMenu(0, player.getInventory());
            var main = trident.copy();
            main.enchant(enchantment, 1);
            anvil.getSlot(0).set(main);
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, 1)));
            test.assertTrue(anvil.getSlot(2).getItem().getEnchantmentLevel(enchantment) == 2 && anvil.getCost() == 4,
                    "Anvil failed to upgrade same levels with the native book discount");
        }
        var tridentResults = new HashSet<String>();
        var bookResults = new HashSet<String>();
        for (int seed = 0; seed < 2048; seed++) {
            var random = RandomSource.create(seed * 277L);
            for (var entry : ModEnchantments.selectForTable(random, trident, 30, test.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getTag(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE).orElseThrow().stream())) {
                tridentResults.add(label(entry));
            }
            for (var entry : ModEnchantments.selectForTable(random, Items.BOOK.getDefaultInstance(), 30, test.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getTag(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE).orElseThrow().stream())) {
                bookResults.add(label(entry));
            }
        }
        test.assertTrue(tridentResults.containsAll(List.of("wavebreaker:2:3", "spirit_conjuration:3:2", "loyalty:3:7", "riptide:3:3"))
                && bookResults.containsAll(List.of("wavebreaker:2:3", "spirit_conjuration:3:2")),
                "Level-30 table could not roll new enchants, or wrong table-only weights: " + tridentResults);
        test.assertTrue(ModEnchantments.selectionWeight(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOYALTY), 5) == 5
                && ModEnchantments.selectionWeight(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.RIPTIDE), 2) == 2, "Table weights leaked outside the table");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void everyAtlantisBookPoolCanRollBothEnchantments(GameTestHelper test) {
        var level = test.getLevel();
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
        var found = new HashSet<String>();
        for (String name : List.of("advanced", "combat", "general", "underwater")) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "chests/atlantis/pools/books/" + name);
            var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id));
            found.clear();
            for (int seed = 1; seed <= 1024; seed++) {
                var drop = table.getRandomItems(params, seed * 7919L);
                test.assertTrue(drop.size() == 1 && drop.get(0).is(Items.ENCHANTED_BOOK), "Changed book pool rolls for " + name);
                EnchantmentHelper.getEnchantmentsForCrafting(drop.get(0)).entrySet().forEach(entry -> {
                    var enchantment = entry.getKey();
                    int value = entry.getIntValue();
                    if (enchantment == aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.WAVEBREAKER)) found.add("wave" + value);
                    if (enchantment == aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.SPIRIT_CONJURATION)) found.add("spirit" + value);
                });
            }
            test.assertTrue(found.equals(java.util.Set.of("wave1", "wave2", "spirit1", "spirit2", "spirit3")),
                    "Incomplete enchantment levels in Atlantis book pool " + name + ": " + found);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void spiritDeviationStaysInItsThreeDimensionalAngleBand(GameTestHelper test) {
        var random = RandomSource.create(8137);
        var quadrants = new HashSet<Integer>();
        for (var ideal : List.of(EAST.scale(2.5), new Vec3(0, 2.5, 0), new Vec3(0, -2.5, 0), new Vec3(2, -1, 1))) {
            double minimum = Double.POSITIVE_INFINITY;
            double maximum = 0;
            for (int i = 0; i < 512; i++) {
                var actual = SpiritBallistics.withLaunchDeviation(ideal, random);
                double angle = angleDegrees(ideal, actual);
                assertSpiritAngleAndSpeed(test, angle, ideal.length(), actual);
                minimum = Math.min(minimum, angle);
                maximum = Math.max(maximum, angle);
                if (ideal.y == 0) quadrants.add((actual.y > 0 ? 1 : 0) + (actual.z > 0 ? 2 : 0));
            }
            test.assertTrue(minimum < 0.52 && maximum > 1.48, "The sampled range was too narrow: " + minimum + "–" + maximum);
        }
        test.assertTrue(quadrants.size() == 4, "Deviation did not cover all sides of the ideal axis");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void sevenDirectSpiritsAndTwoWaveHitsStackInDryAir(GameTestHelper test) {
        verifyCombinedDamage(test, 112, 0, Wavefront.Medium.AIR, 24.5F);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void sevenDirectSpiritsAndTwoWaveHitsStackUnderwater(GameTestHelper test) {
        verifyCombinedDamage(test, 133, 4, Wavefront.Medium.SUBMERGED, 29.5F);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void thrownAndSpiritTridentsHitAboveThePartiallySubmergedTarget(GameTestHelper test) {
        verifyCombinedDamage(test, 303, 1, Wavefront.Medium.SURFACE, 29.5F);
    }

    @GameTest(template = TEMPLATE)
    public static void overlappingGhostWavesShareOnlySuccessfulHitsPerTargetAndThrow(GameTestHelper test) {
        var level = test.getLevel();
        var center = tickingCenter(test, 30);
        var left = target(test, center.add(-4, 0, 0));
        var middle = target(test, center);
        var right = target(test, center.add(4, 0, 0));
        var batch = UUID.randomUUID();
        for (int sign : new int[]{-1, 1}) {
            var point = center.add(2 * sign, 0, 0);
            level.setBlock(BlockPos.containing(point).above(5), Blocks.STONE.defaultBlockState(), 2);
            Wavefront.spawn(level, point, EAST, null, null, batch, 2, true);
        }
        test.runAfterDelay(11, () -> {
            var restored = TridentBatches.load(TridentBatches.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            for (var victim : List.of(left, middle, right)) {
                near(test, victim.getHealth(), 99.5);
                test.assertTrue(restored.hasGhostWaveHit(batch, victim.getUUID()), "Lost a ghost hit on reload");
            }
            level.setBlock(BlockPos.containing(center).above(5), Blocks.STONE.defaultBlockState(), 2);
            Wavefront.spawn(level, center, EAST, null, middle, UUID.randomUUID(), 2, true);
        });
        test.runAfterDelay(15, () -> {
            near(test, middle.getHealth(), 99);
            left.discard();
            middle.discard();
            right.discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void firstAcceptedGhostWaveWinsEvenIfLaterWavesAreStronger(GameTestHelper test) {
        var level = test.getLevel();
        var center = tickingCenter(test, 50);
        var victim = target(test, center);
        var batch = UUID.randomUUID();
        var cell = BlockPos.containing(center);
        level.setBlock(cell.above(5), Blocks.STONE.defaultBlockState(), 2);
        victim.setInvulnerable(true);
        Wavefront.spawn(level, center, EAST, null, victim, batch, 2, true);
        test.runAfterDelay(3, () -> {
            near(test, victim.getHealth(), 100);
            test.assertTrue(!TridentBatches.get(level).hasGhostWaveHit(batch, victim.getUUID()), "Rejected hit spent the batch");
            victim.setInvulnerable(false);
            Wavefront.spawn(level, center, EAST, null, victim, batch, 2, true);
        });
        test.runAfterDelay(6, () -> {
            near(test, victim.getHealth(), 99.5);
            level.setBlock(cell, Blocks.WATER.defaultBlockState(), 2);
            Wavefront.spawn(level, center, EAST, null, victim, batch, 2, true);
            Wavefront.spawn(level, center, EAST, null, victim, batch, 2, false);
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2);
        });
        test.runAfterDelay(10, () -> {
            near(test, victim.getHealth(), 93.5);
            victim.discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void repeatedGhostContactsKeepTheirSeparateImpulses(GameTestHelper test) {
        var level = test.getLevel();
        var center = tickingCenter(test, 70);
        level.setBlock(BlockPos.containing(center).above(5), Blocks.STONE.defaultBlockState(), 2);
        var victim = target(test, center.add(0.5, -1, 0));
        victim.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        var batch = UUID.randomUUID();
        Wavefront.spawn(level, center, EAST, null, victim, batch, 2, true);
        Wavefront.spawn(level, center, EAST, null, victim, batch, 2, true);
        test.runAfterDelay(3, () -> {
            near(test, victim.getHealth(), 99.5);
            double cap = TridentParameters.batchKnockbackLimit(2);
            near(test, TridentBatches.get(level).reserveImpulse(batch, victim.getUUID(), cap, cap),
                    cap - 2 * TridentParameters.wave(2, true).knockback());
            victim.discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 35)
    public static void waveExpandsInThreeDimensionsAndRespectsWalls(GameTestHelper test) {
        Vec3 start = origin(test, 154);
        BlockPos base = BlockPos.containing(start);
        var level = test.getLevel();
        for (var pos : BlockPos.betweenClosed(base.offset(-2, -1, -2), base.offset(3, 5, -2))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        for (var pos : BlockPos.betweenClosed(base.offset(-6, 9, -6), base.offset(6, 9, 6))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        var near = target(test, start.add(0.9, -0.4, 0));
        near.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        var nearTop = target(test, start.add(0, 4.3, 0));
        var behindWall = target(test, start.add(0, 0, -3.5));
        var outside = target(test, start.add(8, 0, 0));
        var wave = Wavefront.spawn(level, start, EAST, null, null, UUID.randomUUID(), 2, false);
        test.assertTrue(wave != null && wave.medium() == Wavefront.Medium.AIR && wave.maximumRadius() == 6, "Invalid air wave stats");
        test.runAfterDelay(4, () -> {
            near(test, near.getHealth(), 98);
            near(test, nearTop.getHealth(), 100);
        });
        test.runAfterDelay(13, () -> {
            near(test, near.getHealth(), 98);
            near(test, nearTop.getHealth(), 98);
            near(test, behindWall.getHealth(), 100);
            near(test, outside.getHealth(), 100);
            test.assertTrue(level.getBlockState(base.offset(0, 0, -2)).is(Blocks.STONE), "Wave broke the wall");
            List.of(near, nearTop, behindWall, outside).forEach(LivingEntity::discard);
        });
        test.runAfterDelay(23, () -> {
            test.assertTrue(wave.isRemoved(), "Wave stayed after its final animation frame");
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void magicCanBeShieldedAndPreservesTheOrdinaryHurtWindow(GameTestHelper test) {
        Vec3 start = origin(test, 175);
        var level = test.getLevel();
        var attacker = player(test, start);
        var defender = player(test, start.add(3, 0, 0));
        defender.setYRot(90);
        defender.setItemInHand(InteractionHand.OFF_HAND, Items.SHIELD.getDefaultInstance());
        defender.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < 6; i++) defender.tick();
        var ghost = new SpiritTrident(level, attacker, UUID.randomUUID(), start.add(0, 1, 0), EAST, 1, 0, 0, false);
        var magic = TridentDamage.source(level, TridentDamage.SPIRIT, ghost, attacker);
        float spiritDamage = TridentParameters.SPIRIT_DAMAGE;
        test.assertTrue(defender.isBlocking(), "The defender did not raise its shield");
        test.assertTrue(!defender.hurt(magic, spiritDamage) && defender.getHealth() == 20, "Normal shield did not block the spirit");
        defender.stopUsingItem();
        var target = target(test, start.add(8, 0, 0));
        target.getAttribute(Attributes.ARMOR).setBaseValue(20);
        near(test, target.getHealth(), 100);
        test.assertTrue(target.hurt(magic, spiritDamage) && target.invulnerableTime == 0, "Magic modified the ordinary hurt timer");
        near(test, target.getHealth(), 100 - spiritDamage);
        var normal = level.damageSources().trident(ghost, attacker);
        target.hurt(normal, 8);
        near(test, target.getHealth(), 100 - spiritDamage - net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(target, 8, normal, 20, 0));
        int window = target.invulnerableTime;
        test.assertTrue(window == 20 && target.hurt(magic, spiritDamage) && target.invulnerableTime == window,
                "Magic did not stack while preserving the prior hurt timer");
        target.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void waveDepthUsesTheLocalContinuousWaterSurface(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = origin(test, 196);
        var bottom = BlockPos.containing(start);
        var top = bottom.above();
        level.setBlock(bottom, Blocks.WATER.defaultBlockState(), 2);
        var roof = bottom.above(4);
        level.setBlock(roof, Blocks.STONE.defaultBlockState(), 2);
        try {
            double shallowSurface = bottom.getY() + (double) level.getFluidState(bottom).getHeight(level, bottom);
            verifyMedium(test, start, Wavefront.Medium.SURFACE);
            verifyMedium(test, new Vec3(start.x, shallowSurface, start.z), Wavefront.Medium.SURFACE);
            verifyMedium(test, new Vec3(start.x, Math.nextUp(shallowSurface), start.z), Wavefront.Medium.AIR);

            level.setBlock(top, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 4), 2);
            double flowingSurface = top.getY() + (double) level.getFluidState(top).getHeight(level, top);
            var oneBlockDeep = new Vec3(start.x, flowingSurface - 1, start.z);
            verifyMedium(test, oneBlockDeep.add(0, 0.001, 0), Wavefront.Medium.SURFACE);
            verifyMedium(test, oneBlockDeep, Wavefront.Medium.SURFACE);
            verifyMedium(test, oneBlockDeep.add(0, -0.001, 0), Wavefront.Medium.SUBMERGED);
            var wave = Wavefront.spawn(level, oneBlockDeep.add(0, -TridentParameters.FACE_EPSILON, 0),
                    oneBlockDeep.y, EAST, null, null, UUID.randomUUID(), 2, false);
            test.assertTrue(wave != null && wave.medium() == Wavefront.Medium.SURFACE,
                    "Outside-face visual offset changed the one-block depth classification");
            wave.discard();

            level.setBlock(top.above(), Blocks.WATER.defaultBlockState(), 2);
            verifyMedium(test, start, Wavefront.Medium.SUBMERGED);
            level.setBlock(top, Blocks.AIR.defaultBlockState(), 2);
            verifyMedium(test, start, Wavefront.Medium.SURFACE);
            verifyMedium(test, start.add(0, 1, 0), Wavefront.Medium.AIR);
        } finally {
            for (var block : List.of(bottom, top, top.above(), roof)) {
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rainUsesTheSurfaceWaveUnlessTheImpactIsDeep(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = origin(test, 214);
        float oldRain = level.getRainLevel(1);
        level.setRainLevel(1);
        // A high-altitude test position may receive snow or belong to a dry biome.
        var here = BlockPos.containing(start);
        for (int offset = 0; offset <= 2048; offset += 16) {
            var sample = here.east(offset);
            if (level.isRainingAt(sample)) {
                start = Vec3.atCenterOf(sample);
                break;
            }
        }
        var block = BlockPos.containing(start);
        try {
            verifyMedium(test, start, Wavefront.Medium.SURFACE);
            level.setBlock(block.above(3), Blocks.STONE.defaultBlockState(), 2);
            verifyMedium(test, start, Wavefront.Medium.AIR);
            level.setBlock(block, Blocks.LAVA.defaultBlockState(), 2);
            verifyMedium(test, start, Wavefront.Medium.AIR);
            level.setBlock(block, Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(block.above(), Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(block.above(3), Blocks.AIR.defaultBlockState(), 2);
            verifyMedium(test, start.add(0, 1, 0), Wavefront.Medium.SURFACE);
            verifyMedium(test, start, Wavefront.Medium.SUBMERGED);
        } finally {
            level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(block.above(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(block.above(3), Blocks.AIR.defaultBlockState(), 2);
            level.setRainLevel(oldRain);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void ghostBudgetsStayWithinTheBatch(GameTestHelper test) {
        var level = test.getLevel();
        var batches = TridentBatches.get(level);
        for (int rank = 1; rank <= 2; rank++) {
            var batch = UUID.randomUUID();
            var member = UUID.randomUUID();
            var victim = UUID.randomUUID();
            var other = UUID.randomUUID();
            var base = TridentParameters.wave(rank, false);
            var ghost = TridentParameters.wave(rank, true);
            near(test, ghost.radius(), base.radius() * 0.5);
            near(test, ghost.waterDamage(), base.waterDamage() * 0.25);
            near(test, ghost.airDamage(), base.airDamage() * 0.25);
            near(test, ghost.knockback(), base.knockback() * 0.5);
            batches.retain(batch, member, level.getGameTime());
            double total = batches.reserveImpulse(batch, victim, base.knockback(), TridentParameters.batchKnockbackLimit(rank));
            for (int i = 0; i < TridentParameters.spiritCount(3); i++) {
                total += batches.reserveImpulse(batch, victim, ghost.knockback(), TridentParameters.batchKnockbackLimit(rank));
            }
            near(test, total, rank == 1 ? 2.25 : 3.75);
            near(test, batches.reserveImpulse(batch, other, ghost.knockback(), TridentParameters.batchKnockbackLimit(rank)), ghost.knockback());
            test.assertTrue(batches.lightningAvailable(batch), "Lightning unexpectedly spent");
            batches.recordLightning(batch);
            test.assertTrue(!batches.lightningAvailable(batch), "Batch allowed duplicate lightning");
            batches.release(batch, member);
            batches.retain(batch, member, level.getGameTime());
            test.assertTrue(batches.lightningAvailable(batch), "Batch was not released when empty");
            batches.release(batch, member);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void overheadSocketStaysAboveTheHeadAndStopsUnderTheCeiling(GameTestHelper test) {
        var level = test.getLevel();
        var start = origin(test, 93);
        test.assertTrue(level.isPositionEntityTicking(BlockPos.containing(start)), "Inactive ceiling test at " + start);
        var owner = player(test, start);
        int slot = TridentParameters.spiritSlot(2, TridentParameters.spiritCount(1));
        owner.moveTo(start.x + 1, start.y, start.z + 1, 30, -85);
        var shoulder = TridentGeometry.shoulder(owner, 1);
        var above = TridentGeometry.spiritSocket(owner, shoulder, owner.getLookAngle(), owner.getYRot(), 0, slot);
        near(test, above.x, owner.getX());
        near(test, above.z, owner.getZ());
        near(test, above.y, owner.getBoundingBox().maxY + 1.15);

        owner.moveTo(start.x, start.y, start.z, -90, 0);
        var ceiling = BlockPos.containing(start).above(3);
        level.setBlock(ceiling, Blocks.STONE.defaultBlockState(), 2);
        shoulder = TridentGeometry.shoulder(owner, 1);
        above = TridentGeometry.spiritSocket(owner, shoulder, owner.getLookAngle(), owner.getYRot(), 0, slot);
        test.assertTrue(!TridentGeometry.exposed(level, shoulder, above, owner), "The overhead charge was exposed through the ceiling");
        fire(test, owner, trident(test, 2, 1, 0), 10);
        var area = new AABB(start, start).inflate(5);
        var ghosts = level.getEntitiesOfClass(SpiritTrident.class, area);
        var blocked = ghosts.stream().filter(SpiritTrident::impacting).toList();
        test.assertTrue(ghosts.size() == 3 && blocked.size() == 1,
                "Only the overhead spirit should be stopped by the ceiling, total=" + ghosts.size() + ", blocked=" + blocked.size());
        near(test, blocked.get(0).getY(), ceiling.getY() - TridentParameters.FACE_EPSILON);
        test.assertTrue(blocked.get(0).getDeltaMovement().equals(Vec3.ZERO)
                && level.getEntitiesOfClass(Wavefront.class, area).isEmpty(), "A blocked socket launched or triggered a wave");
        UUID batch = blocked.get(0).batchId();
        ghosts.forEach(SpiritTrident::discard);
        level.getEntitiesOfClass(ThrownTrident.class, area).forEach(ThrownTrident::discard);
        test.assertTrue(!TridentBatches.get(level).lightningAvailable(batch), "The blocked formation left a retained batch");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 55)
    public static void riptideLaunchesSpiritsAndClipsOneWaveAgainstTheWall(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = origin(test, 218);
        var block = BlockPos.containing(start);
        for (var pos : BlockPos.betweenClosed(block.offset(-2, 0, -3), block.offset(7, 3, 3))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        for (var pos : BlockPos.betweenClosed(block.offset(3, 0, -2), block.offset(3, 3, 2))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        var player = player(test, start);
        player.tick();
        player.setDeltaMovement(Vec3.ZERO);
        player.getRandom().setSeed(8137);
        var search = new AABB(start, start.add(6, 4, 0)).inflate(3);
        fire(test, player, trident(test, 2, 1, 3), 10);
        var ghosts = level.getEntitiesOfClass(SpiritTrident.class, search);
        test.assertTrue(level.getEntitiesOfClass(ThrownTrident.class, search).isEmpty() && ghosts.size() == 3,
                "Riptide did not launch ghosts alone");
        verifyOverhead(test, player, ghosts);
        var aim = SpiritBallistics.forecast(level, player, player, player.getEyePosition(),
                player.getLookAngle().scale(TridentItem.SHOOT_POWER));
        verifyConvergingLaunch(test, ghosts, aim, TridentItem.SHOOT_POWER);
        test.assertTrue(level.getEntitiesOfClass(Wavefront.class, search).isEmpty(), "Wave triggered before collision");
        player.move(MoverType.SELF, new Vec3(4, 0, 0));
        var waves = level.getEntitiesOfClass(Wavefront.class, search, wave -> !wave.ghost());
        test.assertTrue(waves.size() == 1 && waves.get(0).medium() == Wavefront.Medium.SUBMERGED,
                "Riptide wall hit did not trigger a single underwater wave: " + waves.size());
        near(test, waves.get(0).getX(), block.getX() + 3 - TridentParameters.FACE_EPSILON);
        player.move(MoverType.SELF, new Vec3(4, 0, 0));
        test.assertTrue(level.getEntitiesOfClass(Wavefront.class, search, wave -> !wave.ghost()).size() == 1,
                "Repeated rubbing against the wall fired a second wave");
        test.runAfterDelay(10, () -> {
            test.assertTrue(level.getEntitiesOfClass(Wavefront.class, search, Wavefront::ghost).size() == 3,
                    "Spirits did not impact the wall");
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void canceledChargeAndNormalMeleeDoNotSpawnEffects(GameTestHelper test) {
        Vec3 start = origin(test, 244);
        var owner = player(test, start);
        var stack = trident(test, 2, 2, 0);
        var level = test.getLevel();
        var area = new AABB(start, start).inflate(7);
        fire(test, owner, stack, 9);
        test.assertTrue(level.getEntitiesOfClass(SpiritTrident.class, area).isEmpty()
                && level.getEntitiesOfClass(ThrownTrident.class, area).isEmpty() && stack.getDamageValue() == 0,
                "Subthreshold release fired or consumed durability");
        var target = target(test, start.add(2, 0, 0));
        owner.attack(target);
        test.assertTrue(target.getHealth() < 100 && level.getEntitiesOfClass(Wavefront.class, area).isEmpty(),
                "Normal trident melee triggered a wave or lost native damage");
        target.discard();
        fire(test, owner, stack, 10);
        var ghosts = level.getEntitiesOfClass(SpiritTrident.class, area);
        test.assertTrue(ghosts.size() == 5, "Spirit II did not emit five");
        verifyOverhead(test, owner, ghosts);
        level.getEntitiesOfClass(ThrownTrident.class, area).forEach(ThrownTrident::discard);
        level.getEntitiesOfClass(SpiritTrident.class, area).forEach(SpiritTrident::discard);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void impalingAddsHalfOnlyAgainstVanillaAquaticTargets(GameTestHelper test) {
        Vec3 start = origin(test, 265);
        var level = test.getLevel();
        var shooter = player(test, start);
        var cod = EntityType.COD.create(level);
        cod.setPos(start.add(2, 1, 0));
        cod.setNoGravity(true);
        cod.setNoAi(true);
        cod.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        cod.setHealth(40);
        level.addFreshEntity(cod);
        var golem = target(test, start.add(2, 0, 3));
        var batch = UUID.randomUUID();
        var aquatic = new SpiritTrident(level, shooter, batch, start.add(0, 1.15, 0), EAST.scale(3), 1, 0, 4, false);
        var ordinary = new SpiritTrident(level, shooter, batch, start.add(0, 1.15, 3), EAST.scale(3), 1, 0, 4, false);
        for (var ghost : List.of(aquatic, ordinary)) {
            level.addFreshEntity(ghost);
            TridentBatches.get(level).retain(batch, ghost.getUUID(), level.getGameTime());
            ghost.tick();
            test.assertTrue(ghost.impacting(), "Expected a spirit impact");
            ghost.discard();
        }
        near(test, cod.getHealth(), 33);
        near(test, golem.getHealth(), 98);
        cod.discard();
        golem.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "native_weather_checks")
    public static void nativeChannelingUsesRainAndThunderWithVanillaSkyChecks(GameTestHelper test) {
        verifyChannelingWeather(test, tickingCenter(test, 284).add(-2, 0, -5), false);
    }

    @GameTest(template = TEMPLATE, batch = "ghost_weather_checks")
    public static void ghostChannelingUsesRainAndThunderAndCapsTheBatch(GameTestHelper test) {
        verifyChannelingWeather(test, tickingCenter(test, 295).add(-2, 0, -5), true);
    }

    private static void verifyChannelingWeather(GameTestHelper test, Vec3 start, boolean ghost) {
        var level = test.getLevel();
        var shelteredStart = start.add(0, 0, 10);
        var shelteredImpact = BlockPos.containing(shelteredStart.add(2, 0, 0));
        var roof = shelteredImpact.above(3);
        for (var block : BlockPos.betweenClosed(roof.offset(-2, 0, -2), roof.offset(2, 0, 2))) {
            level.setBlock(block, Blocks.STONE.defaultBlockState(), 2);
        }
        test.startSequence().thenWaitUntil(() -> test.assertTrue(!level.canSeeSky(shelteredImpact), "Waiting for skylight under the roof"))
                .thenExecute(() -> {
                    float rain = level.getRainLevel(1);
                    float thunder = level.getThunderLevel(1);
                    try {
                        for (var weather : List.of(new ChannelingWeather("clear", 0, 0, false, false),
                                new ChannelingWeather("rain", 1, 0, false, true),
                                new ChannelingWeather("thunder", 1, 1, false, true),
                                new ChannelingWeather("sheltered rain", 1, 0, true, false),
                                new ChannelingWeather("sheltered thunder", 1, 1, true, false))) {
                            level.setRainLevel(weather.rain());
                            level.setThunderLevel(weather.thunder());
                            test.assertTrue(level.isRaining() == (weather.rain() > 0) && level.isThundering() == (weather.thunder() > 0),
                                    "Invalid weather fixture for " + weather.name());
                            var position = weather.covered() ? shelteredStart : start;
                            verifyChannelingImpact(test, position, ghost, true, weather);
                            verifyChannelingImpact(test, position, ghost, false, weather);
                        }
                    } finally {
                        level.setRainLevel(rain);
                        level.setThunderLevel(thunder);
                        for (var block : BlockPos.betweenClosed(roof.offset(-2, 0, -2), roof.offset(2, 0, 2))) {
                            level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }).thenSucceed();
    }

    private static void verifyChannelingImpact(GameTestHelper test, Vec3 start, boolean spirit, boolean hitsRod,
                                              ChannelingWeather weather) {
        var level = test.getLevel();
        var owner = player(test, start);
        var targetPosition = start.add(2, 0, 0);
        var impact = BlockPos.containing(targetPosition);
        var area = new AABB(impact).inflate(4);
        var batch = UUID.randomUUID();
        var batches = TridentBatches.get(level);
        batches.retain(batch, owner.getUUID(), level.getGameTime());
        IronGolem target = hitsRod ? null : target(test, targetPosition);
        if (target != null) {
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(512);
            target.setHealth(512);
        } else {
            level.setBlock(impact, Blocks.LIGHTNING_ROD.defaultBlockState(), 2);
        }
        String scenario = weather.name() + (hitsRod ? " at a lightning rod" : " at a living target");
        try {
            test.assertTrue(level.canSeeSky(impact) != weather.covered(), "Invalid sky fixture: " + scenario);
            if (spirit) {
                // Exercise the real independent rolls while keeping every projectile in one batch.
                for (int i = 0; i < 160; i++) {
                    var ghost = new SpiritTrident(level, owner, batch, start, EAST.scale(3), 1, 0, 0, true);
                    level.addFreshEntity(ghost);
                    batches.retain(batch, ghost.getUUID(), level.getGameTime());
                    ghost.tick();
                    test.assertTrue(ghost.impacting(), "The spirit missed: " + scenario);
                    ghost.discard();
                }
                test.assertTrue(level.getEntitiesOfClass(LightningBolt.class, area).size() == (weather.strikes() ? 1 : 0)
                        && batches.lightningAvailable(batch) != weather.strikes(), "Unexpected spirit lightning: " + scenario);
            }

            var stack = trident(test, 0, 0, 0);
            stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.CHANNELING), 1);
            var nativeTrident = new ThrownTrident(level, owner, stack);
            ((VanillaTridentAccess) nativeTrident).aquaticExpansion$batch(batch);
            nativeTrident.setPos(start);
            nativeTrident.setDeltaMovement(EAST.scale(3));
            level.addFreshEntity(nativeTrident);
            nativeTrident.tick();
            nativeTrident.discard();
            int expectedBolts = weather.strikes() ? (spirit ? 2 : 1) : 0;
            var bolts = level.getEntitiesOfClass(LightningBolt.class, area);
            test.assertTrue(bolts.size() == expectedBolts, "Unexpected native lightning: " + scenario);
            if (hitsRod) {
                if (weather.strikes()) bolts.get(0).tick();
                test.assertTrue(level.getBlockState(impact).getValue(LightningRodBlock.POWERED) == weather.strikes(),
                        "Vanilla lightning rod activation changed: " + scenario);
            }
        } finally {
            level.getEntitiesOfClass(LightningBolt.class, area).forEach(LightningBolt::discard);
            batches.release(batch, owner.getUUID());
            if (target != null) target.discard();
            else level.setBlock(impact, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private record ChannelingWeather(String name, float rain, float thunder, boolean covered, boolean strikes) {}

    @GameTest(template = TEMPLATE, timeoutTicks = 40)
    public static void loyaltyBlockImpactFiresOneWaveAndStillReturns(GameTestHelper test) {
        Vec3 start = origin(test, 106);
        var player = player(test, start);
        var level = test.getLevel();
        var wall = BlockPos.containing(start).offset(4, 0, 0);
        for (var pos : BlockPos.betweenClosed(wall.offset(0, 0, -2), wall.offset(0, 3, 2))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        var stack = trident(test, 1, 0, 0);
        stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOYALTY), 3);
        fire(test, player, stack, 10);
        var area = new AABB(start, start).inflate(12);
        var arrow = level.getEntitiesOfClass(ThrownTrident.class, area).get(0);
        test.runAfterDelay(11, () -> {
            var waves = level.getEntitiesOfClass(Wavefront.class, area);
            test.assertTrue(waves.size() == 1 && arrow.isNoPhysics(), "Loyalty impact waves=" + waves.size() + ", returning=" + arrow.isNoPhysics() + ", arrow ticks=" + arrow.tickCount + ", owner=" + arrow.getOwner());
            near(test, waves.get(0).getX(), wall.getX() - TridentParameters.FACE_EPSILON);
            arrow.discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 35)
    public static void riptideContactsLivingTargetsBeforeTheWall(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = origin(test, 126);
        var block = BlockPos.containing(start);
        for (var pos : BlockPos.betweenClosed(block.offset(-1, 0, -2), block.offset(7, 0, 2))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        for (var pos : BlockPos.betweenClosed(block.offset(5, 0, -2), block.offset(5, 3, 2))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        var victim = target(test, start.add(3, 0, 0));
        victim.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        var player = player(test, start);
        player.tick();
        player.setYRot(0);
        fire(test, player, trident(test, 1, 0, 3), 10);
        player.move(MoverType.SELF, new Vec3(5, 0, 0));
        var waves = level.getEntitiesOfClass(Wavefront.class, new AABB(start, start).inflate(7));
        test.assertTrue(waves.size() == 1 && waves.get(0).getX() < victim.getX(), "No wave at the first body contact");
        var wave = waves.get(0);
        test.assertTrue(wave.inKnockbackSector(EAST) && !wave.inKnockbackSector(EAST.reverse()),
                "Riptide wave followed the launch aim instead of actual movement before collision");
        test.assertTrue(wave.getY() > block.getY() + 1 && wave.medium() == Wavefront.Medium.SURFACE,
                "The exposed Riptide impact on a wading target did not create a surface wave");
        Vec3 rearPosition = wave.position().add(-2.5, 0, 0);
        var rear = target(test, rearPosition);
        rear.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        test.runAfterDelay(11, () -> {
            near(test, victim.getHealth(), 96);
            near(test, rear.getHealth(), 96);
            near(test, rear.position().distanceTo(rearPosition), 0);
            rear.discard();
            victim.discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 35, batch = "plain_trident_control")
    public static void unenchantedTridentKeepsItsNativeDamage(GameTestHelper test) {
        Vec3 start = tickingCenter(test, 274).add(-2, 0, 0);
        var player = player(test, start);
        var target = target(test, start.add(5, 0, 0));
        var stack = Items.TRIDENT.getDefaultInstance();
        fire(test, player, stack, 10);
        var area = new AABB(start, start).inflate(9);
        var thrown = test.getLevel().getEntitiesOfClass(ThrownTrident.class, area);
        test.assertTrue(thrown.size() == 1 && stack.getDamageValue() == 1, "Native throw changed, entities=" + thrown.size() + ", wear=" + stack.getDamageValue());
        test.runAfterDelay(14, () -> {
            near(test, target.getHealth(), 92);
            test.assertTrue(test.getLevel().getEntitiesOfClass(SpiritTrident.class, area).isEmpty()
                    && test.getLevel().getEntitiesOfClass(Wavefront.class, area).isEmpty(), "A plain trident triggered enchantment effects");
            target.discard();
            thrown.forEach(ThrownTrident::discard);
            test.succeed();
        });
    }

    // Budget for asynchronous loading of off-template chunks. All gameplay assertions remain relative to launch.
    private static void verifyCombinedDamage(GameTestHelper test, int height, int waterLayers, Wavefront.Medium medium, float damage) {
        Vec3 start = origin(test, height);
        var level = test.getLevel();
        BlockPos pos = BlockPos.containing(start);
        if (waterLayers > 0) {
            for (var block : BlockPos.betweenClosed(pos.offset(-2, 0, -4), pos.offset(16, waterLayers - 1, 4))) {
                level.setBlock(block, Blocks.WATER.defaultBlockState(), 2);
            }
        } else {
            for (var block : BlockPos.betweenClosed(pos.offset(-2, 6, -3), pos.offset(16, 6, 3))) {
                level.setBlock(block, Blocks.STONE.defaultBlockState(), 2);
            }
        }
        var flightChunks = ChunkPos.rangeClosed(new ChunkPos(pos.offset(-5, 0, -5)),
                new ChunkPos(pos.offset(21, 0, 5))).toList();
        for (var chunk : flightChunks) {
            level.getChunkSource().addRegionTicket(TicketType.PORTAL, chunk, 2, pos);
        }
        test.startSequence().thenWaitUntil(() -> test.assertTrue(flightChunks.stream().allMatch(chunk ->
                        level.areEntitiesLoaded(chunk.toLong()) && level.isPositionEntityTicking(chunk.getWorldPosition())),
                "The trident flight area is still loading")).thenExecute(() ->
                fireCombinedVolley(test, start, waterLayers, medium, damage, flightChunks));
    }

    private static void fireCombinedVolley(GameTestHelper test, Vec3 start, int waterLayers, Wavefront.Medium medium,
                                           float damage, List<ChunkPos> flightChunks) {
        var level = test.getLevel();
        var pos = BlockPos.containing(start);
        var player = player(test, start);
        player.getRandom().setSeed(8137);
        var victim = target(test, start.add(9, 0, 0));
        victim.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        var stack = trident(test, 2, 3, 0);
        fire(test, player, stack, 10);
        var area = new AABB(start, start.add(16, 5, 0)).inflate(5);
        var ghosts = level.getEntitiesOfClass(SpiritTrident.class, area);
        var nativeShots = level.getEntitiesOfClass(ThrownTrident.class, area);
        test.assertTrue(ghosts.size() == 7 && nativeShots.size() == 1 && stack.getDamageValue() == 1,
                "Unexpected volley/durability: " + ghosts.size() + "/" + nativeShots.size());
        verifyOverhead(test, player, ghosts);
        test.assertTrue(ghosts.stream().map(SpiritTrident::position).distinct().count() == 7
                && ghosts.stream().map(SpiritTrident::batchId).distinct().count() == 1, "Ghosts did not use independent sockets in one batch");
        var thrown = nativeShots.get(0);
        var motion = thrown.getDeltaMovement();
        var aim = SpiritBallistics.forecast(level, player, thrown, thrown.position(), motion);
        verifyConvergingLaunch(test, ghosts, aim, motion.length());
        for (var ghost : ghosts) {
            var velocity = ghost.getDeltaMovement();
            var expectedPosition = ghost.position().add(velocity);
            var expectedVelocity = SpiritBallistics.advanceVelocity(velocity);
            test.runAfterDelay(1, () -> test.assertTrue(ghost.position().distanceToSqr(expectedPosition) < 1.0E-12
                            && ghost.getDeltaMovement().distanceToSqr(expectedVelocity) < 1.0E-12,
                    "First flight tick deviated from the launched trajectory"));
        }
        test.runAfterDelay(18, () -> {
            var waves = level.getEntitiesOfClass(Wavefront.class, area);
            test.assertTrue(waves.size() == 8 && waves.stream().allMatch(wave -> wave.medium() == medium),
                    "Wrong wave visuals: " + waves.stream().map(Wavefront::medium).toList() + ", victim health=" + victim.getHealth() + ", native age=" + nativeShots.getFirst().tickCount + ", spirits=" + ghosts.stream().map(shot -> shot.tickCount).toList());
            if (waterLayers == 1) {
                test.assertTrue(waves.stream().allMatch(wave -> wave.getY() > pos.getY() + 1),
                        "All eight wading-target impacts must be above the waterline");
            }
            near(test, victim.getHealth(), 100 - damage);
            victim.discard();
            nativeShots.forEach(ThrownTrident::discard);
            for (var chunk : flightChunks) {
                level.getChunkSource().removeRegionTicket(TicketType.PORTAL, chunk, 2, pos);
            }
            test.succeed();
        });
    }

    private static void verifyConvergingLaunch(GameTestHelper test, List<SpiritTrident> ghosts, SpiritBallistics.Aim aim, double speed) {
        var angles = new HashSet<Long>();
        for (var ghost : ghosts) {
            var velocity = ghost.getDeltaMovement();
            var ideal = SpiritBallistics.velocityTo(ghost.position(), aim, speed);
            double angle = angleDegrees(ideal, velocity);
            assertSpiritAngleAndSpeed(test, angle, speed, velocity);
            double lateralDistance = aim.point().z - ghost.getZ();
            if (Math.abs(lateralDistance) > 0.75) {
                test.assertTrue(lateralDistance * velocity.z > 0, "Side spirit lost its inward motion toward the shared aim");
            }
            angles.add(Math.round(angle * 1.0E6));
        }
        test.assertTrue(angles.size() == ghosts.size(), "Several spirits shared one sampled deviation angle");
    }

    private static double angleDegrees(Vec3 ideal, Vec3 actual) {
        return Math.toDegrees(Math.atan2(ideal.cross(actual).length(), ideal.dot(actual)));
    }

    private static void verifyOverhead(GameTestHelper test, Player owner, List<SpiritTrident> spirits) {
        long overhead = spirits.stream().filter(spirit -> spirit.getX() == owner.getX() && spirit.getZ() == owner.getZ()
                && spirit.getY() > owner.getBoundingBox().maxY + 1.1).count();
        test.assertTrue(overhead == 1, "Expected exactly one spirit directly overhead");
    }

    private static void assertSpiritAngleAndSpeed(GameTestHelper test, double angle, double speed, Vec3 actual) {
        test.assertTrue(angle >= 0.5 - 1.0E-9 && angle <= 1.5 + 1.0E-9, "Spirit deviation outside 0.5°–1.5°: " + angle);
        test.assertTrue(Math.abs(actual.length() - speed) < 1.0E-9, "Spirit deviation changed launch speed");
    }

    private static void verifyMedium(GameTestHelper test, Vec3 point, Wavefront.Medium expected) {
        var medium = Wavefront.mediumAt(test.getLevel(), BlockPos.containing(point), point.y, null);
        test.assertTrue(medium == expected, "Expected " + expected + " at " + point + ", found " + medium);
    }

    private static String label(EnchantmentInstance enchantment) {
        var key = enchantment.enchantment.unwrapKey().orElseThrow().location();
        return key.getPath() + ":" + enchantment.level + ":" + enchantment.getWeight().asInt();
    }

    private static ItemStack trident(GameTestHelper test, int wave, int spirit, int riptide) {
        var stack = Items.TRIDENT.getDefaultInstance();
        if (wave > 0) stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.WAVEBREAKER), wave);
        if (spirit > 0) stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), ModEnchantments.SPIRIT_CONJURATION), spirit);
        if (riptide > 0) stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.RIPTIDE), riptide);
        return stack;
    }

    @GameTest(template = TEMPLATE, batch = "wavebreaker_air_sector", timeoutTicks = 30)
    public static void nativeWaveDamagesTheHuskBetweenThrowerAndImpactWithoutPushingIt(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = tickingCenter(test, 293).add(-2, 0, 0);
        BlockPos roof = BlockPos.containing(start).above(6);
        for (int x = 1; x <= 4; x++) level.setBlock(roof.east(x), Blocks.STONE.defaultBlockState(), 2);
        var thrower = player(test, start);
        thrower.setYRot(90);
        fire(test, thrower, trident(test, 2, 0, 0), 10);
        thrower.setYRot(0);
        var area = new AABB(start, start).inflate(13);
        var shots = level.getEntitiesOfClass(ThrownTrident.class, area);
        test.assertTrue(shots.size() == 1, "Expected one native throw");
        var shot = shots.get(0);

        var direct = target(test, start.add(4, 0, 0));
        var frontLeft = target(test, start.add(7, 0, 2));
        var frontRight = target(test, start.add(7, 0, -2));
        var side = target(test, start.add(3.4, 0, 3.2));
        frontLeft.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        side.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        Vec3 rearPosition = start.add(1.4, 0, -1.05);
        var rear = EntityType.HUSK.create(level);
        rear.setPos(rearPosition);
        rear.setNoAi(true);
        rear.setNoGravity(true);
        rear.getAttribute(Attributes.ARMOR).setBaseValue(0);
        rear.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        level.addFreshEntity(rear);

        shot.setDeltaMovement(EAST.scale(5));
        shot.tick();
        var waves = level.getEntitiesOfClass(Wavefront.class, area);
        test.assertTrue(waves.size() == 1 && waves.get(0).medium() == Wavefront.Medium.AIR,
                "Expected a single air wave from the actual contact");
        near(test, direct.getHealth(), 92);
        for (var mob : List.of(frontLeft, frontRight, side)) near(test, mob.getHealth(), 100);
        near(test, rear.getHealth(), 20);
        test.assertTrue(!waves.get(0).inKnockbackSector(rearPosition.subtract(waves.get(0).position())),
                "Husk must be behind the impact");

        test.runAfterDelay(13, () -> {
            near(test, direct.getHealth(), 90);
            for (var mob : List.of(frontLeft, frontRight, side)) near(test, mob.getHealth(), 98);
            near(test, rear.getHealth(), 18);
            near(test, rear.position().distanceTo(rearPosition), 0);
            near(test, rear.getDeltaMovement().length(), 0);
            test.assertTrue(frontLeft.getX() > start.x + 7 || frontLeft.getDeltaMovement().x > 0,
                    "Missing forward impulse: " + frontLeft.position() + " " + frontLeft.getDeltaMovement());
            test.assertTrue(side.getZ() > start.z + 3.2 || side.getDeltaMovement().z > 0,
                    "Missing lateral impulse: " + side.position() + " " + side.getDeltaMovement());
            List.of(direct, frontLeft, frontRight, side, rear).forEach(LivingEntity::discard);
            shot.discard();
            waves.get(0).discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 30)
    public static void submergedWaveDealsFullDamageBehindItWithoutImpulse(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 center = origin(test, 242);
        BlockPos base = BlockPos.containing(center);
        for (int dy = 0; dy <= 3; dy++) {
            level.setBlock(base.above(dy), Blocks.WATER.defaultBlockState(), 2);
        }
        var front = target(test, center.add(3.5, 0, 0));
        var frontLeft = target(test, center.add(3.5, 0, 2.5));
        var side = target(test, center.add(0, 0, -3.5));
        var above = target(test, center.add(0, 4, 0));
        var rear = target(test, center.add(-4, 0, 0));
        var primary = target(test, center.add(-4, 0, 2.5));
        for (var mob : List.of(front, frontLeft, side, above)) {
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        }
        primary.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        rear.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        var wave = Wavefront.spawn(level, center, new Vec3(1, -1, 0), null, primary, UUID.randomUUID(), 2, false);
        test.assertTrue(wave != null && wave.medium() == Wavefront.Medium.SUBMERGED, "Expected a deep wave");
        test.assertTrue(wave.inKnockbackSector(new Vec3(-1, 5, 1)) && wave.inKnockbackSector(new Vec3(-1, -5, -1))
                && !wave.inKnockbackSector(new Vec3(-1.01, 5, 1)), "The two included edges must be exactly 135 degrees from forward");
        var replica = new Wavefront(ModEntityTypes.WAVEBREAKER_WAVE.get(), level);
        var packet = new net.minecraft.network.RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            wave.writeSpawnData(packet);
            replica.readSpawnData(packet);
            test.assertTrue(replica.inKnockbackSector(EAST) && !replica.inKnockbackSector(EAST.reverse()), "Spawn packet lost the heading");
        } finally {
            packet.release();
        }
        test.runAfterDelay(2, () -> {
            near(test, rear.getHealth(), 100);
            near(test, primary.getHealth(), 94);
        });
        test.runAfterDelay(13, () -> {
            for (var mob : List.of(front, frontLeft, side, above, primary, rear)) near(test, mob.getHealth(), 94);
            near(test, primary.position().distanceTo(center.add(-4, 0, 2.5)), 0);
            near(test, rear.position().distanceTo(center.add(-4, 0, 0)), 0);
            List.of(front, frontLeft, side, above, rear, primary).forEach(LivingEntity::discard);
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = "wave_rear_checks")
    public static void ghostWaveBehindImpactDoesNotSuppressOtherAttacks(GameTestHelper test) {
        var level = test.getLevel();
        var center = tickingCenter(test, 228);
        level.setBlock(BlockPos.containing(center), Blocks.WATER.defaultBlockState(), 2);
        var owner = target(test, center.add(-4, 0, 0));
        var rearPosition = center.add(-2, 0, 0);
        var rear = target(test, rearPosition);
        rear.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        var wave = Wavefront.spawn(level, center, EAST, owner.getUUID(), null, UUID.randomUUID(), 2, true);
        test.assertTrue(wave != null && wave.medium() == Wavefront.Medium.SURFACE, "Expected a surface spirit wave");
        // The medium is fixed at impact. Keep flowing water from moving the stationary target.
        level.setBlock(BlockPos.containing(center), Blocks.AIR.defaultBlockState(), 2);
        test.runAfterDelay(11, () -> {
            near(test, rear.getHealth(), 98.5);
            near(test, rear.position().distanceTo(rearPosition), 0);
            near(test, rear.getDeltaMovement().length(), 0);
            test.assertTrue(rear.hurt(level.damageSources().mobAttack(owner), 1) && rear.getDeltaMovement().x > 0,
                    "A subsequent ordinary attack must still apply vanilla knockback");
            owner.discard();
            rear.discard();
            test.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void nearVerticalNativeImpactUsesSavedLaunchYaw(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = origin(test, 262);
        BlockPos floor = BlockPos.containing(start).below();
        level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
        var player = player(test, start);
        player.setXRot(90);
        fire(test, player, trident(test, 1, 0, 0), 10);
        var area = new AABB(start, start).inflate(6);
        var shots = level.getEntitiesOfClass(ThrownTrident.class, area);
        test.assertTrue(shots.size() == 1, "No thrown trident");
        var shot = shots.get(0);
        var restored = new ThrownTrident(EntityType.TRIDENT, level);
        restored.load(shot.saveWithoutId(new CompoundTag()));
        Vec3 saved = ((VanillaTridentAccess) restored).aquaticExpansion$launchHeading();
        test.assertTrue(saved != null && saved.dot(EAST) > 0.99, "Launch yaw did not survive entity serialization");
        player.setYRot(90);
        shot.setDeltaMovement(new Vec3(-0.005, -4, 0));
        shot.tick();
        var waves = level.getEntitiesOfClass(Wavefront.class, area);
        test.assertTrue(waves.size() == 1 && waves.get(0).inKnockbackSector(EAST) && !waves.get(0).inKnockbackSector(EAST.reverse()),
                "Vertical impact ignored the yaw recorded before the player turned");
        shot.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void eachSpiritWaveUsesItsOwnIncomingFlightDirection(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 start = origin(test, 253);
        var owner = player(test, start);
        owner.setYRot(0);
        UUID batch = UUID.randomUUID();
        for (int sign : new int[]{1, -1}) {
            Vec3 lane = start.add(0, 0, sign * 3);
            Vec3 forward = EAST.scale(sign);
            level.setBlock(BlockPos.containing(lane.add(forward.scale(2))), Blocks.STONE.defaultBlockState(), 2);
            var ghost = new SpiritTrident(level, owner, batch, lane, forward.scale(3), 1, 1, 0, false);
            level.addFreshEntity(ghost);
            TridentBatches.get(level).retain(batch, ghost.getUUID(), level.getGameTime());
            ghost.tick();
            var waves = level.getEntitiesOfClass(Wavefront.class, new AABB(lane, lane).inflate(2.6));
            test.assertTrue(ghost.impacting() && waves.size() == 1 && waves.get(0).inKnockbackSector(forward)
                    && !waves.get(0).inKnockbackSector(forward.reverse()), "Spirit wave did not follow its own impact velocity");
            ghost.discard();
        }
        test.succeed();
    }

    private static void fire(GameTestHelper test, Player player, ItemStack stack, int ticks) {
        player.setItemInHand(HAND, stack);
        test.assertTrue(stack.use(test.getLevel(), player, HAND).getResult().consumesAction(), "Trident could not start charging");
        stack.releaseUsing(test.getLevel(), player, stack.getUseDuration(player) - ticks);
        player.stopUsingItem();
    }

    private static Player player(GameTestHelper test, Vec3 pos) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(pos.x, pos.y, pos.z, -90, 0);
        player.setNoGravity(true);
        return player;
    }

    private static IronGolem target(GameTestHelper test, Vec3 point) {
        var target = EntityType.IRON_GOLEM.create(test.getLevel());
        target.setPos(point);
        target.setNoAi(true);
        target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        test.getLevel().addFreshEntity(target);
        return target;
    }

    // Only chunks intersecting the test template are guaranteed to tick entities.
    private static Vec3 tickingCenter(GameTestHelper test, int y) {
        var chunk = new net.minecraft.world.level.ChunkPos(test.absolutePos(BlockPos.ZERO));
        var pos = chunk.getMiddleBlockPosition(y);
        test.assertTrue(test.getLevel().isPositionEntityTicking(pos), "Inactive test chunk " + chunk);
        return Vec3.atCenterOf(pos);
    }

    private static Vec3 origin(GameTestHelper test, int y) {
        return Vec3.atCenterOf(test.absolutePos(new BlockPos(2, 0, 2)).atY(y));
    }

    private static void near(GameTestHelper test, double actual, double expected) {
        test.assertTrue(Math.abs(actual - expected) < 1.0E-3, "Expected " + expected + ", found " + actual);
    }
}
