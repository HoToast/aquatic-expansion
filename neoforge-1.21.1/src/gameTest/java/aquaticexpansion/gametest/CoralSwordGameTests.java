package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.projectile.CoralBubbleProjectile;
import aquaticexpansion.entity.projectile.CoralWater;
import aquaticexpansion.item.CoralSwordItem;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoralSwordGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    @GameTest(template = TEMPLATE)
    public static void coralSwordsAreAvailableInTheExistingCreativeTabs(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        var aquatic = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID);
        for (var key : List.of(aquatic, CreativeModeTabs.COMBAT.location())) {
            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
            for (var sword : List.of(ModItems.CORAL_SWORD.get(), ModItems.CURSED_CORAL_SWORD.get())) {
                test.assertTrue(tab.getDisplayItems().stream().filter(stack -> stack.is(sword)).count() == 1,
                        "Sword missing or duplicated in creative tab " + key);
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralSwordsUseVanillaMeleeRulesWithoutSweeping(GameTestHelper test) {
        var level = test.getLevel();
        var origin = origin(test, 108);
        var player = player(test, origin);
        var victim = pig(test, origin, 3.25, 0, 0.5);
        var neighbor = pig(test, origin, 3.25, 0, 1.25);
        for (var sword : List.of(ModItems.CORAL_SWORD.get(), ModItems.CURSED_CORAL_SWORD.get())) {
            var stack = sword.getDefaultInstance();
            stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.SHARPNESS), 1);
            stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), 3);
            player.setItemInHand(MAIN, stack);
            float base = sword == ModItems.CORAL_SWORD.get() ? 5.5F : 7.0F;
            test.assertTrue(stack.getMaxDamage() == (base == 5.5F ? 232 : 567)
                            && !stack.canPerformAction(ItemAbilities.SWORD_SWEEP), "Invalid durability or sweep action");
            advance(player, 12);
            near(test, player.getAttributeValue(Attributes.ATTACK_DAMAGE), base);
            near(test, player.getAttributeValue(Attributes.ATTACK_SPEED), 2);
            near(test, player.getCurrentItemAttackStrengthDelay(), 10);

            clearColumn(test, origin.offset(1, 0, 0));
            set(test, origin.offset(1, 0, 0), Blocks.WATER);
            near(test, hit(player, victim), base + 1); // Feet wet, eyes dry.
            set(test, origin.offset(1, 1, 0), Blocks.WATER);
            advance(player, 11);
            near(test, hit(player, victim), 2 * base + 1);
            advance(player, 11);
            near(test, hit(player, victim), 2 * base + 1);

            victim.getAttribute(Attributes.ARMOR).setBaseValue(15);
            victim.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(4);
            advance(player, 11);
            near(test, hit(player, victim), CombatRules.getDamageAfterAbsorb(victim, 2 * base + 1, player.damageSources().playerAttack(player), 15, 4));
            victim.getAttribute(Attributes.ARMOR).setBaseValue(0);
            victim.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);

            clearColumn(test, origin.offset(1, 0, 0));
            advance(player, 11);
            player.setOnGround(false);
            player.fallDistance = 1;
            victim.setHealth(40);
            victim.invulnerableTime = 0;
            player.attack(victim);
            near(test, 40 - victim.getHealth(), 1.5 * base + 1);
            advance(player, 4);
            double cooldown = player.getAttackStrengthScale(0.5F);
            near(test, hit(player, victim), base * (0.2 + cooldown * cooldown * 0.8) + cooldown);
            near(test, neighbor.getHealth(), 40);
        }
        var vanilla = Items.IRON_SWORD.getDefaultInstance();
        player.setItemInHand(MAIN, vanilla);
        advance(player, 12);
        hit(player, victim);
        test.assertTrue(neighbor.getHealth() < 40, "Vanilla sword must still sweep");
        victim.discard();
        neighbor.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralSwordsKeepEnchantmentsAndOnlyMergeWithThemselves(GameTestHelper test) {
        var player = aquaticexpansion.gametest.TestSupport.survivalPlayer(test.getLevel());
        for (var sword : List.of(ModItems.CORAL_SWORD.get(), ModItems.CURSED_CORAL_SWORD.get())) {
            var stack = sword.getDefaultInstance();
            for (var enchantment : List.of(Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS,
                    Enchantments.KNOCKBACK, Enchantments.FIRE_ASPECT, Enchantments.LOOTING,
                    Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.VANISHING_CURSE)) {
                test.assertTrue(stack.supportsEnchantment(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), enchantment)), "Unexpected unsupported enchantment " + enchantment);
            }
            test.assertTrue(!stack.isPrimaryItemFor(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE)), "Sweeping is accepted by the table");
            var anvil = new AnvilMenu(0, player.getInventory());
            player.experienceLevel = 30;
            stack.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.MENDING), 1);
            stack.setDamageValue(80);
            anvil.getSlot(0).set(stack);
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.SWEEPING_EDGE), 3)));
            test.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Anvil accepted Sweeping Edge");
            var other = sword == ModItems.CORAL_SWORD.get() ? ModItems.CURSED_CORAL_SWORD.get() : ModItems.CORAL_SWORD.get();
            for (var invalid : List.of(other, Items.TUBE_CORAL, Items.FIRE_CORAL_FAN, Items.BRAIN_CORAL_BLOCK,
                    Items.DEAD_FIRE_CORAL, ModItems.SEA_PLATINUM_INGOT.get(), Items.IRON_INGOT, Items.DIAMOND)) {
                anvil.getSlot(1).set(invalid.getDefaultInstance());
                test.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Unexpected ordinary repair material " + invalid);
            }
            var copy = sword.getDefaultInstance();
            copy.setDamageValue(copy.getMaxDamage() - 25);
            copy.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.UNBREAKING), 1);
            anvil.getSlot(1).set(copy);
            var merged = anvil.getSlot(2).getItem();
            test.assertTrue(merged.is(sword) && merged.getDamageValue() < 55
                            && merged.getEnchantmentLevel(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.UNBREAKING)) == 1
                            && merged.getEnchantmentLevel(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.MENDING)) == 1,
                    "Same-sword repair must use the equipment-merge path");
            player.setItemInHand(MAIN, stack);
            player.takeXpDelay = 0;
            new ExperienceOrb(test.getLevel(), player.getX(), player.getY(), player.getZ(), 5).playerTouch(player);
            near(test, stack.getDamageValue(), 70);
            var durable = sword.getDefaultInstance();
            durable.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.UNBREAKING), 3);
            for (int i = 0; i < 50; i++) durable.hurtAndBreak(1, test.getLevel(), (net.minecraft.server.level.ServerPlayer) null, item -> {});
            test.assertTrue(durable.getDamageValue() < 50, "Unbreaking did not reduce durability loss");
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void cursedCoralSwordChargesAndReleasesExactlyOnce(GameTestHelper test) {
        var level = test.getLevel();
        var origin = origin(test, 124);
        var player = player(test, origin);
        var sword = ModItems.CURSED_CORAL_SWORD.get();
        var stack = sword.getDefaultInstance();
        clearColumn(test, origin.offset(1, 0, 0));
        set(test, origin.offset(1, 4, 0), Blocks.STONE);
        player.setItemInHand(MAIN, stack);
        test.assertTrue(!sword.use(level, player, MAIN).getResult().consumesAction(), "Dry land started charging");
        fillWater(test, origin, 0, 4, 0, 3, 0, 0);
        var plain = ModItems.CORAL_SWORD.get();
        player.setItemInHand(MAIN, plain.getDefaultInstance());
        test.assertTrue(!plain.use(level, player, MAIN).getResult().consumesAction(), "Plain sword could charge");
        player.setItemInHand(MAIN, stack);
        sword.use(level, player, MAIN);
        advance(player, 19);
        player.releaseUsingItem();
        test.assertTrue(shots(test, origin).isEmpty() && stack.getDamageValue() == 0
                && !player.getCooldowns().isOnCooldown(sword), "Short charge consumed resources");

        sword.use(level, player, MAIN);
        advance(player, 21);
        player.setItemInHand(MAIN, sword.getDefaultInstance());
        player.releaseUsingItem();
        test.assertTrue(shots(test, origin).isEmpty() && stack.getDamageValue() == 0, "Replaced stack released a charge");

        player.setItemInHand(MAIN, stack);
        sword.use(level, player, MAIN);
        advance(player, 20);
        set(test, origin.offset(1, 1, 0), Blocks.AIR);
        advance(player, 1);
        test.assertTrue(!player.isUsingItem() && shots(test, origin).isEmpty() && stack.getDamageValue() == 0,
                "Leaving the water did not cancel");
        set(test, origin.offset(1, 1, 0), Blocks.WATER);
        sword.use(level, player, MAIN);
        advance(player, 20);
        test.assertTrue(shots(test, origin).isEmpty() && stack.getDamageValue() == 0 && player.isUsingItem(),
                "Reached full charge before release");
        advance(player, 25);
        player.releaseUsingItem();
        var shots = shots(test, origin);
        test.assertTrue(shots.size() == 1 && shots.get(0).getOwner() == player
                        && stack.getDamageValue() == 1 && player.getCooldowns().isOnCooldown(sword),
                "Releasing did not spawn exactly one owner-attributed shot and deduct one durability");
        shots.forEach(CoralBubbleProjectile::discard);
        player.setItemInHand(OFF, sword.getDefaultInstance());
        var target = pig(test, origin, 3.25, 0, 0.5);
        test.assertTrue(hit(player, target) > 0, "Skill cooldown blocked a normal attack");
        target.discard();
        advance(player, 29);
        test.assertTrue(!sword.use(level, player, OFF).getResult().consumesAction(), "A different offhand stack bypassed cooldown");
        advance(player, 1);
        test.assertTrue(sword.use(level, player, OFF).getResult().consumesAction(), "Cooldown did not end at 30 ticks");
        var offhand = player.getOffhandItem();
        advance(player, 20);
        player.setItemInHand(OFF, ItemStack.EMPTY);
        player.releaseUsingItem();
        test.assertTrue(shots(test, origin).isEmpty() && offhand.getDamageValue() == 0, "Removed sword released a charge");
        player.setItemInHand(OFF, offhand);
        sword.use(level, player, OFF);
        advance(player, 20);
        player.setHealth(0);
        player.releaseUsingItem();
        test.assertTrue(shots(test, origin).isEmpty() && offhand.getDamageValue() == 0
                && !player.getCooldowns().isOnCooldown(sword), "Dead player released a charge or consumed resources");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralBubblesTraceWetSpaceAndExactRange(GameTestHelper test) {
        var origin = origin(test, 140);
        var player = player(test, origin);
        for (int x = 1; x <= 44; x++) set(test, origin.offset(x, 4, 0), Blocks.STONE);
        fillWater(test, origin, 1, 44, 0, 1, 0, 0);
        Vec3 start = point(origin, 1.5, 0.45, 0.5);
        var shot = bubble(test, player, start, EAST);
        test.assertTrue(shot.shouldRenderAtSqrDistance(40 * 40), "Column culled before reaching full range");
        for (int tick = 1; tick <= 40; tick++) {
            shot.tick();
            near(test, shot.getX(), start.x + tick);
            near(test, shot.getY(), start.y);
            near(test, shot.getZ(), start.z);
            test.assertTrue(shot.isRemoved() == (tick == 40), "Wrong flight lifetime at " + tick);
        }

        // Fire back toward the loaded test area so the server tracks both targets.
        var distant = pig(test, origin, 4.5, 0, 0.5);
        var beyond = pig(test, origin, 1.5, 0, 0.5);
        shot = bubble(test, player, point(origin, 43.5, 0.45, 0.5), EAST.reverse());
        for (int tick = 0; tick < 40 && !shot.isRemoved(); tick++) shot.tick();
        near(test, shot.getX(), origin.getX() + 3.5);
        near(test, distant.getHealth(), 30);
        near(test, beyond.getHealth(), 40);
        distant.discard();
        beyond.discard();

        set(test, origin.offset(3, 0, 0), Blocks.AIR);
        shot = bubble(test, player, start, EAST);
        shot.tick();
        shot.tick();
        test.assertTrue(shot.isRemoved(), "Dry gap did not stop the shot");
        near(test, shot.getX(), origin.getX() + 3);
        set(test, origin.offset(2, 1, 0), Blocks.AIR);
        shot = bubble(test, player, point(origin, 2.5, 0.2, 0.5), new Vec3(0, 1, 0));
        shot.tick();
        test.assertTrue(shot.isRemoved(), "Breaking the water surface in clear weather did not stop the shot");
        near(test, shot.getY(), origin.getY() + 8.0 / 9.0);
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralBubblesHitDistantTargetsInTheSameLoadedChunk(GameTestHelper test) {
        // A vertical lane keeps both targets in the GameTest's active chunk.
        var origin = origin(test, 220);
        fillWater(test, origin, 1, 1, 0, 44, 0, 0);
        var distant = pig(test, origin, 1.5, 40, 0.5);
        var beyond = pig(test, origin, 1.5, 42, 0.5);
        test.assertTrue(test.getLevel().getEntitiesOfClass(Pig.class, distant.getBoundingBox()).contains(distant),
                "Target is absent from entity queries at " + distant.blockPosition());
        var shot = bubble(test, player(test, origin), point(origin, 1.5, 0.5, 0.5), new Vec3(0, 1, 0));
        for (int tick = 0; tick < 40 && !shot.isRemoved(); tick++) shot.tick();
        near(test, shot.getY(), origin.getY() + 40.5);
        near(test, distant.getHealth(), 30);
        near(test, beyond.getHealth(), 40);
        distant.discard();
        beyond.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralBubblesPierceWetTargetsAndBlockDryOrOccludedHits(GameTestHelper test) {
        var origin = origin(test, 156);
        var player = player(test, origin);
        fillWater(test, origin, 1, 15, 0, 2, 0, 0);
        set(test, origin.offset(5, 4, 1), Blocks.STONE);
        var sword = ModItems.CURSED_CORAL_SWORD.get().getDefaultInstance();
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.SHARPNESS), 5);
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.SMITE), 5);
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.BANE_OF_ARTHROPODS), 5);
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.FIRE_ASPECT), 2);
        sword.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOOTING), 3);
        player.setItemInHand(MAIN, sword);
        var first = pig(test, origin, 3.5, 0, 0.5);
        var second = pig(test, origin, 5.5, 0, 0.5);
        var protectedPig = pig(test, origin, 7.5, 0, 0.5);
        var dry = pig(test, origin, 5.5, 0, 1.75);
        var behind = pig(test, origin, 10.4, 0, 0.5);
        first.getAttribute(Attributes.ARMOR).setBaseValue(20);
        first.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(8);
        protectedPig.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 0));
        var chest = Items.IRON_CHESTPLATE.getDefaultInstance();
        chest.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.PROTECTION), 4);
        protectedPig.setItemSlot(EquipmentSlot.CHEST, chest);
        var sourceBlock = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true);
        test.getLevel().setBlock(origin.offset(9, 0, 0), sourceBlock, 2);
        var shot = bubble(test, player, point(origin, 1.5, 0.4, 0.5), EAST);
        for (int i = 0; i < 10 && !shot.isRemoved(); i++) {
            first.invulnerableTime = 0;
            second.invulnerableTime = 0;
            shot.tick();
        }
        near(test, first.getHealth(), 30);
        near(test, second.getHealth(), 30);
        near(test, protectedPig.getHealth(), 40 - 10 * 0.8 * 0.84);
        near(test, dry.getHealth(), 40);
        near(test, behind.getHealth(), 40);
        near(test, player.getHealth(), 20);
        test.assertTrue(shot.isRemoved() && first.getAirSupply() == first.getMaxAirSupply() && !first.isOnFire(),
                "Skill ignored the slab or applied forbidden effects");
        var source = first.getLastDamageSource();
        test.assertTrue(source != null && source.is(CoralBubbleProjectile.DAMAGE_TYPE)
                        && source.is(DamageTypeTags.BYPASSES_ARMOR) && !source.is(DamageTypeTags.BYPASSES_EFFECTS)
                        && source.getEntity() == player && net.neoforged.neoforge.event.EventHooks.getEntityLootEnchantmentLevel(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOOTING), 3, new net.minecraft.world.level.storage.loot.LootContext.Builder(new net.minecraft.world.level.storage.loot.LootParams.Builder(test.getLevel()).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, first).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, first.position()).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, source).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY)).create(java.util.Optional.empty())) == 0,
                "Wrong magic damage tags, owner, or looting");
        for (var pig : List.of(first, second, protectedPig, dry, behind)) pig.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralBubblesAcceptRealRainAndStopUnderRoofs(GameTestHelper test) {
        var level = test.getLevel();
        var origin = origin(test, 172);
        var player = player(test, origin);
        var sword = ModItems.CURSED_CORAL_SWORD.get();
        player.setItemInHand(MAIN, sword.getDefaultInstance());
        for (int x = 1; x <= 5; x++) {
            clearColumn(test, origin.offset(x, 0, 0));
            set(test, origin.offset(x, 3, 0), Blocks.AIR);
        }
        float rain = level.getRainLevel(1);
        level.setRainLevel(1);
        try {
            biome(test, origin, Biomes.PLAINS);
            test.assertTrue(sword.use(level, player, MAIN).getResult().consumesAction(), "Exposed rain must allow charging");
            player.stopUsingItem();
            var victim = pig(test, origin, 3.5, 0, 0.5);
            advance(player, 12);
            near(test, hit(player, victim), 7);
            victim.discard();
            set(test, origin.offset(1, 3, 0), Blocks.STONE);
            test.assertTrue(!sword.use(level, player, MAIN).getResult().consumesAction(), "Roof did not prevent charging");
            set(test, origin.offset(1, 3, 0), Blocks.AIR);
            biome(test, origin, Biomes.DESERT);
            test.assertTrue(!sword.use(level, player, MAIN).getResult().consumesAction(), "Dry biome allowed charging");
            biome(test, origin, Biomes.SNOWY_PLAINS);
            test.assertTrue(!sword.use(level, player, MAIN).getResult().consumesAction(), "Snow allowed charging");
            biome(test, origin, Biomes.PLAINS);

            fillWater(test, origin, 2, 3, 0, 0, 0, 0);
            var shot = bubble(test, player, point(origin, 1.5, 0.45, 0.5), EAST);
            for (int i = 0; i < 3; i++) shot.tick();
            test.assertTrue(!shot.isRemoved() && CoralWater.isWet(level, shot.position()), "Rain-water-rain crossing failed");
            set(test, origin.offset(5, 3, 0), Blocks.STONE);
            shot.tick();
            test.assertTrue(shot.isRemoved(), "Rain shot traveled beneath a roof");
            near(test, shot.getX(), origin.getX() + 5);

            int beforeRelease = player.getMainHandItem().getDamageValue();
            test.assertTrue(sword.use(level, player, MAIN).getResult().consumesAction(), "Rain charge could not restart");
            advance(player, 20);
            player.releaseUsingItem();
            var released = shots(test, origin);
            test.assertTrue(released.size() == 1 && player.getMainHandItem().getDamageValue() == beforeRelease + 1,
                    "A full outdoor rain charge did not release exactly once");
            released.forEach(CoralBubbleProjectile::discard);
        } finally {
            level.setRainLevel(rain);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralBubblesUseACircularHitRadiusWithoutAPiercingCap(GameTestHelper test) {
        var origin = origin(test, 188);
        var player = player(test, origin);
        fillWater(test, origin, 1, 21, 0, 2, -1, 2);
        var targets = new java.util.ArrayList<Pig>();
        for (int i = 0; i < 6; i++) targets.add(pig(test, origin, 4.5 + 2 * i, 0, 0.5));
        var withinRadius = pig(test, origin, 16.5, 0, 0.5 + 0.45 + 1.24);
        var outsideRadius = pig(test, origin, 18.5, 0, 0.5 + 0.45 + 1.26);
        var outsideRoundCorner = pig(test, origin, 20.5, 1.3, 0.5 + 0.45 + 0.9);
        var shot = bubble(test, player, point(origin, 1.5, 0.4, 0.5), EAST);
        while (!shot.isRemoved()) shot.tick();
        for (var target : targets) {
            near(test, target.getHealth(), 30);
            target.discard();
        }
        near(test, withinRadius.getHealth(), 30);
        near(test, outsideRadius.getHealth(), 40);
        near(test, outsideRoundCorner.getHealth(), 40);
        withinRadius.discard();
        outsideRadius.discard();
        outsideRoundCorner.discard();
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coralBubbleRespectsTheScoreboardFriendlyFireRule(GameTestHelper test) {
        var origin = origin(test, 204);
        var player = player(test, origin);
        fillWater(test, origin, 1, 6, 0, 1, 0, 0);
        var victim = pig(test, origin, 3.5, 0, 0.5);
        var scoreboard = test.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("coral_skill_test");
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        scoreboard.addPlayerToTeam(victim.getScoreboardName(), team);
        var start = point(origin, 1.5, 0.4, 0.5);
        try {
            team.setAllowFriendlyFire(false);
            var shot = bubble(test, player, start, EAST);
            for (int tick = 0; tick < 4; tick++) shot.tick();
            near(test, victim.getHealth(), 40);
            shot.discard();
            team.setAllowFriendlyFire(true);
            shot = bubble(test, player, start, EAST);
            for (int tick = 0; tick < 4; tick++) shot.tick();
            near(test, victim.getHealth(), 30);
            shot.discard();
        } finally {
            scoreboard.removePlayerTeam(team);
            victim.discard();
        }
        test.succeed();
    }

    private static float hit(Player player, Pig target) {
        target.setHealth(40);
        target.invulnerableTime = 0;
        player.setSprinting(false);
        player.fallDistance = 0;
        player.setOnGround(true);
        player.attack(target);
        return 40 - target.getHealth();
    }

    private static void advance(Player player, int ticks) {
        for (int i = 0; i < ticks; i++) ((net.minecraft.server.level.ServerPlayer) player).doTick();
    }

    private static Player player(GameTestHelper test, BlockPos origin) {
        var player = aquaticexpansion.gametest.TestSupport.survivalPlayer(test.getLevel());
        Vec3 pos = point(origin, 1.5, 0, 0.5);
        player.moveTo(pos.x, pos.y, pos.z, -90, 0);
        player.setNoGravity(true);
        return player;
    }

    private static Pig pig(GameTestHelper test, BlockPos origin, double x, double y, double z) {
        var pig = EntityType.PIG.create(test.getLevel());
        Vec3 pos = point(origin, x, y, z);
        pig.setPos(pos);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        pig.setHealth(40);
        test.getLevel().addFreshEntity(pig);
        return pig;
    }

    private static CoralBubbleProjectile bubble(GameTestHelper test, Player player, Vec3 start, Vec3 aim) {
        var shot = new CoralBubbleProjectile(test.getLevel(), player, OFF);
        shot.setPos(start);
        shot.setDeltaMovement(aim);
        test.getLevel().addFreshEntity(shot);
        return shot;
    }

    private static List<CoralBubbleProjectile> shots(GameTestHelper test, BlockPos origin) {
        return test.getLevel().getEntitiesOfClass(CoralBubbleProjectile.class, new AABB(origin).inflate(4));
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        return test.absolutePos(new BlockPos(2, 1, 2)).atY(height);
    }

    private static Vec3 point(BlockPos origin, double x, double y, double z) {
        return Vec3.atLowerCornerOf(origin).add(x, y, z);
    }

    private static void clearColumn(GameTestHelper test, BlockPos p) {
        set(test, p, Blocks.AIR);
        set(test, p.above(), Blocks.AIR);
    }

    private static void fillWater(GameTestHelper test, BlockPos p, int fromX, int toX, int fromY, int toY, int fromZ, int toZ) {
        for (BlockPos pos : BlockPos.betweenClosed(p.offset(fromX, fromY, fromZ), p.offset(toX, toY, toZ))) {
            set(test, pos, Blocks.WATER);
        }
    }

    private static void set(GameTestHelper test, BlockPos p, net.minecraft.world.level.block.Block block) {
        test.getLevel().setBlock(p, block.defaultBlockState(), 2);
    }

    @SuppressWarnings("unchecked")
    private static void biome(GameTestHelper test, BlockPos p, ResourceKey<Biome> key) {
        var level = test.getLevel();
        var holder = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        int qx = QuartPos.fromBlock(p.getX());
        int qy = QuartPos.fromBlock(p.getY());
        int qz = QuartPos.fromBlock(p.getZ());
        for (int x = qx - 1; x < qx + 3; x++) {
            for (int z = qz - 1; z < qz + 2; z++) {
                var chunk = level.getChunk(QuartPos.toSection(x), QuartPos.toSection(z));
                for (int y = qy - 1; y <= qy + 1; y++) {
                    var section = chunk.getSection(chunk.getSectionIndex(QuartPos.toBlock(y)));
                    var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
                    biomes.set(x & 3, y & 3, z & 3, holder);
                }
            }
        }
    }

    private static void near(GameTestHelper test, double actual, double expected) {
        test.assertTrue(Math.abs(expected - actual) < 0.001, "Expected " + expected + ", got " + actual);
    }
}

