package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DrownedTridentDropGameTests {
    private static final int ROLLS = 20_000;

    @GameTest(template = "sea_platinum_test", batch = "drowned_trident_drops")
    public static void tridentRatesFollowEquipmentConversionAndLooting(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var source = level.damageSources().playerAttack(player);
        var ordinary = new DropProbe(EntityType.DROWNED, level);
        var converted = new DropProbe(EntityType.DROWNED, level);
        converted.load(convertedZombie(test));
        ordinary.getRandom().setSeed(281);
        converted.getRandom().setSeed(387);

        for (int looting = 0; looting <= 3; looting++) {
            var sword = new ItemStack(Items.IRON_SWORD);
            if (looting > 0) sword.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LOOTING), looting);
            player.setItemSlot(EquipmentSlot.MAINHAND, sword);
            int bonus = sample(test, ordinary, source, looting, false, 0.025 + 0.01 * looting);
            int equipment = sample(test, ordinary, source, looting, true, 0.20 + 0.05 * looting);
            for (int roll = 0; roll < 256; roll++) {
                test.assertTrue(converted.roll(source, true).isEmpty(), "Converted zombie gained bonus trident loot");
                ordinary.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                test.assertTrue(ordinary.roll(source, false).isEmpty(), "Uncredited kill dropped a bonus trident");
                ordinary.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
                test.assertTrue(ordinary.roll(source, false).isEmpty(), "Uncredited kill dropped a natural trident");
            }
            LogUtils.getLogger().info("Drowned trident rates Looting {}. Ordinary {}/{}. Held {}/{}. Converted 0/256.",
                    looting, bonus, ROLLS, equipment, ROLLS);
        }

        ordinary.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        var picked = new ItemStack(Items.TRIDENT);
        picked.setDamageValue(25);
        ordinary.pickUpTrident(new ItemEntity(level, ordinary.getX(), ordinary.getY(), ordinary.getZ(), picked));
        test.assertTrue(ordinary.getMainHandItem().is(Items.TRIDENT), "Pickup fixture did not equip the trident");
        var guaranteed = ordinary.roll(level.damageSources().generic(), false);
        test.assertTrue(guaranteed.size() == 1 && guaranteed.get(0).getDamageValue() == 25,
                "A picked trident must drop with its original durability even without player credit");
        ordinary.discard();
        converted.discard();
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "drowned_trident_drops")
    public static void drownedTridentsRespectMobLootGameRule(GameTestHelper test) {
        var level = test.getLevel();
        var area = new AABB(test.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1))).inflate(2);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var rule = level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
        boolean original = rule.get();
        try {
            for (boolean mobLoot : new boolean[]{false, true}) {
                rule.set(mobLoot, level.getServer());
                var drowned = test.spawn(EntityType.DROWNED, 1, 1, 1);
                drowned.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
                drowned.setGuaranteedDrop(EquipmentSlot.MAINHAND);
                drowned.hurt(level.damageSources().playerAttack(player), Float.MAX_VALUE);
                var drops = level.getEntitiesOfClass(ItemEntity.class, area, item -> item.getItem().is(Items.TRIDENT));
                test.assertTrue(drops.size() == (mobLoot ? 1 : 0), "Unexpected trident count for doMobLoot=" + mobLoot);
                drops.forEach(ItemEntity::discard);
                drowned.discard();
            }
        } finally {
            rule.set(original, level.getServer());
        }
        test.succeed();
    }

    private static CompoundTag convertedZombie(GameTestHelper test) {
        var zombie = test.spawn(EntityType.ZOMBIE, 2, 1, 2);
        var tag = zombie.saveWithoutId(new CompoundTag());
        tag.putInt("DrownedConversionTime", 0);
        zombie.load(tag);
        zombie.tick();
        var drowned = test.getLevel().getEntitiesOfClass(Drowned.class, zombie.getBoundingBox().inflate(0.5));
        test.assertTrue(drowned.size() == 1, "Expected a vanilla underwater conversion");
        var result = drowned.get(0).saveWithoutId(new CompoundTag());
        drowned.get(0).discard();
        zombie.discard();
        return result;
    }

    private static int sample(GameTestHelper test, DropProbe probe, DamageSource source, int looting,
                              boolean equipped, double expected) {
        int count = 0;
        int firstDamage = -1;
        boolean variedDurability = false;
        for (int roll = 0; roll < ROLLS; roll++) {
            probe.setItemSlot(EquipmentSlot.MAINHAND, equipped ? new ItemStack(Items.TRIDENT) : ItemStack.EMPTY);
            var loot = probe.roll(source, true);
            if (loot.isEmpty()) continue;
            if (loot.size() != 1) test.fail("One drowned dropped multiple tridents");
            int damage = loot.get(0).getDamageValue();
            if (damage <= 0) test.fail("Non-guaranteed trident dropped at full durability");
            if (firstDamage == -1) firstDamage = damage;
            if (damage != firstDamage) variedDurability = true;
            count++;
        }
        test.assertTrue(variedDurability, "Trident durability did not vary");
        double observed = (double) count / ROLLS;
        double tolerance = 5 * Math.sqrt(expected * (1 - expected) / ROLLS);
        test.assertTrue(Math.abs(observed - expected) <= tolerance,
                "Looting " + looting + " equipped=" + equipped + " expected " + expected + ", sampled " + observed);
        return count;
    }

    private static final class DropProbe extends Drowned {
        private DropProbe(EntityType<? extends Drowned> type, ServerLevel level) {
            super(type, level);
        }

        private List<ItemStack> roll(DamageSource source, boolean playerCredit) {
            var drops = new ArrayList<ItemEntity>();
            captureDrops(drops);
            try {
                dropCustomDeathLoot((ServerLevel) level(), source, playerCredit);
            } finally {
                captureDrops(null);
            }
            return drops.stream().map(ItemEntity::getItem).filter(item -> item.is(Items.TRIDENT)).toList();
        }

        private void pickUpTrident(ItemEntity item) {
            super.pickUpItem(item);
        }
    }
}
