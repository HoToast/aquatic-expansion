package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import aquaticexpansion.gametest.TestSupport;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FixedPrimaryDropGameTest {
    private static final List<Drop> DROPS = List.of(
            new Drop(ModEntityTypes.MACKEREL, ModItems.RAW_MACKEREL),
            new Drop(ModEntityTypes.CATFISH, ModItems.RAW_CATFISH),
            new Drop(ModEntityTypes.MARINE_ANGELFISH, ModItems.RAW_MARINE_ANGELFISH),
            new Drop(ModEntityTypes.GROUPER, ModItems.RAW_GROUPER),
            new Drop(ModEntityTypes.HAIRTAIL, ModItems.RAW_HAIRTAIL),
            new Drop(ModEntityTypes.BARRACUDA, ModItems.RAW_BARRACUDA),
            new Drop(ModEntityTypes.CUTTLEFISH, ModItems.RAW_CUTTLEFISH),
            new Drop(ModEntityTypes.SEA_URCHIN, ModItems.RAW_SEA_URCHIN),
            new Drop(ModEntityTypes.LIONFISH, ModItems.RAW_LIONFISH),
            new Drop(ModEntityTypes.SWIMMING_CRAB, ModItems.RAW_SWIMMING_CRAB),
            new Drop(ModEntityTypes.BROWN_CRAB, ModItems.RAW_BROWN_CRAB),
            new Drop(ModEntityTypes.KING_CRAB, ModItems.RAW_KING_CRAB_LEG));

    @GameTest(template = "sea_urchin_contact")
    public static void primaryEntityDropsAreFixedAtAllLootingLevels(GameTestHelper test) {
        var level = test.getLevel();
        var killer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "drop_test"));
        var pos = test.absolutePos(new BlockPos(3, 2, 3));
        killer.moveTo(Vec3.atBottomCenterOf(pos.east(2)));
        var area = new AABB(pos).inflate(1.25);

        for (Drop drop : DROPS) {
            var type = drop.type().get();
            var primary = drop.item().get();
            test.assertTrue(level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable()) != LootTable.EMPTY,
                    "Missing loaded table for " + EntityType.getKey(type));
            for (long seed : new long[]{87, 403, 7209, 19466}) {
                int baseCrabLegs = 0;
                for (int looting = 0; looting <= 3; looting++) {
                    var weapon = new ItemStack(Items.IRON_SWORD);
                    if (looting > 0) {
                        weapon.enchant(TestSupport.enchantment(level, Enchantments.LOOTING), looting);
                    }
                    killer.setItemInHand(InteractionHand.MAIN_HAND, weapon);

                    Mob mob = type.create(level);
                    mob.moveTo(Vec3.atBottomCenterOf(pos));
                    mob.setNoAi(true);
                    if (type == ModEntityTypes.KING_CRAB.get()) {
                        // Vanilla reads a saved loot seed only with an explicit table ID.
                        CompoundTag nbt = new CompoundTag();
                        mob.addAdditionalSaveData(nbt);
                        nbt.putString("DeathLootTable", type.getDefaultLootTable().location().toString());
                        nbt.putLong("DeathLootTableSeed", seed);
                        mob.readAdditionalSaveData(nbt);
                    }
                    level.addFreshEntity(mob);

                    var damage = level.damageSources().playerAttack(killer);
                    test.assertTrue(EnchantmentHelper.getEnchantmentLevel(TestSupport.enchantment(level, Enchantments.LOOTING), killer) == looting,
                            "Incorrect test looting level " + looting);
                    test.assertTrue(mob.hurt(damage, mob.getMaxHealth() * 2) && mob.isDeadOrDying(),
                            "Expected a normal lethal hit on " + EntityType.getKey(type));
                    var spawned = level.getEntitiesOfClass(ItemEntity.class, area);
                    if (type == ModEntityTypes.KING_CRAB.get()) {
                        test.assertTrue(spawned.stream().allMatch(stack -> stack.getItem().is(primary)),
                                "Snow crab must only drop legs");
                        int legs = count(spawned, primary);
                        if (looting == 0) {
                            test.assertTrue(legs >= 3 && legs <= 5, "Incorrect base crab leg count: " + legs);
                            baseCrabLegs = legs;
                        }
                        test.assertTrue(legs == baseCrabLegs + looting, "Incorrect crab leg bonus at Looting " + looting);
                    } else {
                        test.assertTrue(count(spawned, primary) == 1,
                                EntityType.getKey(type) + ", Looting " + looting + ", seed " + seed + ": expected one " + primary);
                    }
                    if (type == ModEntityTypes.CUTTLEFISH.get()) {
                        test.assertTrue(count(spawned, Items.INK_SAC) == 1, "Cuttlefish ink drop changed");
                    }
                    if (type == ModEntityTypes.CATFISH.get()) {
                        test.assertTrue(spawned.size() == 1, "Catfish dropped an extra stack");
                    }
                    spawned.forEach(ItemEntity::discard);
                    mob.discard();
                }
            }
        }
        killer.discard();
        test.succeed();
    }

    private static int count(List<ItemEntity> entities, Item item) {
        return entities.stream().map(ItemEntity::getItem).filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount).sum();
    }

    private record Drop(Supplier<? extends EntityType<? extends Mob>> type, Supplier<? extends Item> item) {
    }
}

