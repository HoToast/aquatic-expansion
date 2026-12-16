package aquaticexpansion.item;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.OceanPressure;
import aquaticexpansion.entity.projectile.DragonFangArrow;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DrakeEquipmentGameTest {
    private static final String ROOM = "sea_platinum_test";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;

    @GameTest(template = ROOM, batch = "drake_equipment_recipes")
    public static void craftRecipesAndArmorStatsMatchTheDesign(GameTestHelper test) {
        var level = test.getLevel();
        var gear = armor();
        int[] requirements = {5, 8, 7, 4};
        int totalArmor = 0;
        for (int i = 0; i < gear.size(); i++) {
            var item = gear.get(i);
            var material = item.getMaterial();
            var type = item.getType();
            var recipe = shaped(test, "drakeskin_" + type.getName());
            test.assertTrue(recipe.getResultItem(level.registryAccess()).is(item)
                            && recipe.getResultItem(level.registryAccess()).getCount() == 1
                            && recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty()).count() == requirements[i]
                            && recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty())
                            .allMatch(ingredient -> ingredient.test(ModItems.SEA_DRAKE_HIDE.get().getDefaultInstance())),
                    "Incorrect drakeskin crafting recipe for " + type);
            test.assertTrue(item.getDefense() == ArmorMaterials.IRON.value().getDefense(type)
                            && item.getDefaultInstance().getMaxDamage() == type.getDurability(15)
                            && item.getToughness() == 0.0F && material.value().knockbackResistance() == 0.0F
                            && item.getEnchantmentValue() == ArmorMaterials.IRON.value().enchantmentValue()
                            && material.value().equipSound() == SoundEvents.ARMOR_EQUIP_LEATHER
                            && item.isValidRepairItem(item.getDefaultInstance(), ModItems.SEA_DRAKE_HIDE.get().getDefaultInstance()),
                    "Incorrect drakeskin armor stats, equip sound or repair ingredient");
            totalArmor += item.getDefense();
        }
        test.assertTrue(totalArmor == 15, "The armor set must have 15 total defense");
        var arrows = shaped(test, "dragon_fang_arrow");
        var result = arrows.getResultItem(level.registryAccess());
        var inputs = List.of(ModItems.DRAGON_FANG.get(), Items.STICK, Items.FEATHER);
        test.assertTrue(arrows.getWidth() == 1 && arrows.getHeight() == 3 && result.is(ModItems.DRAGON_FANG_ARROW.get())
                        && result.getCount() == 8, "The arrow recipe must be a vertical stack with output 8");
        for (int i = 0; i < inputs.size(); i++) {
            test.assertTrue(arrows.getIngredients().get(i).test(inputs.get(i).getDefaultInstance()), "Wrong arrow recipe input");
        }
        test.succeed();
    }

    @GameTest(template = ROOM, batch = "dragon_fang_bow")
    public static void infinityConsumesDragonAmmoFromEitherHandOrInventory(GameTestHelper test) {
        var level = test.getLevel();
        Player player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(2, 4, 2))));
        var area = new AABB(player.getEyePosition(), player.getEyePosition()).inflate(2);
        var bow = new ItemStack(Items.BOW);
        bow.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.INFINITY), 1);
        bow.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.POWER), 2);
        player.setItemInHand(MAIN, bow);
        var arrow = ModItems.DRAGON_FANG_ARROW.get();
        var offhand = new ItemStack(arrow, 2);
        player.setItemInHand(OFF, offhand);
        fireBow(level, player, bow);
        var fired = level.getEntitiesOfClass(DragonFangArrow.class, area);
        test.assertTrue(fired.size() == 1 && offhand.getCount() == 1, "Expected one shot and one remaining dragon arrow");
        var shot = fired.getFirst();
        var ordinaryShot = new Arrow(level, player, Items.ARROW.getDefaultInstance(), bow);
        float ordinaryDamage = EnchantmentHelper.modifyDamage(level, bow, player,
                level.damageSources().arrow(ordinaryShot, player), (float) ordinaryShot.getBaseDamage());
        float dragonDamage = EnchantmentHelper.modifyDamage(level, shot.getWeaponItem(), player,
                level.damageSources().arrow(shot, player), (float) shot.getBaseDamage());
        test.assertTrue(shot.getBaseDamage() == 3 && ordinaryDamage > ordinaryShot.getBaseDamage()
                        && dragonDamage == ordinaryDamage + 1 && shot.isCritArrow() && shot.pickup == AbstractArrow.Pickup.ALLOWED,
                "Power must apply the vanilla bonus to the dragon arrow base damage");
        fired.get(0).discard();

        player.setItemInHand(OFF, ItemStack.EMPTY);
        player.getInventory().setItem(5, arrow.getDefaultInstance());
        fireBow(level, player, bow);
        fired = level.getEntitiesOfClass(DragonFangArrow.class, area);
        test.assertTrue(fired.size() == 1 && player.getInventory().getItem(5).isEmpty(), "Infinity preserved inventory ammo");
        fired.get(0).discard();
        // In 1.21.1 a survival bow needs a real arrow before vanilla Infinity can preserve it.
        var ordinary = Items.ARROW.getDefaultInstance();
        player.getInventory().setItem(5, ordinary);
        fireBow(level, player, bow);
        test.assertTrue(ordinary.getCount() == 1 && level.getEntitiesOfClass(DragonFangArrow.class, area).isEmpty()
                        && level.getEntitiesOfClass(Arrow.class, area).size() == 1,
                "Infinity must preserve ordinary ammo and fire only a vanilla arrow");
        level.getEntitiesOfClass(Arrow.class, area).forEach(Arrow::discard);
        test.succeed();
    }

    @GameTest(template = ROOM, batch = "dragon_fang_crossbow")
    public static void crossbowRetainsMultishotAndPiercing(GameTestHelper test) {
        var level = test.getLevel();
        Player player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(2, 4, 2))));
        player.setYRot(-90.0F);
        var area = new AABB(player.getEyePosition(), player.getEyePosition()).inflate(2);
        for (boolean multishot : new boolean[]{false, true}) {
            var crossbow = new ItemStack(Items.CROSSBOW);
            if (multishot) {
                crossbow.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.MULTISHOT), 1);
            } else {
                crossbow.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.PIERCING), 2);
            }
            player.setItemInHand(MAIN, crossbow);
            player.setItemInHand(OFF, new ItemStack(ModItems.DRAGON_FANG_ARROW.get(), 2));
            Items.CROSSBOW.releaseUsing(crossbow, level, player, 0);
            test.assertTrue(CrossbowItem.isCharged(crossbow) && player.getOffhandItem().getCount() == 1,
                    "The vanilla crossbow did not load exactly one Dragon Fang Arrow");
            Items.CROSSBOW.use(level, player, MAIN);
            var arrows = level.getEntitiesOfClass(DragonFangArrow.class, area);
            long recoverable = arrows.stream().filter(shot -> shot.pickup == AbstractArrow.Pickup.ALLOWED).count();
            test.assertTrue(arrows.size() == (multishot ? 3 : 1) && recoverable == 1
                            && arrows.stream().allMatch(shot -> shot.getBaseDamage() == 3
                            && shot.getPierceLevel() == (multishot ? 0 : 2)),
                    "Crossbow lost special damage, piercing, or vanilla multishot pickup rules");
            arrows.forEach(DragonFangArrow::discard);
        }
        test.succeed();
    }

    @GameTest(template = ROOM, batch = "dragon_fang_flight")
    public static void keepsArrowGravityAndBlockImpactWithNoExtraWaterDrag(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(new BlockPos(2, 12, 2));
        for (var pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(5, 1, 1))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        Vec3 wet = Vec3.atCenterOf(center);
        Vec3 dry = wet.add(0, 5, 0);
        var airArrow = shot(ModEntityTypes.DRAGON_FANG_ARROW.get().create(level), dry);
        var wetArrow = shot(ModEntityTypes.DRAGON_FANG_ARROW.get().create(level), wet);
        var ordinaryWetArrow = shot(EntityType.ARROW.create(level), wet);
        test.assertTrue(wetArrow.isInWater() && ordinaryWetArrow.isInWater() && !airArrow.isInWater(),
                "The arrow water/air fixture is invalid");
        airArrow.tick();
        wetArrow.tick();
        ordinaryWetArrow.tick();
        test.assertTrue(wetArrow.getDeltaMovement().distanceTo(airArrow.getDeltaMovement()) < 1.0E-6
                        && Math.abs(wetArrow.getDeltaMovement().y + 0.05) < 1.0E-6
                        && Math.abs(ordinaryWetArrow.getDeltaMovement().x - 0.6) < 1.0E-6,
                "Custom drag or gravity differs from vanilla air, or ordinary arrows changed in water");
        level.setBlock(center.east(3), Blocks.STONE.defaultBlockState(), 2);
        level.addFreshEntity(wetArrow);
        wetArrow.pickup = AbstractArrow.Pickup.ALLOWED;
        test.runAtTickTime(12, () -> {
            test.assertTrue(wetArrow.saveWithoutId(new CompoundTag()).getBoolean("inGround"),
                    "The arrow failed to stop on a submerged solid block");
            Player diver = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            diver.setPos(wetArrow.position());
            wetArrow.playerTouch(diver);
            test.assertTrue(wetArrow.isRemoved() && diver.getInventory().countItem(ModItems.DRAGON_FANG_ARROW.get()) == 1,
                    "A grounded survival arrow was not picked up as the correct item");
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = "drakeskin_swim")
    public static void armorSwimBonusAddsByPieceAndCombinesWithThreeWaterBoosts(GameTestHelper test) {
        var level = test.getLevel();
        var start = test.absolutePos(new BlockPos(2, 12, 2));
        for (var pos : BlockPos.betweenClosed(start.offset(-2, -2, -2), start.offset(2, 3, 34))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        var player = new TestSwimmer(level);
        double base = swim(player, start);
        double movementSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        var gear = armor();
        for (int i = 0; i < gear.size(); i++) {
            var piece = gear.get(i);
            player.setItemSlot(piece.getEquipmentSlot(), piece.getDefaultInstance());
            player.doTick();
            double expected = 1 + 0.15 * (i + 1);
            double attribute = player.getAttributeValue(NeoForgeMod.SWIM_SPEED);
            double ratio = swim(player, start) / base;
            test.assertTrue(Math.abs(attribute - expected) < 0.00001 && Math.abs(ratio - expected) < 0.018,
                    "Incorrect swim speed for " + (i + 1) + " armor pieces: attribute=" + attribute + ", ratio=" + ratio);
        }
        test.assertTrue(player.getArmorValue() == 15 && player.getAttributeValue(Attributes.MOVEMENT_SPEED) == movementSpeed
                        && !player.hasEffect(MobEffects.WATER_BREATHING) && !player.hasEffect(MobEffects.NIGHT_VISION)
                        && !OceanPressure.hasImmunity(player), "Armor granted a land, breathing, vision or pressure bonus");
        var boots = gear.get(3).getDefaultInstance();
        boots.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.DEPTH_STRIDER), 3);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 300));
        player.addEffect(new MobEffectInstance(ModEffects.MERFOLK, 300));
        player.doTick();
        double allBoosts = swim(player, start);
        for (var piece : gear) {
            player.setItemSlot(piece.getEquipmentSlot(), ItemStack.EMPTY);
        }
        var iron = Items.IRON_BOOTS.getDefaultInstance();
        iron.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.DEPTH_STRIDER), 3);
        player.setItemSlot(EquipmentSlot.FEET, iron);
        player.doTick();
        double existingBoosts = swim(player, start);
        test.assertTrue(existingBoosts > base && Math.abs(allBoosts / existingBoosts - 1.6) < 0.02
                        && player.getAttributeValue(NeoForgeMod.SWIM_SPEED) == 1.0,
                "Swim bonus did not multiply existing effects or failed to clear on removal");
        for (var piece : gear) {
            player.setItemSlot(piece.getEquipmentSlot(), piece.getDefaultInstance());
        }
        player.doTick();
        test.assertTrue(Math.abs(player.getAttributeValue(NeoForgeMod.SWIM_SPEED) - 1.6) < 0.00001, "Equipping twice stacked the armor");
        test.succeed();
    }

    private static List<ArmorItem> armor() {
        return List.of(ModItems.DRAKESKIN_HELMET.get(), ModItems.DRAKESKIN_CHESTPLATE.get(),
                ModItems.DRAKESKIN_LEGGINGS.get(), ModItems.DRAKESKIN_BOOTS.get());
    }

    private static ShapedRecipe shaped(GameTestHelper test, String name) {
        return (ShapedRecipe) test.getLevel().getRecipeManager().byKey(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name)).orElseThrow().value();
    }

    private static void fireBow(ServerLevel level, Player player, ItemStack bow) {
        Items.BOW.releaseUsing(bow, level, player, Items.BOW.getUseDuration(bow, player) - 20);
    }

    private static <T extends AbstractArrow> T shot(T arrow, Vec3 origin) {
        arrow.setPos(origin);
        arrow.setDeltaMovement(1, 0, 0);
        arrow.baseTick();
        return arrow;
    }

    private static double swim(TestSwimmer player, BlockPos start) {
        player.moveTo(Vec3.atBottomCenterOf(start));
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(false);
        player.baseTick();
        Vec3 input = new Vec3(0, 0, 0.2);
        for (int tick = 0; tick < 45; tick++) {
            player.travel(input);
        }
        double before = player.getZ();
        player.travel(input);
        return player.getZ() - before;
    }

    private static final class TestSwimmer extends ServerPlayer {
        TestSwimmer(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "DrakeskinTest"), net.minecraft.server.level.ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), this, net.minecraft.server.network.CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet) {}
            };
            gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            setNoGravity(true);
        }

        @Override public boolean isControlledByLocalInstance() { return true; }
    }
}
