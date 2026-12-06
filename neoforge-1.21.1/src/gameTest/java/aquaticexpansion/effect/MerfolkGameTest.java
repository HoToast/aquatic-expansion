package aquaticexpansion.effect;

import net.minecraft.server.level.ClientInformation;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MerfolkGameTest {
    private static final String TEMPLATE = "sea_platinum_test";

    @GameTest(template = TEMPLATE)
    public static void pressureChecksPositionAndPreservesVanillaDamageRules(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(level);
        var pos = test.absolutePos(BlockPos.ZERO).atY(-5);
        var undo = new ArrayList<Runnable>();
        try {
            setBiome(level, pos, PelagicBiomes.MIDNIGHT_ZONE, undo);
            for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 4, 1))) {
                setBlock(level, cell, Blocks.WATER.defaultBlockState(), undo);
            }
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(OceanPressure.DAMAGE_TYPE);
            var pressure = new DamageSource(type);
            for (var tag : List.of(DamageTypeTags.BYPASSES_ARMOR, DamageTypeTags.BYPASSES_SHIELD,
                    DamageTypeTags.BYPASSES_EFFECTS, DamageTypeTags.BYPASSES_COOLDOWN)) {
                test.assertTrue(pressure.is(tag), "Missing pressure tag " + tag.location());
            }
            test.assertTrue(!pressure.scalesWithDifficulty() && !pressure.is(DamageTypeTags.BYPASSES_INVULNERABILITY),
                    "Pressure must preserve basic game-mode immunity and fixed damage");
            position(player, pos.above());
            pressureTick(player, 10);
            test.assertTrue(player.getHealth() == 20, "Pressure triggered at Y=-4");
            position(player, pos);
            player.setItemSlot(EquipmentSlot.HEAD, protectedArmor(level, Items.NETHERITE_HELMET.getDefaultInstance()));
            player.setItemSlot(EquipmentSlot.CHEST, protectedArmor(level, Items.NETHERITE_CHESTPLATE.getDefaultInstance()));
            player.setItemSlot(EquipmentSlot.LEGS, protectedArmor(level, Items.NETHERITE_LEGGINGS.getDefaultInstance()));
            player.setItemSlot(EquipmentSlot.FEET, protectedArmor(level, Items.NETHERITE_BOOTS.getDefaultInstance()));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4));
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 100));
            player.setItemInHand(InteractionHand.OFF_HAND, Items.SHIELD.getDefaultInstance());
            player.startUsingItem(InteractionHand.OFF_HAND);
            for (int i = 0; i < 6; i++) player.doTick();
            test.assertTrue(player.isBlocking(), "Shield fixture never became active");
            test.assertTrue(!player.isDamageSourceBlocked(new DamageSource(type, player.position().add(0, 0, 2))),
                    "An active shield blocked pressure");
            player.setHealth(20);
            player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_ABSORPTION).setBaseValue(2);
            player.setAbsorptionAmount(2);
            player.invulnerableTime = 17;
            player.setPreviousHit(6);
            for (int tick = 1; tick <= 30; tick++) {
                pressureTick(player, tick);
                int hits = tick / 10;
                test.assertTrue(player.getHealth() == 20 - Math.max(hits - 2, 0)
                                && player.getAbsorptionAmount() == Math.max(2 - hits, 0),
                        "Incorrect pressure or absorption settlement at tick " + tick);
                test.assertTrue(player.invulnerableTime == 17 && player.previousHit() == 6,
                        "Pressure replaced the ordinary cooldown or last hit");
            }

            position(player, pos);
            var eye = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
            level.setBlock(eye, Blocks.AIR.defaultBlockState(), 2);
            position(player, pos);
            pressureTick(player, 40);
            test.assertTrue(player.getHealth() == 19, "Wet feet triggered pressure in air");
            level.setBlock(eye, Blocks.BUBBLE_COLUMN.defaultBlockState(), 2);
            position(player, pos);
            pressureTick(player, 50);
            test.assertTrue(player.getHealth() == 19, "A breathing bubble column triggered pressure");
            level.setBlock(eye, Blocks.WATER.defaultBlockState(), 2);
            setBiome(level, pos, Biomes.DEEP_OCEAN, undo);
            position(player, pos);
            pressureTick(player, 60);
            test.assertTrue(player.getHealth() == 19, "Pressure escaped the midnight biome");
            setBiome(level, pos, PelagicBiomes.MIDNIGHT_ZONE, undo);
            player.addEffect(new MobEffectInstance(ModEffects.MERFOLK, 100));
            pressureTick(player, 70);
            test.assertTrue(player.getHealth() == 19 && !player.hurt(pressure, 1), "Merfolk failed to prevent pressure");
            player.removeEffect(ModEffects.MERFOLK);
            player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            pressureTick(player, 80);
            test.assertTrue(player.getHealth() == 19, "Pressure damaged a creative player");
            player.gameMode.changeGameModeForPlayer(GameType.SPECTATOR);
            pressureTick(player, 90);
            test.assertTrue(player.getHealth() == 19, "Pressure damaged a spectator");
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            player.setHealth(1);
            pressureTick(player, 100);
            test.assertTrue(player.isDeadOrDying(), "Pressure failed to kill the player");
            var message = player.deathMessage;
            test.assertTrue(message != null && message.getContents() instanceof TranslatableContents translated
                    && translated.getKey().equals("death.attack.aquatic_expansion.ocean_pressure"),
                    "Incorrect pressure death message " + message);
        } finally {
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pressureSuitProtectsOnlyWhileEquipped(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(level);
        var wet = test.absolutePos(BlockPos.ZERO).atY(-30);
        var undo = new ArrayList<Runnable>();
        var suit = ModItems.PRESSURE_SUIT.get().getDefaultInstance();
        try {
            setBiome(level, wet, PelagicBiomes.MIDNIGHT_ZONE, undo);
            for (BlockPos cell : BlockPos.betweenClosed(wet.offset(-1, 0, -1), wet.offset(1, 3, 1))) {
                setBlock(level, cell, Blocks.WATER.defaultBlockState(), undo);
            }
            position(player, wet);
            pressureTick(player, 10);
            test.assertTrue(player.getHealth() == 19, "Unprotected underwater player must take pressure at Y=-30");
            player.getInventory().setItem(9, suit);
            pressureTick(player, 20);
            test.assertTrue(player.getHealth() == 18, "A suit in the inventory must not protect");
            player.getInventory().setItem(9, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.MAIN_HAND, suit);
            pressureTick(player, 30);
            test.assertTrue(player.getHealth() == 17, "A suit in the main hand must not protect");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, suit);
            pressureTick(player, 40);
            test.assertTrue(player.getHealth() == 16, "A suit in the offhand must not protect");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

            player.setItemSlot(EquipmentSlot.CHEST, suit);
            player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_ABSORPTION).setBaseValue(2);
            player.setAbsorptionAmount(2);
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(OceanPressure.DAMAGE_TYPE);
            pressureTick(player, 50);
            test.assertTrue(!player.hurt(new DamageSource(type), 1) && player.getHealth() == 16
                            && player.getAbsorptionAmount() == 2 && suit.getDamageValue() == 0,
                    "A suit must stop scheduled and direct pressure without wear or absorption loss");
            player.setAbsorptionAmount(0);
            player.addEffect(new MobEffectInstance(ModEffects.MERFOLK, 100));
            pressureTick(player, 60);
            test.assertTrue(player.getHealth() == 16, "Both protection sources should coexist");
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            pressureTick(player, 70);
            test.assertTrue(player.getHealth() == 16, "Removing the suit must keep Merfolk protection");
            player.setItemSlot(EquipmentSlot.CHEST, suit);
            player.removeEffect(ModEffects.MERFOLK);
            pressureTick(player, 80);
            test.assertTrue(player.getHealth() == 16 && !player.hasEffect(MobEffects.WATER_BREATHING),
                    "Removing Merfolk must keep only the suit's pressure protection");
            player.setAirSupply(-19);
            player.baseTick();
            test.assertTrue(player.getHealth() == 14, "Suit did not preserve underwater drowning");
            player.setAirSupply(200);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            pressureTick(player, 90);
            test.assertTrue(player.getHealth() == 13, "Removing both protections must immediately restore pressure");

            player.setItemSlot(EquipmentSlot.CHEST, suit);
            for (var ordinary : List.of(level.damageSources().inFire(), level.damageSources().magic(),
                    level.damageSources().explosion(null, null))) {
                player.invulnerableTime = 0;
                float before = player.getHealth();
                test.assertTrue(player.hurt(ordinary, 2) && player.getHealth() < before,
                        "Suit canceled ordinary damage " + ordinary.getMsgId());
            }
            suit.setDamageValue(suit.getMaxDamage() - 1);
            player.invulnerableTime = 0;
            test.assertTrue(player.hurt(level.damageSources().cactus(), 2) && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),
                    "Ordinary armor damage must break a worn-out suit");
            float before = player.getHealth();
            pressureTick(player, 100);
            test.assertTrue(player.getHealth() == before - 1, "Breaking the suit must immediately restore pressure");

            player.setItemSlot(EquipmentSlot.CHEST, ModItems.PRESSURE_SUIT.get().getDefaultInstance());
            player.addEffect(new MobEffectInstance(ModEffects.MERFOLK, 100));
            var dry = wet.east(3);
            for (int y = 0; y <= 2; y++) setBlock(level, dry.above(y), Blocks.AIR.defaultBlockState(), undo);
            position(player, dry);
            player.invulnerableTime = 0;
            player.setAirSupply(-19);
            before = player.getHealth();
            player.baseTick();
            test.assertTrue(player.getHealth() == before - 2, "Suit must not stop Merfolk land suffocation");
        } finally {
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void merfolkCommandsAndBreathingUseVanillaAir(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(level);
        var wet = test.absolutePos(new BlockPos(2, 3, 2));
        var dry = wet.east(4);
        var undo = new ArrayList<Runnable>();
        try {
            for (int y = 0; y <= 2; y++) {
                setBlock(level, wet.above(y), Blocks.WATER.defaultBlockState(), undo);
                setBlock(level, dry.above(y), Blocks.AIR.defaultBlockState(), undo);
            }
            position(player, wet);
            var commands = level.getServer().getCommands();
            var source = player.createCommandSourceStack().withPermission(2);
            commands.performPrefixedCommand(source, "effect give @s aquatic_expansion:merfolk 60 0");
            test.assertTrue(MerfolkEffect.isActive(player)
                    && !player.hasEffect(MobEffects.WATER_BREATHING), "Merfolk did not register as an independent effect");
            player.setAirSupply(-19);
            for (int i = 0; i < 340; i++) player.baseTick();
            test.assertTrue(player.getAirSupply() == player.getMaxAirSupply() && player.getHealth() == 20,
                    "Merfolk failed to refill or preserve underwater air");

            position(player, dry);
            for (int i = 0; i < player.getMaxAirSupply() + 19; i++) player.baseTick();
            test.assertTrue(player.getAirSupply() == -19 && player.getHealth() == 20, "Incorrect land air buffer");
            player.baseTick();
            test.assertTrue(player.getAirSupply() == 0 && player.getHealth() == 18, "First land suffocation tick was wrong");
            for (int i = 0; i < 20; i++) {
                player.tick();
                player.baseTick();
            }
            test.assertTrue(player.getHealth() == 16, "Land suffocation did not repeat after 20 ticks");

            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 3));
            player.doTick();
            player.doTick();
            test.assertTrue(player.getAirSupply() > 0 && player.getHealth() == 16, "Water Breathing did not protect on land");
            player.doTick();
            test.assertTrue(!player.hasEffect(MobEffects.WATER_BREATHING), "Water Breathing did not expire");
            int air = player.getAirSupply();
            player.baseTick();
            test.assertTrue(player.getAirSupply() == air - 1, "Dry air did not become harmful again");

            player.setAirSupply(-19);
            position(player, wet);
            player.baseTick();
            test.assertTrue(player.getAirSupply() > 0 && player.getHealth() == 16, "Returning to water did not stop suffocation");
            commands.performPrefixedCommand(source, "effect clear @s aquatic_expansion:merfolk");
            test.assertTrue(!MerfolkEffect.isActive(player),
                    "Merfolk could not be removed by command");
            air = player.getAirSupply();
            player.baseTick();
            test.assertTrue(!MerfolkEffect.isActive(player) && player.getAirSupply() == air - 1,
                    "Clearing Merfolk left underwater breathing active");
            position(player, dry);
            player.baseTick();
            test.assertTrue(player.getAirSupply() > air, "Clearing Merfolk did not restore breathing on land");
        } finally {
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void merfolkMultipliesHorizontalSwimThrust(GameTestHelper test) {
        var level = test.getLevel();
        var player = player(level);
        var start = test.absolutePos(new BlockPos(2, 4, 2));
        var undo = new ArrayList<Runnable>();
        try {
            for (BlockPos cell : BlockPos.betweenClosed(start.offset(-1, -1, -1), start.offset(1, 8, 19))) {
                setBlock(level, cell, Blocks.WATER.defaultBlockState(), undo);
            }
            var base = new Vec3[4];
            var boosted = new Vec3[4];
            for (int enchantment = 0; enchantment <= 3; enchantment++) {
                var boots = Items.DIAMOND_BOOTS.getDefaultInstance();
                if (enchantment > 0) boots.enchant(TestSupport.enchantment(level, Enchantments.DEPTH_STRIDER), enchantment);
                player.setItemSlot(EquipmentSlot.FEET, boots);
                player.doTick();
                player.removeEffect(ModEffects.MERFOLK);
                base[enchantment] = swim(player, start);
                player.addEffect(new MobEffectInstance(ModEffects.MERFOLK, 100));
                boosted[enchantment] = swim(player, start);
            }
            double ratio = base[1].z / base[0].z;
            test.assertTrue(ratio > 1.1, "Ordinary Depth Strider I ratio=" + ratio + " at base " + base[0] + " and enchanted " + base[1]);
            for (int enchantment = 0; enchantment <= 3; enchantment++) {
                test.assertTrue(Math.abs(boosted[enchantment].z / base[enchantment].z - ratio) < 0.01,
                        "Merfolk failed to multiply horizontal speed at Depth Strider " + enchantment);
                test.assertTrue(Math.abs(boosted[enchantment].y - base[enchantment].y) < 0.00001,
                        "Merfolk changed vertical movement at Depth Strider " + enchantment);
            }
            player.removeEffect(ModEffects.MERFOLK);
            test.assertTrue(swim(player, start).distanceTo(base[3]) < 0.00001, "Removing Merfolk left speed behind");
            player.setItemSlot(EquipmentSlot.CHEST, ModItems.PRESSURE_SUIT.get().getDefaultInstance());
            test.assertTrue(swim(player, start).distanceTo(base[3]) < 0.00001, "The pressure suit changed swim thrust");
            var dry = start.east(4);
            for (BlockPos cell : BlockPos.betweenClosed(dry.offset(-1, 0, -1), dry.offset(1, 2, 7))) {
                setBlock(level, cell, Blocks.AIR.defaultBlockState(), undo);
            }
            position(player, dry);
            player.baseTick();
            test.assertTrue(!player.isInWater(), "The land movement fixture was submerged");
            player.travel(new Vec3(0, 0, 1));
            double drySpeed = player.getDeltaMovement().z;
            player.addEffect(new MobEffectInstance(ModEffects.MERFOLK, 100));
            position(player, dry);
            player.baseTick();
            player.travel(new Vec3(0, 0, 1));
            test.assertTrue(Math.abs(drySpeed - player.getDeltaMovement().z) < 0.00001, "Merfolk changed land movement");
            com.mojang.logging.LogUtils.getLogger().info("Merfolk swim multiplier in still water: {}", ratio);
        } finally {
            restore(undo);
        }
        test.succeed();
    }

    private static ItemStack protectedArmor(ServerLevel level, ItemStack stack) {
        stack.enchant(TestSupport.enchantment(level, Enchantments.PROTECTION), 4);
        return stack;
    }

    private static TestPlayer player(ServerLevel level) {
        var player = new TestPlayer(level);
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player, net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet) {}
        };
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setNoGravity(true);
        player.getFoodData().setFoodLevel(10);
        for (int i = 0; i < 61; i++) player.tick();
        return player;
    }

    private static final class TestPlayer extends ServerPlayer {
        private Component deathMessage;

        private TestPlayer(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "MerfolkTester"), ClientInformation.createDefault());
        }

        @Override public boolean isControlledByLocalInstance() { return true; }

        @Override
        public void die(DamageSource source) {
            deathMessage = getCombatTracker().getDeathMessage();
            super.die(source);
        }

        private void setPreviousHit(float damage) { lastHurt = damage; }
        private float previousHit() { return lastHurt; }
    }

    private static void position(ServerPlayer player, BlockPos pos) {
        player.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(false);
    }

    private static void pressureTick(ServerPlayer player, int tick) {
        player.baseTick();
        player.tickCount = tick;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
    }

    private static Vec3 swim(ServerPlayer player, BlockPos start) {
        position(player, start);
        player.baseTick();
        Vec3 input = new Vec3(0, 0.2D, 0.6D);
        for (int i = 0; i < 60; i++) player.travel(input);
        Vec3 before = player.position();
        player.travel(input);
        return player.position().subtract(before);
    }

    private static void setBlock(ServerLevel level, BlockPos pos, BlockState state, List<Runnable> undo) {
        var location = pos.immutable();
        var old = level.getBlockState(location);
        level.setBlock(location, state, 2);
        undo.add(() -> level.setBlock(location, old, 2));
    }

    @SuppressWarnings("unchecked")
    private static void setBiome(ServerLevel level, BlockPos pos, ResourceKey<Biome> key, List<Runnable> undo) {
        var holder = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        int qx = QuartPos.fromBlock(pos.getX()), qy = QuartPos.fromBlock(pos.getY()), qz = QuartPos.fromBlock(pos.getZ());
        for (int x = qx - 1; x <= qx + 1; x++) {
            for (int y = qy - 1; y <= qy + 1; y++) {
                for (int z = qz - 1; z <= qz + 1; z++) {
                    var chunk = level.getChunk(QuartPos.toSection(x), QuartPos.toSection(z));
                    var section = chunk.getSection(chunk.getSectionIndex(QuartPos.toBlock(y)));
                    var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
                    int sx = x & 3, sy = y & 3, sz = z & 3;
                    var old = biomes.getAndSet(sx, sy, sz, holder);
                    undo.add(() -> biomes.set(sx, sy, sz, old));
                }
            }
        }
    }

    private static void restore(List<Runnable> undo) {
        for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
    }
}
