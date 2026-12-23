package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.advancement.OceanAdvancements;
import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.Grouper;
import aquaticexpansion.entity.fish.MarineAngelfish;
import aquaticexpansion.entity.fish.Parrotfish;
import aquaticexpansion.entity.fish.SeaBream;
import aquaticexpansion.entity.projectile.FlintlockPellet;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.HarpoonVariant;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OceanAdvancementGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final String BATCH = "ocean_advancements";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void coelacanthKillUsesVanillaCreditWithoutParent(GameTestHelper test) {
        var player = testPlayer(test);
        try {
            var level = test.getLevel();
            var progress = progress(player, "living_fossil");
            var origin = player.blockPosition();
            for (int offset = 16; level.getBiome(player.blockPosition()).is(BiomeTags.IS_OCEAN) && offset <= 2048; offset += 16) {
                var candidate = origin.offset(offset, 0, 0);
                if (!level.getBiome(candidate).is(BiomeTags.IS_OCEAN))
                    player.moveTo(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5, 0, 0);
            }
            test.assertTrue(!level.getBiome(player.blockPosition()).is(BiomeTags.IS_OCEAN),
                    "The player must be outside an ocean");
            int experience = player.totalExperience;

            var cod = EntityType.COD.create(level);
            cod.hurt(level.damageSources().playerAttack(player), 100);
            test.assertTrue(!cod.isAlive() && !progress.isDone(), "Killing a cod must not award Living Fossil");

            var uncredited = ModEntityTypes.COELACANTH.get().create(level);
            uncredited.hurt(level.damageSources().generic(), 100);
            test.assertTrue(!uncredited.isAlive() && !progress.isDone(), "A death without a killer must not award it");

            var coelacanth = ModEntityTypes.COELACANTH.get().create(level);
            coelacanth.setPos(player.position());
            var arrow = new Arrow(level, player, Items.ARROW.getDefaultInstance(), null);
            coelacanth.hurt(level.damageSources().arrow(arrow, player), 100);
            test.assertTrue(!coelacanth.isAlive() && progress.isDone(), "The player's arrow must award Living Fossil");
            test.assertTrue(!progress(player, "thalassophobia").isDone() && player.totalExperience == experience,
                    "Living Fossil must award without its parent and without granting XP");
            test.succeed();
        } finally {
            closePlayer(player);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void locationAndChildProgress(GameTestHelper test) {
        var player = testPlayer(test);
        var undoBiomes = new ArrayList<Runnable>();
        try {
            var pos = test.absolutePos(new BlockPos(2, 2, 2));
            player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            TestBiomes.setBiome(player.serverLevel(), pos, Biomes.RIVER, undoBiomes);
            test.assertTrue(player.level().getBiome(pos).is(Biomes.RIVER),
                    "River fixture must cover the biome actually sampled by the player");
            OceanAdvancements.checkLocation(new PlayerTickEvent.Post(player));
            test.assertTrue(!progress(player, "root").isDone(), "River must not award root");

            player.getInventory().add(new ItemStack(ModItems.SPYGLASS_FLINTLOCK_RIFLE.get()));
            player.getInventory().add(new ItemStack(ModItems.CURSED_CORAL_SWORD.get()));
            player.getInventory().add(new ItemStack(ModItems.HARPOON_CROSSBOW.get()));
            player.inventoryMenu.broadcastChanges();
            test.assertTrue(progress(player, "age_of_firearms").isDone() && progress(player, "the_lurker").isDone(),
                    "Scoped rifle and sword must award their criteria before their parents");
            test.assertTrue(!progress(player, "sushi_chef").isDone(), "Harpoon crossbow alone must not count");

            player.getInventory().add(new ItemStack(ModItems.harpoon(HarpoonVariant.BAMBOO)));
            player.getInventory().add(new ItemStack(Items.TRIDENT));
            player.getInventory().add(new ItemStack(ModItems.BARNACLE_FLINTLOCK.get()));
            player.inventoryMenu.broadcastChanges();
            test.assertTrue(progress(player, "sushi_chef").isDone() && progress(player, "poseidon").isDone()
                    && progress(player, "expellioxygen").isDone(), "Vanilla inventory must award the item criteria");

            TestBiomes.setBiome(player.serverLevel(), pos, Biomes.LUKEWARM_OCEAN, undoBiomes);
            OceanAdvancements.checkLocation(new PlayerTickEvent.Post(player));
            test.assertTrue(progress(player, "root").isDone() && !progress(player, "thalassophobia").isDone(),
                    "Lukewarm Ocean must award root only");

            TestBiomes.setBiome(player.serverLevel(), pos, PelagicBiomes.MIDNIGHT_ZONE, undoBiomes);
            CriteriaTriggers.LOCATION.trigger(player);
            test.assertTrue(progress(player, "thalassophobia").isDone(), "The biome predicate must detect Midnight Zone");
            test.assertTrue(!progress(player, "the_lost_past").isDone() && !progress(player, "shipwreck").isDone(),
                    "Biome and loot alone must not mark a structure as discovered");

            // Exercise the real chunk-reference lookup with registered structures and small fixture pieces.
            for (String[] entry : new String[][]{{"aquatic_expansion:sunken_polis", "the_lost_past"},
                    {"minecraft:shipwreck_beached", "shipwreck"}}) {
                var level = player.serverLevel();
                var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
                var structure = registry.get(ResourceLocation.parse(entry[0]));
                var chunk = level.getChunk(pos);
                var oldStarts = new HashMap<>(chunk.getAllStarts());
                var oldReferences = new HashMap<>(chunk.getAllReferences());
                oldReferences.replaceAll((key, refs) -> new LongOpenHashSet(refs));
                var chunkPos = new ChunkPos(pos);
                var piece = new BuriedTreasurePieces.BuriedTreasurePiece(pos);
                try {
                    chunk.setStartForStructure(structure, new StructureStart(structure, chunkPos, 0,
                            new PiecesContainer(List.of(piece))));
                    chunk.addReferenceForStructure(structure, chunkPos.toLong());
                    player.moveTo(pos.getX() + 0.5, pos.getY() + 4, pos.getZ() + 0.5, 0, 0);
                    OceanAdvancements.checkLocation(new PlayerTickEvent.Post(player));
                    test.assertTrue(!progress(player, entry[1]).isDone(), "Player above the piece must not discover it");
                    player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                    OceanAdvancements.checkLocation(new PlayerTickEvent.Post(player));
                    test.assertTrue(progress(player, entry[1]).isDone(), "Player inside the piece must discover it");
                } finally {
                    chunk.setAllStarts(oldStarts);
                    chunk.setAllReferences(oldReferences);
                }
            }
            test.succeed();
        } finally {
            for (int i = undoBiomes.size() - 1; i >= 0; i--) undoBiomes.get(i).run();
            closePlayer(player);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void bucketCapturesRespectVariantsAndPlayers(GameTestHelper test) {
        var player = testPlayer(test);
        var other = testPlayer(test);
        try {
            var progress = progress(player, "ornamental_fish_trade");
            player.getInventory().add(new ItemStack(ModItems.MARINE_ANGELFISH_BUCKET.get()));
            player.inventoryMenu.broadcastChanges();
            test.assertTrue(progress.getPercent() == 0, "Obtaining a bucket must not record a capture");
            int xp = player.totalExperience;
            for (String variant : MarineAngelfish.VARIANTS) {
                var fish = ModEntityTypes.MARINE_ANGELFISH.get().create(test.getLevel());
                setBucketVariant(fish, variant);
                capture(test, player, fish);
            }
            var repeat = ModEntityTypes.MARINE_ANGELFISH.get().create(test.getLevel());
            setBucketVariant(repeat, MarineAngelfish.VARIANTS.get(0));
            capture(test, player, repeat);
            test.assertTrue(progress.getPercent() == 6F / 14F, "Repeat capture must not add a seventh variety");
            for (String variant : Grouper.VARIANTS) {
                var fish = ModEntityTypes.GROUPER.get().create(test.getLevel());
                setBucketVariant(fish, variant);
                capture(test, player, fish);
            }
            for (String variant : Parrotfish.VARIANTS) {
                var fish = ModEntityTypes.PARROTFISH.get().create(test.getLevel());
                setBucketVariant(fish, variant);
                capture(test, player, fish);
            }
            test.assertTrue(progress.isDone() && player.totalExperience - xp == 100,
                    "Actual bucket interactions must award all 14 varieties and 100 XP");
            test.assertTrue(progress(player, "marine_biologist").getPercent() == 3F / 22F
                    && progress(other, "ornamental_fish_trade").getPercent() == 0,
                    "Catalog must count types once and keep players' records separate");
            test.succeed();
        } finally {
            closePlayer(other);
            closePlayer(player);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void marineCatalogUsesAllFillPaths(GameTestHelper test) {
        var player = testPlayer(test);
        try {
            var level = test.getLevel();
            var advancement = advancement(player, "marine_biologist");
            var catalog = progress(player, "marine_biologist");
            player.getInventory().add(new ItemStack(ModItems.KING_CRAB_BUCKET.get()));
            player.inventoryMenu.broadcastChanges();
            test.assertTrue(catalog.getPercent() == 0, "Owning a snow crab bucket is not a capture");
            var crab = ModEntityTypes.KING_CRAB.get().create(level);
            crab.setCustomName(Component.literal("Snow"));
            crab.setHealth(10.5F);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FISH_FOOD.get()));
            test.assertTrue(!crab.interact(player, InteractionHand.MAIN_HAND).consumesAction()
                    && player.getMainHandItem().getCount() == 1, "Snow crab accepted breeding food");
            capture(test, player, crab);
            var bucket = ItemStack.parseOptional(test.getLevel().registryAccess(), (CompoundTag) player.getMainHandItem().save(test.getLevel().registryAccess()));
            test.assertTrue(bucket.is(ModItems.KING_CRAB_BUCKET.get()) && bucket.getMaxStackSize() == 1
                    && catalog.getCriterion("king_crab").isDone() && catalog.getPercent() == 1F / 22F
                    && progress(player, "ornamental_fish_trade").getPercent() == 0, "Wrong snow crab capture credit");
            var pos = test.absolutePos(new BlockPos(2, 3, 2));
            ModItems.KING_CRAB_BUCKET.get().checkExtraContent(player, level, bucket, pos);
            var released = level.getEntities(ModEntityTypes.KING_CRAB.get(), new AABB(pos).inflate(1), mob -> true);
            test.assertTrue(released.size() == 1, "Expected one released snow crab");
            var restored = released.get(0);
            test.assertTrue(restored.fromBucket() && restored.requiresCustomPersistence() && !restored.removeWhenFarAway(100000)
                    && restored.getHealth() == 10.5F && restored.getName().getString().equals("Snow"),
                    "Snow crab lost bucket data or persistence");
            restored.discard();
            {
                var shark = ModEntityTypes.LEOPARD_SHARK.get().create(level);
                shark.setCustomName(Component.literal("Saddles"));
                shark.setHealth(10.5F);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FISH_FOOD.get()));
                test.assertTrue(!shark.interact(player, InteractionHand.MAIN_HAND).consumesAction()
                        && player.getMainHandItem().getCount() == 1, "Leopard shark accepted breeding food");
                capture(test, player, shark);
                var sharkBucket = ItemStack.parseOptional(test.getLevel().registryAccess(), (CompoundTag) player.getMainHandItem().save(test.getLevel().registryAccess()));
                test.assertTrue(sharkBucket.is(ModItems.LEOPARD_SHARK_BUCKET.get()) && sharkBucket.getMaxStackSize() == 1
                        && catalog.getCriterion("leopard_shark").isDone() && catalog.getPercent() == 2F / 22F
                        && progress(player, "ornamental_fish_trade").getPercent() == 0, "Wrong leopard shark capture credit");
                var sharkPos = test.absolutePos(new BlockPos(2, 3, 2));
                ModItems.LEOPARD_SHARK_BUCKET.get().checkExtraContent(player, level, sharkBucket, sharkPos);
                var releasedSharks = level.getEntities(ModEntityTypes.LEOPARD_SHARK.get(), new AABB(sharkPos).inflate(1), mob -> true);
                test.assertTrue(releasedSharks.size() == 1, "Expected one released leopard shark");
                var restoredShark = releasedSharks.get(0);
                test.assertTrue(restoredShark.fromBucket() && restoredShark.requiresCustomPersistence() && !restoredShark.removeWhenFarAway(100000)
                        && restoredShark.getHealth() == 10.5F && restoredShark.getName().getString().equals("Saddles"),
                        "Leopard shark lost bucket data or persistence");
                restoredShark.discard();
            }
            for (var entry : List.of(ModEntityTypes.SPOTTED_JELLYFISH, ModEntityTypes.IMMORTAL_JELLYFISH)) {
                var jelly = entry.get().create(level);
                String id = jelly.species().id;
                jelly.setCustomName(Component.literal(id));
                jelly.setHealth(2.5F);
                capture(test, player, jelly);
                var filled = ItemStack.parseOptional(level.registryAccess(), (CompoundTag) player.getMainHandItem().save(level.registryAccess()));
                test.assertTrue(filled.getMaxStackSize() == 1 && catalog.getCriterion(id).isDone()
                                && jelly.isRemoved(), "Capture failed for " + id);
                ((net.minecraft.world.item.MobBucketItem) filled.getItem()).checkExtraContent(player, level, filled, pos);
                var group = level.getEntities(entry.get(), new AABB(pos).inflate(1), mob -> true);
                test.assertTrue(group.size() == 1, "Expected one released " + id);
                var original = group.get(0);
                var saved = original.saveWithoutId(new CompoundTag());
                original.discard();
                var loaded = entry.get().create(level);
                loaded.load(saved);
                test.assertTrue(loaded.requiresCustomPersistence() && !loaded.removeWhenFarAway(100000)
                        && loaded.getHealth() == 2.5F && loaded.getName().getString().equals(id),
                        "Lost jellyfish data on reload " + id);
            }
            int xp = player.totalExperience;
            for (var type : List.of(ModEntityTypes.CATFISH, ModEntityTypes.STURGEON, ModEntityTypes.PARROTFISH,
                    ModEntityTypes.MACKEREL, ModEntityTypes.SKIPJACK_TUNA, ModEntityTypes.FLASHLIGHT_FISH,
                    ModEntityTypes.COELACANTH, ModEntityTypes.HAIRTAIL, ModEntityTypes.MARINE_ANGELFISH,
                    ModEntityTypes.GROUPER, ModEntityTypes.BLACKTIP_REEF_SHARK, ModEntityTypes.CUTTLEFISH,
                    ModEntityTypes.ANGLERFISH, ModEntityTypes.LIONFISH, ModEntityTypes.SWIMMING_CRAB,
                    ModEntityTypes.BROWN_CRAB)) {
                capture(test, player, (Mob) type.get().create(level));
            }
            capture(test, player, ModEntityTypes.SEA_URCHIN.get().create(level));
            var progress = progress(player, "marine_biologist");
            test.assertTrue(!progress.isDone() && progress.getPercent() == 21F / 22F,
                    "A new collection still needs a sea bream");
            float ornamental = progress(player, "ornamental_fish_trade").getPercent();
            for (String variant : SeaBream.VARIANTS) {
                var fish = ModEntityTypes.SEA_BREAM.get().create(level);
                setBucketVariant(fish, variant);
                capture(test, player, fish);
                test.assertTrue(progress.isDone() && progress(player, "ornamental_fish_trade").getPercent() == ornamental,
                        "A single sea bream species belongs only to the marine catalog");
            }
            player.getAdvancements().revoke(advancement, "sea_bream");
            test.assertTrue(progress.isDone() && progress.getCriterion("completed_catalog").isDone()
                    && player.totalExperience - xp == 300 && !progress(player, "ornamental_fish_trade").isDone(),
                    "All 22 types, including a Sea Urchin, must award 300 XP independently of the parent");
            var source = player.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            player.server.getCommands().performPrefixedCommand(source,
                    "advancement revoke @s only " + advancement.id());
            test.assertTrue(progress.getPercent() == 0, "Full vanilla revoke must clear the collection");
            capture(test, player, ModEntityTypes.SEA_URCHIN.get().create(level));
            test.assertTrue(progress.getPercent() == 1F / 22F, "Capture must count again after revocation");
            test.succeed();
        } finally {
            closePlayer(player);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void competingJellyfishCaptures(GameTestHelper test) {
        var first = testPlayer(test);
        var second = testPlayer(test);
        try {
            for (var entry : List.of(ModEntityTypes.SPOTTED_JELLYFISH, ModEntityTypes.IMMORTAL_JELLYFISH)) {
                var jelly = entry.get().create(test.getLevel());
                jelly.setPos(first.position());
                test.getLevel().addFreshEntity(jelly);
                first.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                second.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                jelly.interact(first, InteractionHand.MAIN_HAND);
                jelly.interact(second, InteractionHand.MAIN_HAND);
                test.assertTrue(jelly.isRemoved() && first.getMainHandItem().getItem() instanceof net.minecraft.world.item.MobBucketItem
                        && second.getMainHandItem().is(Items.WATER_BUCKET)
                        && !progress(second, "marine_biologist").getCriterion(jelly.species().id).isDone(),
                        "Repeated capture duplicated " + jelly.species().id);
            }
            test.succeed();
        } finally {
            closePlayer(first);
            closePlayer(second);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void oneSharkFillsOnlyOnePlayersBucket(GameTestHelper test) {
        var first = testPlayer(test);
        var second = testPlayer(test);
        try {
            var level = test.getLevel();
            var shark = ModEntityTypes.LEOPARD_SHARK.get().create(level);
            shark.moveTo(first.position().x, first.position().y, first.position().z, 0, 0);
            level.addFreshEntity(shark);
            for (int slot = 0; slot < 36; slot++) {
                first.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
            }
            first.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            second.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(shark.interact(first, InteractionHand.MAIN_HAND).consumesAction()
                    && shark.isRemoved() && first.getMainHandItem().is(ModItems.LEOPARD_SHARK_BUCKET.get()),
                    "First capture with full inventory failed");
            shark.interact(second, InteractionHand.MAIN_HAND);
            shark.interact(first, InteractionHand.MAIN_HAND);
            test.assertTrue(first.getInventory().countItem(ModItems.LEOPARD_SHARK_BUCKET.get()) == 1
                    && second.getMainHandItem().is(Items.WATER_BUCKET)
                    && !progress(second, "marine_biologist").getCriterion("leopard_shark").isDone(),
                    "Repeated interaction duplicated the shark or granted credit twice");
            test.succeed();
        } finally {
            closePlayer(first);
            closePlayer(second);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void huntTracksDamageAndPersistsDisqualification(GameTestHelper test) {
        var player = testPlayer(test);
        var rival = testPlayer(test);
        try {
            var level = test.getLevel();
            var drake = ModEntityTypes.SEA_DRAKE.get().create(level);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            drake.hurt(level.damageSources().playerAttack(player), 1);
            var saved = drake.saveWithoutId(new CompoundTag());
            var loaded = ModEntityTypes.SEA_DRAKE.get().create(level);
            loaded.load(saved);

            var bolt = ModEntityTypes.HARPOON.get().create(level);
            bolt.setOwner(player);
            var projectile = level.damageSources().trident(bolt, player);
            loaded.invulnerableTime = 0;
            loaded.hurt(projectile, 100);
            test.assertTrue(!progress(player, "cretaceous_fisherman").isDone(),
                    "A loaded drake must retain effective sword damage");

            drake.heal(50);
            var rivalBolt = ModEntityTypes.HARPOON.get().create(level);
            rivalBolt.setOwner(rival);
            drake.invulnerableTime = 0;
            drake.hurt(level.damageSources().trident(rivalBolt, rival), 1);
            drake.invulnerableTime = 0;
            drake.hurt(projectile, 100);
            test.assertTrue(!progress(player, "cretaceous_fisherman").isDone(),
                    "Damage by a second hunter must invalidate an otherwise legal hunt");

            drake = ModEntityTypes.SEA_DRAKE.get().create(level);
            drake.hurt(level.damageSources().generic(), 1);
            drake.heal(50);
            drake.invulnerableTime = 0;
            drake.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_ABSORPTION).setBaseValue(5);
            drake.setAbsorptionAmount(5);
            drake.hurt(level.damageSources().playerAttack(rival), 2);
            test.assertTrue(drake.getHealth() == drake.getMaxHealth(), "Absorption must prevent any health loss");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.harpoon(HarpoonVariant.BAMBOO)));
            drake.invulnerableTime = 0;
            drake.hurt(level.damageSources().playerAttack(player), 6);
            drake.invulnerableTime = 0;
            int xp = player.totalExperience;
            drake.hurt(projectile, 100);
            test.assertTrue(progress(player, "cretaceous_fisherman").isDone()
                    && player.totalExperience - xp == 100 && !progress(rival, "cretaceous_fisherman").isDone(),
                    "A mixed harpoon hunt from full health must award the matching player 100 XP");
            test.succeed();
        } finally {
            closePlayer(rival);
            closePlayer(player);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void rifleUsesActualImpactAndScopeState(GameTestHelper test) throws ReflectiveOperationException {
        var player = testPlayer(test);
        var level = test.getLevel();
        var difficulty = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        try {
            var origin = test.absoluteVec(new Vec3(2.5, 220, 2.5));
            var advancement = progress(player, "white_death");
            var scope = new ItemStack(ModItems.SPYGLASS_FLINTLOCK_RIFLE.get());
            int xp = player.totalExperience;
            double[] distances = {79.5, 80.0, 84.0, 84.0};
            for (int shot = 0; shot < distances.length; shot++) {
                double distance = distances[shot];
                boolean aiming = shot == 2;
                var hostile = EntityType.ZOMBIE.create(level);
                fireAt(test, player, scope, origin, hostile, distance, aiming);
                test.assertTrue(advancement.isDone() == (distance == 84.0 && !aiming),
                        "Only an unscoped kill strictly past 80 blocks must count");
            }
            test.assertTrue(player.totalExperience - xp == 100, "White Death must grant exactly 100 XP");
            test.assertTrue(!progress(player, "aye_captain").isDone(), "Ordinary mobs must not count as captains");
            fireAt(test, player, scope, origin, ModEntityTypes.DROWNED_CAPTAIN.get().create(level), 45, false);
            test.assertTrue(progress(player, "aye_captain").isDone(),
                    "A final player rifle hit on the actual Captain must award the vanilla kill criterion");
            test.succeed();
        } finally {
            level.getServer().setDifficulty(difficulty, true);
            closePlayer(player);
        }
    }

    private static void fireAt(GameTestHelper test, ServerPlayer player, ItemStack rifle, Vec3 origin,
                               Mob target, double distance, boolean aiming) throws ReflectiveOperationException {
        var level = test.getLevel();
        target.setNoAi(true);
        target.setHealth(1.0F);
        player.moveTo(origin.x, origin.y - player.getEyeHeight(), origin.z, -90, 0);
        player.stopUsingItem();
        player.getCooldowns().removeCooldown(rifle.getItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, rifle);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, rifle, tag -> tag.putBoolean("aquatic_expansion:loaded", true));
        if (aiming) {
            player.startUsingItem(InteractionHand.MAIN_HAND);
        }
        test.assertTrue(FlintlockItem.fireSelected(player), "Rifle must fire using the normal server entry point");
        var pellets = level.getEntitiesOfClass(FlintlockPellet.class, AABB.ofSize(origin, 3, 3, 3));
        test.assertTrue(pellets.size() == 1, "Expected one live slug");
        var pellet = pellets.get(0);
        // Supply an exact collision independently of chunk tracking and test-world terrain.
        Vec3 contact = pellet.position().add(distance, 0, 0);
        target.setPos(contact.x + target.getBbWidth() / 2, contact.y - 0.85, contact.z);
        player.moveTo(contact.x, contact.y + 3, contact.z, -90, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        pellet.setPos(contact.subtract(1, 0, 0));
        var damage = FlintlockPellet.class.getDeclaredMethod("damageEntity", EntityHitResult.class, Vec3.class);
        damage.setAccessible(true);
        try {
            damage.invoke(pellet, new EntityHitResult(target, contact), contact);
            test.assertTrue(!target.isAlive(), "Slug must kill the target at the supplied contact point");
        } finally {
            pellet.discard();
        }
        target.discard();
    }

    private static ServerPlayer testPlayer(GameTestHelper test) {
        var level = test.getLevel();
        var player = aquaticexpansion.gametest.TestSupport.survivalPlayer(level);
        var pos = test.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.initInventoryMenu();
        level.addNewPlayer(player);
        return player;
    }

    private static void closePlayer(ServerPlayer player) {
        player.getAdvancements().stopListening();
        player.discard();
    }

    private static void setBucketVariant(AbstractBreedableMarineFish fish, String variant) {
        var bucketData = new CompoundTag();
        bucketData.putString("Variant", variant);
        fish.loadFromBucketTag(bucketData);
    }

    private static void capture(GameTestHelper test, ServerPlayer player, Mob creature) {
        creature.setPos(player.position());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(creature.interact(player, InteractionHand.MAIN_HAND).consumesAction() && creature.isRemoved(),
                "Creature must accept a water bucket in its real interaction path: " + creature.getType());
    }

    private static net.minecraft.advancements.AdvancementHolder advancement(ServerPlayer player, String id) {
        return player.server.getAdvancements().get(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, id));
    }

    private static AdvancementProgress progress(ServerPlayer player, String id) {
        return player.getAdvancements().getOrStartProgress(advancement(player, id));
    }
}
