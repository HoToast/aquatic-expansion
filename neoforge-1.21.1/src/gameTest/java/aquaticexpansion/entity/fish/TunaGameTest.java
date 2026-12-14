package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TunaGameTest {
    private static final String TANK = "sea_urchin_contact";

    @GameTest(template = TANK, batch = "tuna_aquarium", timeoutTicks = 635)
    public static void tunaSteaksCookInAllFourCookers(GameTestHelper test) {
        SeaBreamGameTest.checkCookers(test, ModItems.RAW_TUNA_STEAK.get(), ModItems.COOKED_TUNA_STEAK.get());
    }

    @GameTest(template = TANK, batch = "tuna_aquarium")
    public static void tunaStatsDietLootAndFood(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.TUNA.get();
        var fish = type.create(level);
        test.assertTrue(type.getCategory() == MobCategory.WATER_AMBIENT && fish.getMaxHealth() == 24
                && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.9
                && fish.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) == 6, "Incorrect tuna stats");
        var diet = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, "tuna_prey"));
        var prey = BuiltInRegistries.ENTITY_TYPE.stream().filter(t -> t.is(diet)).collect(Collectors.toSet());
        test.assertTrue(prey.equals(Set.of(EntityType.COD, EntityType.SQUID, ModEntityTypes.MACKEREL.get(),
                ModEntityTypes.SKIPJACK_TUNA.get(), ModEntityTypes.SEA_BREAM.get(), ModEntityTypes.CUTTLEFISH.get())),
                "Unexpected tuna diet " + prey);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "tuna_test"));
        for (var item : List.of(Items.WATER_BUCKET, ModItems.FISH_FOOD.get())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            test.assertTrue(!fish.interact(player, InteractionHand.MAIN_HAND).consumesAction()
                    && player.getMainHandItem().is(item) && !fish.isRemoved(), "Unauthorised interaction " + item);
        }
        var raw = ModItems.RAW_TUNA_STEAK.get();
        var cooked = ModItems.COOKED_TUNA_STEAK.get();
        var rawTag = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "foods/raw_fish"));
        var cookedTag = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "foods/cooked_fish"));
        var breeding = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(
                AquaticExpansion.MOD_ID, "fish_meat_breeding"));
        for (var item : List.of(raw, cooked)) {
            var stack = new ItemStack(item);
            test.assertTrue(stack.is(rawTag) == (item == raw) && stack.is(cookedTag) == (item == cooked)
                    && !stack.is(breeding) && stack.getMaxStackSize() == 64, "Wrong food tags or stack for " + item);
            var stats = player.getFoodData();
            stats.setFoodLevel(10);
            stats.setSaturation(0);
            stack.finishUsingItem(level, player);
            test.assertTrue(stats.getFoodLevel() == (item == raw ? 14 : 18)
                    && Math.abs(stats.getSaturationLevel() - (item == raw ? 1.6F : 12.8F)) < 0.001F
                    && player.getActiveEffects().isEmpty(), "Wrong food recovery for " + item);
        }
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player).create(LootContextParamSets.ENTITY);
        var table = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable());
        for (int i = 0; i <= 3; i++) {
            var tool = new ItemStack(Items.IRON_SWORD);
            if (i > 0) tool.enchant(aquaticexpansion.gametest.TestSupport.enchantment(level, Enchantments.LOOTING), i);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            int min = 99, max = 0;
            for (int seed = 1; seed <= 128; seed++) {
                var loot = table.getRandomItems(params, seed * 104729L);
                test.assertTrue(loot.size() == 1 && loot.get(0).is(raw), "Tuna must only drop raw steaks");
                min = Math.min(min, loot.get(0).getCount());
                max = Math.max(max, loot.get(0).getCount());
            }
            test.assertTrue(min == 3 && max == 5 + i, "Looting " + i + " yielded " + min + ".." + max);
        }
        test.succeed();
    }

    @GameTest(template = TANK, batch = "tuna_hunts", timeoutTicks = 100)
    public static void tunaHuntsOnlyItsSixPreyAndBitesOnClosure(GameTestHelper test) {
        tank(test);
        var tuna = test.spawn(ModEntityTypes.TUNA.get(), 6.5F, 3, 3.0F);
        tuna.setNoAi(true);
        tuna.setNoGravity(true);
        var hunt = goal(tuna, 2);
        int index = 0;
        for (EntityType<? extends Mob> type : List.of(EntityType.COD, EntityType.SQUID,
                ModEntityTypes.MACKEREL.get(), ModEntityTypes.SKIPJACK_TUNA.get(),
                ModEntityTypes.SEA_BREAM.get(), ModEntityTypes.CUTTLEFISH.get())) {
            // Each hunter has its own search and kill clocks. Reuse the same isolated pool in sequence.
            int start = 4 + 10 * index++;
            test.runAtTickTime(start, () -> {
                var hunter = test.spawn(ModEntityTypes.TUNA.get(), 4.5F, 3, 3.0F);
                hunter.setNoAi(true);
                hunter.setNoGravity(true);
                var victim = test.spawnWithNoFreeWill(type, 4.5F, 3, 4.3F);
                victim.setNoGravity(true);
                var goal = goal(hunter, 2);
                test.runAtTickTime(start + 2, () -> prime(test, hunter, goal));
                test.runAtTickTime(start + 3, () -> {
                    acquire(test, hunter, goal, victim);
                    hunter.setYRot(0);
                    goal.tick();
                });
                float hp = victim.getHealth();
                test.runAtTickTime(start + 7, () -> {
                    goal.tick();
                    test.assertTrue(victim.getHealth() == hp, "Hit before closure: " + type);
                });
                test.runAtTickTime(start + 8, () -> {
                    goal.tick();
                    test.assertTrue(victim.getHealth() == Math.max(0, hp - 6), "Missed bite: " + type);
                    if (victim.isDeadOrDying()) {
                        var level = test.getLevel();
                        var saved = hunter.saveWithoutId(new CompoundTag());
                        var restored = ModEntityTypes.TUNA.get().create(level);
                        restored.load(saved);
                        long deadline = restored.saveWithoutId(new CompoundTag()).getLong("PredationCooldownUntil");
                        test.assertTrue(deadline == level.getGameTime() + 1200, "Kill cooldown lost on reload");
                    }
                    hunter.discard();
                    victim.discard();
                });
            });
        }
        var salmon = test.spawnWithNoFreeWill(EntityType.SALMON, 6.5F, 3, 4.5F);
        test.runAtTickTime(2, () -> prime(test, tuna, hunt));
        test.runAtTickTime(3, () -> {
            tuna.getRandom().setSeed(4096);
            test.assertTrue(!hunt.canUse(), "Hunted salmon");
            tuna.discard();
            salmon.discard();
        });
        test.runAtTickTime(64, test::succeed);
    }

    @GameTest(template = TANK, batch = "tuna_flight", timeoutTicks = 155)
    public static void cooldownAndInjuryInterruptTheBite(GameTestHelper test) {
        tank(test);
        var tuna = test.spawn(ModEntityTypes.TUNA.get(), 5.5F, 3, 3.0F);
        tuna.setNoAi(true);
        tuna.setNoGravity(true);
        var prey = test.spawnWithNoFreeWill(EntityType.COD, 5.5F, 3, 4.3F);
        prey.setNoGravity(true);
        prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(24);
        prey.setHealth(24);
        var hunt = goal(tuna, 2);
        var flee = goal(tuna, 0);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        test.runAtTickTime(2, () -> prime(test, tuna, hunt));
        for (int i = 3; i <= 44; i++) {
            int tick = i;
            test.runAtTickTime(i, () -> {
                prey.setPos(tuna.position().add(0, 0, 1.3));
                prey.setDeltaMovement(Vec3.ZERO);
                prey.invulnerableTime = 0;
                // GameTest doesn't guarantee ordering between separate callbacks on the same tick.
                if (tick == 3) {
                    acquire(test, tuna, hunt, prey);
                    tuna.setYRot(0);
                }
                hunt.tick();
                test.assertTrue(prey.getHealth() == (tick < 8 ? 24 : tick < 28 ? 18 : 12),
                        "Wrong bite cadence at " + tick + ", remaining HP " + prey.getHealth());
            });
        }
        test.runAtTickTime(45, () -> {
            player.setPos(tuna.position().add(0, 0, 2));
            test.assertTrue(tuna.hurt(tuna.damageSources().playerAttack(player), 1)
                    && tuna.getTarget() == null && !hunt.canContinueToUse() && flee.canUse(), "No interruption");
            hunt.stop();
            flee.start();
            flee.tick();
            test.assertTrue(tuna.motion() == Tuna.Motion.FLEE, "No escape state");
        });
        test.runAtTickTime(144, () -> test.assertTrue(flee.canUse() && prey.getHealth() == 12,
                "Short escape or uncancelled attack"));
        test.runAtTickTime(145, () -> {
            test.assertTrue(!flee.canUse(), "Flight lasted longer than 100 ticks");
            flee.stop();
            test.assertTrue(tuna.motion() == Tuna.Motion.SWIM && tuna.getTarget() == null
                    && tuna.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.9, "Speed or target leaked");
            test.succeed();
        });
    }

    private static void tank(GameTestHelper test) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(12, 6, 8))) {
            boolean wall = pos.getY() == 1 || pos.getX() == 0 || pos.getX() == 12 || pos.getZ() == 0 || pos.getZ() == 8;
            test.setBlock(pos, wall ? Blocks.STONE : Blocks.WATER);
        }
    }

    private static Goal goal(Tuna tuna, int priority) {
        return tuna.goalSelector.getAvailableGoals().stream().filter(g -> g.getPriority() == priority)
                .findFirst().orElseThrow().getGoal();
    }

    private static void prime(GameTestHelper test, Tuna tuna, Goal hunt) {
        tuna.getRandom().setSeed(1950); // deterministic one-tick initial search delay
        test.assertTrue(!hunt.canUse(), "Missing search interval");
    }

    private static void acquire(GameTestHelper test, Tuna tuna, Goal hunt, Mob prey) {
        tuna.getRandom().setSeed(4096);
        test.assertTrue(hunt.canUse(), "No valid prey: " + prey.getType());
        hunt.start();
        test.assertTrue(tuna.getTarget() == prey && tuna.motion() == Tuna.Motion.PREDATE, "Wrong target");
    }
}
