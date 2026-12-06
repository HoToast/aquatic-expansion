package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.entity.monster.DrownedSailor;
import aquaticexpansion.entity.projectile.FlintlockCombat;
import aquaticexpansion.mixin.StructureTemplateAccess;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.world.ShipwreckCrewSpawns;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces.ShipwreckPiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;




@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShipwreckCrewGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final String BATCH = "shipwreck_crew";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void shipwreckRollUsesExactThirtyPercent(GameTestHelper test) {
        var expected = RandomSource.create(482315L);
        var actual = RandomSource.create(482315L);
        var seen = new boolean[100];
        var sailorCounts = new int[4];
        var sailorRandom = RandomSource.create(55425L);
        for (int i = 0; i < 5_000; i++) {
            int roll = expected.nextInt(100);
            seen[roll] = true;
            test.assertTrue(ShipwreckCrewSpawns.rollCaptain(actual) == (roll < 30),
                    "Captain should appear on rolls 0–29 only, incorrect result for " + roll);
            int sailors = ShipwreckCrewSpawns.rollSailorCount(sailorRandom);
            test.assertTrue(sailors >= 2 && sailors <= 5, "A shipwreck must roll two to five sailors");
            sailorCounts[sailors - 2]++;
        }
        for (boolean seenRoll : seen) {
            test.assertTrue(seenRoll, "The fixture must exercise every captain roll, including 29 and 30");
        }
        for (int count : sailorCounts) {
            test.assertTrue(count > 1_100 && count < 1_400, "Expected uniform sailor counts from two to five");
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 180)
    public static void vanillaShipwreckPlacesAdultCrewInOnlyOneChunk(GameTestHelper test) {
        boolean sawCaptain = false;
        boolean sawNoCaptain = false;
        for (int i = 0; i < 16 && !(sawCaptain && sawNoCaptain); i++) {
            boolean captain = placeShipwreck(test, new ChunkPos(310 + i * 9, 240 + i * 5), i % 2 == 1);
            sawCaptain |= captain;
            sawNoCaptain |= !captain;
        }
        test.assertTrue(sawCaptain && sawNoCaptain, "Expected generated wrecks with and without a captain");
        test.succeed();
    }

    private static boolean placeShipwreck(GameTestHelper test, ChunkPos startChunk, boolean beached) {
        return placeShipwreck(test, startChunk, beached, "rightsideup_full", Rotation.NONE, Mirror.NONE);
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 660)
    public static void crewSpawnWithinEightBlocksOnAllVanillaShipwreckTemplates(GameTestHelper test) {
        var variants = List.of("with_mast", "with_mast_degraded", "rightsideup_full", "rightsideup_full_degraded",
                "rightsideup_fronthalf", "rightsideup_fronthalf_degraded", "rightsideup_backhalf",
                "rightsideup_backhalf_degraded", "sideways_full", "sideways_full_degraded",
                "sideways_fronthalf", "sideways_fronthalf_degraded", "sideways_backhalf",
                "sideways_backhalf_degraded", "upsidedown_full", "upsidedown_full_degraded",
                "upsidedown_fronthalf", "upsidedown_fronthalf_degraded", "upsidedown_backhalf",
                "upsidedown_backhalf_degraded");
        for (int i = 0; i < variants.size(); i++) {
            var template = variants.get(i);
            var rotation = Rotation.values()[i % Rotation.values().length];
            placeShipwreck(test, new ChunkPos(450 + i * 7, 310), i < 14 && i % 2 == 0,
                    template, rotation, Mirror.NONE);
        }
        placeShipwreck(test, new ChunkPos(610, 310), false, "sideways_full", Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        test.succeed();
    }

    private static boolean placeShipwreck(GameTestHelper test, ChunkPos startChunk, boolean beached, String template,
                                          Rotation rotation, Mirror mirror) {
        var level = test.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var structure = registry.getOrThrow(beached ? BuiltinStructures.SHIPWRECK_BEACHED : BuiltinStructures.SHIPWRECK);
        var templateOrigin = new BlockPos(startChunk.getMaxBlockX() - 3, 90, startChunk.getMaxBlockZ() - 3);
        var piece = new ShipwreckPiece(level.getStructureManager(), ResourceLocation.withDefaultNamespace("shipwreck/" + template),
                templateOrigin, rotation, beached);
        piece.placeSettings().setMirror(mirror);
        var firstBounds = piece.template().getBoundingBox(piece.placeSettings(), piece.templatePosition());
        // Place the center directly across the boundary so the owner and its neighbor both contain hull blocks.
        int centerX = startChunk.getMaxBlockX() + 1;
        piece.move(centerX - firstBounds.getCenter().getX(), 0, 0);
        var templateBounds = piece.template().getBoundingBox(piece.placeSettings(), piece.templatePosition());
        var start = new StructureStart(structure, startChunk, 0, new PiecesContainer(List.of(piece)));
        var owner = new ChunkPos(templateBounds.getCenter());
        var chunks = new HashMap<ChunkPos, ProtoChunk>();
        test.assertTrue(!owner.equals(startChunk), "Fixture must put the shipwreck center across a chunk boundary");
        placeChunk(start, makeRegion(level, startChunk, chunks, beached), startChunk);
        test.assertTrue(chunks.values().stream().allMatch(chunk -> chunk.getEntities().isEmpty()),
                "A non-owner chunk placed crew early");

        var region = makeRegion(level, owner, chunks, beached);
        placeChunk(start, region, owner);
        var anchor = piece.getBoundingBox().getCenter();
        var saved = chunks.get(owner).getEntities();
        int sailors = 0;
        int captains = 0;
        for (CompoundTag entity : saved) {
            test.assertTrue(!entity.getBoolean("IsBaby"), "World generation saved a baby shipwreck mob");
            var mob = EntityType.create(entity, level).orElseThrow();
            test.assertTrue(region.noCollision(mob.getBoundingBox()), "Shipwreck crew intersects a block");
            test.assertTrue(isNearPlacedHull(region, piece, owner, mob.position()),
                    "Crew is farther than 8 blocks from the placed " + template + " hull (" + rotation + ")");
            if (mob instanceof DrownedSailor) {
                sailors++;
                test.assertTrue(anchor.equals(NbtUtils.readBlockPos(entity, "Shipwreck").orElseThrow())
                                && entity.getString("ShipwreckDimension").equals(level.dimension().location().toString()),
                        "Generated sailor did not save shipwreck ownership");
            } else if (mob instanceof DrownedCaptain) {
                captains++;
                test.assertTrue(anchor.equals(NbtUtils.readBlockPos(entity, "Shipwreck").orElseThrow()),
                        "Generated captain did not save its shipwreck's center");
            }
        }
        test.assertTrue(sailors >= 2 && sailors <= 5 && captains <= 1 && saved.size() == sailors + captains,
                "Dependent or duplicate shipwreck crew counts: sailors=" + sailors + ", captains=" + captains);
        placeChunk(start, region, owner);
        placeChunk(start, makeRegion(level, startChunk, chunks, beached), startChunk);
        test.assertTrue(saved.size() == sailors + captains && chunks.get(startChunk).getEntities().isEmpty(),
                "A repeat placement generated crew again");

        var chunk = chunks.get(owner);
        chunk.setPersistedStatus(ChunkStatus.FEATURES);
        var serialized = ChunkSerializer.write(level, chunk);
        test.assertTrue(serialized.getString("Status").endsWith("features")
                        && serialized.getList("entities", Tag.TAG_COMPOUND).size() == sailors + captains,
                "Chunk save must retain its completed feature stage and crew NBT");
        return captains == 1;
    }

    private static boolean isNearPlacedHull(WorldGenRegion region, ShipwreckPiece piece, ChunkPos owner, Vec3 feet) {
        var settings = piece.placeSettings();
        var palette = ((StructureTemplateAccess) piece.template()).aquaticExpansion$getPalettes().get(0);
        for (var block : palette.blocks()) {
            BlockPos pos = StructureTemplate.calculateRelativePosition(settings, block.pos()).offset(piece.templatePosition());
            if (!new ChunkPos(pos).equals(owner) || block.state().isAir() || block.state().is(Blocks.STRUCTURE_BLOCK)) {
                continue;
            }
            var placed = region.getBlockState(pos);
            if (placed.is(block.state().getBlock()) && placed.getCollisionShape(region, pos).toAabbs().stream()
                    .anyMatch(box -> box.move(pos).distanceToSqr(feet) <= 64.0D)) {
                return true;
            }
        }
        return false;
    }

    @GameTest(template = TEMPLATE, batch = "sailor_territory", timeoutTicks = 1050)
    public static void boundSailorPursuesReturnsAndPersistsItsHorizontalTerritory(GameTestHelper test) {
        var level = test.getLevel();
        // Keep the high-altitude corridor beside the GameTest's active chunks.
        var center = test.absolutePos(new BlockPos(2, 2, 2)).offset(-26, 0, 0)
                .atY(level.getMaxBuildHeight() - 16);
        var initial = Vec3.atBottomCenterOf(center.offset(31, 0, 0));
        var type = ModEntityTypes.DROWNED_SAILOR.get();
        var bound = type.create(level);
        bound.setPos(initial);
        bound.bindShipwreck(center);
        bound.setPersistenceRequired();
        var stored = bound.saveWithoutId(new CompoundTag());
        var sailor = type.create(level);
        sailor.load(stored);
        test.assertTrue(center.equals(NbtUtils.readBlockPos(stored, "Shipwreck").orElseThrow())
                        && level.dimension().location().toString().equals(stored.getString("ShipwreckDimension")),
                "The saved sailor must contain the center and dimension");
        test.assertTrue(sailor.isWithinRestriction(center.offset(40, 100, 0))
                        && !sailor.isWithinRestriction(center.offset(41, 0, 0)),
                "The restored territory must measure XZ only and include 40 blocks");
        stored.remove("Shipwreck");
        stored.remove("ShipwreckDimension");
        var legacy = type.create(level);
        legacy.load(stored);
        test.assertTrue(legacy.isWithinRestriction(center.offset(41, 0, 0)),
                "Legacy or unbound sailors must not acquire a shipwreck by proximity");

        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SailorTerritoryTest")) {
            @Override
            public boolean isInWater() {
                return true; // Drowned keep their vanilla daytime rule for targets.
            }
        };
        player.setPos(Vec3.atBottomCenterOf(center.offset(38, 0, 0)));
        new TerritoryTrial(test, center, sailor, player).prepare();
    }

    private enum TerritoryPhase {
        LOADING, PURSUING, LOSING_TARGET, HOLDING_BOUNDARY, RETURNING, REACQUIRING
    }

    private static final class TerritoryTrial {
        private final GameTestHelper test;
        private final ServerLevel level;
        private final BlockPos center;
        private final DrownedSailor sailor;
        private final FakePlayer player;
        private final List<ChunkPos> chunks;
        private final List<ChunkPos> forcedChunks = new ArrayList<>();
        private final double initialX;
        private TerritoryPhase phase = TerritoryPhase.LOADING;
        private long phaseStart;
        private Vec3 lastReturnPosition;

        private TerritoryTrial(GameTestHelper test, BlockPos center, DrownedSailor sailor, FakePlayer player) {
            this.test = test;
            this.level = test.getLevel();
            this.center = center;
            this.sailor = sailor;
            this.player = player;
            this.initialX = sailor.getX();
            this.chunks = ChunkPos.rangeClosed(new ChunkPos(center.offset(26, 0, -3)),
                    new ChunkPos(center.offset(60, 0, 3))).toList();
        }

        private void prepare() {
            var min = center.offset(26, -1, -3);
            var max = center.offset(60, 4, 3);
            try {
                // Keep the remote corridor active while the test has no nearby connected player.
                for (var chunk : chunks) {
                    if (level.setChunkForced(chunk.x, chunk.z, true)) {
                        forcedChunks.add(chunk);
                    }
                }
                // The corridor keeps adjacent tests, terrain, sunlight and water out of this land-path test.
                for (var pos : BlockPos.betweenClosed(min, max)) {
                    boolean shell = pos.getX() == min.getX() || pos.getX() == max.getX()
                            || pos.getY() == min.getY() || pos.getY() == max.getY()
                            || pos.getZ() == min.getZ() || pos.getZ() == max.getZ();
                    level.setBlock(pos, (shell ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                }
                phaseStart = test.getTick();
                test.onEachTick(this::tick);
            } catch (RuntimeException failure) {
                cleanup();
                throw failure;
            }
        }

        private void tick() {
            try {
                if (phase != TerritoryPhase.LOADING) {
                    test.assertTrue(sailor.isAlive() && level.isPositionEntityTicking(sailor.blockPosition()),
                            "Test sailor stopped ticking during " + phase);
                    if (phase != TerritoryPhase.RETURNING) {
                        test.assertTrue(sailor.isWithinRestriction(), "Sailor actively crossed the 40-block boundary");
                    }
                }
                long elapsed = test.getTick() - phaseStart;
                switch (phase) {
                    case LOADING -> {
                        if (chunks.stream().allMatch(chunk -> level.isPositionEntityTicking(
                                chunk.getMiddleBlockPosition(center.getY())))) {
                            test.assertTrue(level.addFreshEntity(sailor), "Could not spawn the reloaded sailor");
                            level.players().add(player);
                            advance(TerritoryPhase.PURSUING);
                        } else {
                            requireProgress(elapsed, 600, "Test corridor chunks did not become entity-ticking");
                        }
                    }
                    case PURSUING -> {
                        if (sailor.getTarget() == player && sailor.getX() > initialX + 1.0D) {
                            player.setPos(Vec3.atBottomCenterOf(center.offset(49, 0, 0)));
                            advance(TerritoryPhase.LOSING_TARGET);
                        } else {
                            requireProgress(elapsed, 100, "Sailor did not acquire and pursue the inside player");
                        }
                    }
                    case LOSING_TARGET -> {
                        if (sailor.getTarget() == null) {
                            advance(TerritoryPhase.HOLDING_BOUNDARY);
                        } else {
                            requireProgress(elapsed, 20, "Sailor retained the escaping player");
                        }
                    }
                    case HOLDING_BOUNDARY -> {
                        test.assertTrue(sailor.getTarget() == null, "Sailor reacquired the escaping player outside");
                        if (elapsed >= 20) {
                            double outsideX = center.getX() + 47.5D;
                            sailor.move(MoverType.SELF, new Vec3(outsideX - sailor.getX(), 0.0D, 0.0D));
                            test.assertTrue(!sailor.isWithinRestriction(), "External motion did not take the sailor outside");
                            lastReturnPosition = sailor.position();
                            advance(TerritoryPhase.RETURNING);
                        }
                    }
                    case RETURNING -> {
                        var pos = sailor.position();
                        test.assertTrue(pos.distanceToSqr(lastReturnPosition) < 1.0D,
                                "Sailor jumped instead of walking back");
                        test.assertTrue(sailor.getTarget() == null, "Returning sailor resumed chasing the outside player");
                        lastReturnPosition = pos;
                        double dx = pos.x - (center.getX() + 0.5D);
                        double dz = pos.z - (center.getZ() + 0.5D);
                        if (dx * dx + dz * dz <= 38.0D * 38.0D) {
                            player.setPos(Vec3.atBottomCenterOf(center.offset(32, 0, 0)));
                            advance(TerritoryPhase.REACQUIRING);
                        } else {
                            requireProgress(elapsed, 160, "Displaced sailor did not walk back to the inner boundary");
                        }
                    }
                    case REACQUIRING -> {
                        if (sailor.getTarget() == player) {
                            cleanup();
                            test.succeed();
                        } else {
                            requireProgress(elapsed, 100, "Returned sailor did not reacquire the inside player");
                        }
                    }
                }
            } catch (RuntimeException failure) {
                cleanup();
                throw failure;
            }
        }

        private void advance(TerritoryPhase next) {
            phase = next;
            phaseStart = test.getTick();
        }

        private void requireProgress(long elapsed, int timeLimit, String message) {
            if (elapsed >= timeLimit) {
                test.fail(message + " (phase=" + phase + ", ticks=" + elapsed + ", entity age=" + sailor.tickCount
                        + ", sailor=" + sailor.position() + ", player=" + player.position()
                        + ", target=" + sailor.getTarget() + ", path=" + sailor.getNavigation().getPath() + ")");
            }
        }

        private void cleanup() {
            level.players().remove(player);
            sailor.discard();
            for (var chunk : forcedChunks) {
                level.setChunkForced(chunk.x, chunk.z, false);
            }
        }
    }

    private static WorldGenRegion makeRegion(ServerLevel level, ChunkPos center, Map<ChunkPos, ProtoChunk> chunks,
                                             boolean beached) {
        var step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        var cache = StaticCache2D.<GenerationChunkHolder>create(center.x, center.z,
                step.directDependencies().getRadius(), (x, z) -> {
                    var chunk = chunks.computeIfAbsent(new ChunkPos(x, z), pos -> makeChunk(level, pos, beached));
                    return new GenerationChunkHolder(chunk.getPos()) {
                        @Override
                        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
                            return chunk;
                        }
                        @Override
                        public int getTicketLevel() {
                            return 0;
                        }
                        @Override
                        public int getQueueLevel() {
                            return 0;
                        }
                    };
                });
        return new WorldGenRegion(level, cache, step, chunks.get(center));
    }

    private static ProtoChunk makeChunk(ServerLevel level, ChunkPos pos, boolean beached) {
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level,
                level.registryAccess().registryOrThrow(Registries.BIOME), null);
        int waterDepth = beached ? 0 : 12;
        for (BlockPos block : BlockPos.betweenClosed(pos.getMinBlockX(), 60, pos.getMinBlockZ(),
                pos.getMaxBlockX(), 60 + waterDepth, pos.getMaxBlockZ())) {
            chunk.setBlockState(block, (block.getY() == 60 ? Blocks.STONE : Blocks.WATER).defaultBlockState(), false);
        }
        chunk.setPersistedStatus(ChunkStatus.CARVERS);
        return chunk;
    }

    private static void placeChunk(StructureStart start, WorldGenRegion region, ChunkPos chunk) {
        var bounds = new BoundingBox(chunk.getMinBlockX(), region.getMinBuildHeight(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX(), region.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
        var level = region.getLevel();
        start.placeInChunk(region, level.structureManager().forWorldGenRegion(region), level.getChunkSource().getGenerator(),
                RandomSource.create(chunk.toLong()), bounds, chunk);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void sailorEquipmentAndOutfitsPersistWithExpectedWeights(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(2, 2, 2));
        var type = ModEntityTypes.DROWNED_SAILOR.get();
        var captain = ModEntityTypes.DROWNED_CAPTAIN.get().create(level);
        var vanilla = EntityType.DROWNED.create(level);
        test.assertTrue(captain.getHealth() == 70.0F && captain.getMaxHealth() == 70.0F
                        && captain.getAttributeBaseValue(Attributes.KNOCKBACK_RESISTANCE) == 0.4
                        && captain.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)
                        == vanilla.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * 1.66
                        && captain.getBbWidth() == vanilla.getBbWidth() * 1.2F
                        && captain.getBbHeight() == vanilla.getBbHeight() * 1.2F,
                "Unexpected captain base attributes or adult dimensions");
        Map<Item, Integer> weapons = new HashMap<>();
        int[] outfits = new int[3];
        for (int i = 0; i < 1_200; i++) {
            var sailor = type.create(level);
            sailor.getRandom().setSeed(RandomSource.create(i * 199_967L).nextLong());
            sailor.finalizeSpawn(level, level.getCurrentDifficultyAt(origin), MobSpawnType.COMMAND, null);
            weapons.merge(sailor.getMainHandItem().getItem(), 1, Integer::sum);
            outfits[sailor.outfit()]++;
            if (i < 30) {
                var restored = type.create(level);
                restored.load(sailor.saveWithoutId(new CompoundTag()));
                test.assertTrue(restored.outfit() == sailor.outfit() && restored.getMainHandItem().is(sailor.getMainHandItem().getItem())
                                && restored.getMaxHealth() == 20.0F,
                        "Sailor outfit, health, or weapon changed on save and load");
            }
        }
        test.assertTrue(weapons.size() == 4, "Expected the four specified sailor weapons");
        assertWeaponCount(test, weapons, ModItems.IRON_CUTLASS.get(), 420);
        assertWeaponCount(test, weapons, ModItems.RUSTED_CUTLASS.get(), 180);
        assertWeaponCount(test, weapons, Items.IRON_SWORD, 420);
        assertWeaponCount(test, weapons, ModItems.FLINTLOCK_PISTOL.get(), 180);
        for (int count : outfits) {
            test.assertTrue(count > 325 && count < 475, "Sailor outfit frequency is out of range");
        }
        test.succeed();
    }

    private static void assertWeaponCount(GameTestHelper test, Map<Item, Integer> counts, Item weapon, int expected) {
        test.assertTrue(Math.abs(counts.getOrDefault(weapon, 0) - expected) <= 60,
                "Unexpected sailor weapon frequency for " + weapon + ": " + counts);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void crewBladeDamageUsesDifficultyExactlyOnce(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var original = level.getDifficulty();
        var sailor = ModEntityTypes.DROWNED_SAILOR.get().create(level);
        var captain = ModEntityTypes.DROWNED_CAPTAIN.get().create(level);
        var ordinary = EntityType.DROWNED.create(level);
        captain.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.SEA_PLATINUM_CUTLASS.get()));
        try {
            var difficulties = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
            for (int i = 0; i < difficulties.size(); i++) {
                server.setDifficulty(difficulties.get(i), true);
                assertHit(test, sailor, ModItems.IRON_CUTLASS.get(), 5 + i);
                assertHit(test, sailor, ModItems.RUSTED_CUTLASS.get(), 3 + i);
                assertHit(test, sailor, Items.IRON_SWORD, 6 + i);
                assertHit(test, captain, ModItems.SEA_PLATINUM_CUTLASS.get(), 8 + 2 * i);

                var reference = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                ordinary.doHurtTarget(reference);
                assertHit(test, sailor, ModItems.FLINTLOCK_PISTOL.get(), reference.getMaxHealth() - reference.getHealth());
                sailor.performRangedAttack(reference, 1.0F);
            }
        } finally {
            server.setDifficulty(original, true);
        }
        test.succeed();
    }

    private static void assertHit(GameTestHelper test, Drowned attacker, Item weapon, float damage) {
        attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
        var victim = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        test.assertTrue(attacker.doHurtTarget(victim) && victim.getMaxHealth() - victim.getHealth() == damage,
                weapon + " on " + test.getLevel().getDifficulty() + " should deal " + damage + " HP to a player");
    }

    @GameTest(template = "predator_waterway", batch = BATCH, timeoutTicks = 90)
    public static void sailorBladeHitsWhenSwingStartsAndKeepsItsCooldown(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 2, 13, 4, 6)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var sailor = test.spawn(ModEntityTypes.DROWNED_SAILOR.get(), 5.5F, 2, 4.5F);
        sailor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.IRON_CUTLASS.get()));
        var target = test.spawn(EntityType.IRON_GOLEM, 6.5F, 2, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        sailor.setTarget(target);
        var targetPosition = target.position();
        var hits = new SailorHitLog(sailor, target);
        NeoForge.EVENT_BUS.register(hits);
        test.onEachTick(() -> {
            target.setPos(targetPosition);
            target.setDeltaMovement(Vec3.ZERO);
        });
        test.runAtTickTime(65, () -> {
            try {
                test.assertTrue(hits.times.size() >= 2 && hits.allAtSwingStart, "Blade must deal damage at swing tick zero");
                for (int i = 1; i < hits.times.size(); i++) {
                    test.assertTrue(hits.times.get(i) - hits.times.get(i - 1) >= 20, "Blade hit before its cooldown ended");
                }
                test.succeed();
            } finally {
                NeoForge.EVENT_BUS.unregister(hits);
                target.discard();
                sailor.discard();
            }
        });
    }

    private static final class SailorHitLog {
        private final DrownedSailor sailor;
        private final LivingEntity target;
        private final List<Long> times = new ArrayList<>();
        private boolean allAtSwingStart = true;

        private SailorHitLog(DrownedSailor sailor, LivingEntity target) {
            this.sailor = sailor;
            this.target = target;
        }

        @SubscribeEvent
        public void record(LivingDamageEvent.Post event) {
            if (event.getEntity() == target && event.getSource().getEntity() == sailor && event.getNewDamage() > 0.0F) {
                times.add(sailor.level().getGameTime());
                allAtSwingStart &= sailor.bladeSwingTicks(0.0F) == 0.0F;
            }
        }
    }

    @GameTest(template = "predator_waterway", batch = BATCH, timeoutTicks = 185)
    public static void captainSwitchesInWaterWithoutResettingShotCooldown(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 2, 13, 4, 6)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var captain = test.spawn(ModEntityTypes.DROWNED_CAPTAIN.get(), 1.65F, 1.5F, 4.5F);
        var target = test.spawn(EntityType.IRON_GOLEM, 13.25F, 1.5F, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        captain.setNoGravity(true);
        captain.setTarget(target);
        var far = target.position();
        var direction = far.subtract(captain.position()).normalize();
        var middle = captain.position().add(direction.scale(4.5));
        var near = captain.position().add(direction.scale(2.75));
        long[] firstShot = {-1};
        boolean[] switchedBack = {false};
        test.onEachTick(() -> {
            long now = test.getLevel().getGameTime();
            int remaining = FlintlockCombat.captainRegenerationRemaining(captain);
            if (firstShot[0] < 0) {
                if (captain.action() == DrownedCaptain.Action.WEAPON_SWITCH_TO_RANGED) {
                    boolean gun = captain.getMainHandItem().is(ModItems.BARNACLE_FLINTLOCK.get());
                    test.assertTrue(gun == (captain.actionTicks(0.0F) >= 4.0F), "Gun must appear at switch tick four");
                }
                if (remaining > 0) {
                    test.assertTrue(captain.isInWater() && captain.getMainHandItem().is(ModItems.BARNACLE_FLINTLOCK.get()),
                            "Captain should fire underwater after equipping the gun");
                    test.assertTrue(captain.action() == DrownedCaptain.Action.GUN_FIRE && captain.actionTicks(0.0F) == 0.0F,
                            "The captain gun must fire when its action starts");
                    firstShot[0] = now + remaining - 120;
                    target.setPos(middle);
                }
                return;
            }
            if (now - firstShot[0] <= 20) {
                test.assertTrue(captain.getMainHandItem().is(ModItems.BARNACLE_FLINTLOCK.get())
                                && captain.action() != DrownedCaptain.Action.WEAPON_SWITCH_TO_MELEE,
                        "The captain must keep ranged mode between the thresholds");
                if (now - firstShot[0] == 20) target.setPos(near);
                return;
            }
            if (!switchedBack[0] && captain.getMainHandItem().is(ModItems.SEA_PLATINUM_CUTLASS.get())) {
                switchedBack[0] = true;
                target.setPos(far.x, far.y, far.z);
            }
            if (remaining > 0 && now + remaining - 120 > firstShot[0]) {
                long gap = now + remaining - 120 - firstShot[0];
                test.assertTrue(switchedBack[0] && gap >= 120 && gap <= 122,
                        "Weapon switching changed the 120-tick shot interval: " + gap);
                var saved = captain.saveWithoutId(new CompoundTag());
                var restored = ModEntityTypes.DROWNED_CAPTAIN.get().create(test.getLevel());
                restored.load(saved);
                var stowed = ItemStack.parseOptional(captain.registryAccess(), saved.getCompound("StowedWeapon"));
                test.assertTrue(restored.getMainHandItem().is(ModItems.BARNACLE_FLINTLOCK.get())
                                && stowed.is(ModItems.SEA_PLATINUM_CUTLASS.get())
                                && FlintlockCombat.captainRegenerationRemaining(restored) == remaining,
                        "Captain must persist both distinct weapons and the current cooldown");
                captain.discard();
                target.discard();
                test.succeed();
            }
        });
    }

    private enum CutlassTarget { CLEAR, OUT_OF_RANGE, WALL, ENTITY }

    @GameTest(template = "predator_waterway", batch = BATCH)
    public static void captainCutlassConnectsAtOneBlockGapWhenSwingStarts(GameTestHelper test) {
        checkCaptainCutlassPath(test, CutlassTarget.CLEAR);
    }

    @GameTest(template = "predator_waterway", batch = BATCH)
    public static void captainCutlassMissesPastOneBlockGap(GameTestHelper test) {
        checkCaptainCutlassPath(test, CutlassTarget.OUT_OF_RANGE);
    }

    @GameTest(template = "predator_waterway", batch = BATCH)
    public static void captainCutlassCannotHitThroughAWall(GameTestHelper test) {
        checkCaptainCutlassPath(test, CutlassTarget.WALL);
    }

    @GameTest(template = "predator_waterway", batch = BATCH)
    public static void captainCutlassCannotHitThroughAnEntity(GameTestHelper test) {
        checkCaptainCutlassPath(test, CutlassTarget.ENTITY);
    }

    private static void checkCaptainCutlassPath(GameTestHelper test, CutlassTarget scenario) {
        for (var pos : BlockPos.betweenClosed(1, 1, 2, 7, 4, 6)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var captain = test.spawn(ModEntityTypes.DROWNED_CAPTAIN.get(), 2.5F, 2.0F, 4.5F);
        var target = test.spawn(EntityType.IRON_GOLEM, 5.0F, 2.0F, 4.5F);
        captain.setNoGravity(true);
        captain.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0);
        target.setNoAi(true);
        target.setNoGravity(true);
        double combinedHalfWidth = (captain.getBoundingBox().getXsize() + target.getBoundingBox().getXsize()) * 0.5;
        target.setPos(captain.getX() + combinedHalfWidth + 1.0, captain.getY(), captain.getZ());
        switch (scenario) {
            case CLEAR -> { }
            case OUT_OF_RANGE -> target.setPos(target.position().add(0.01, 0, 0));
            case WALL -> {
                test.setBlock(new BlockPos(3, 2, 4), Blocks.STONE);
                test.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
            }
            case ENTITY -> test.spawn(EntityType.ARMOR_STAND, 3.5F, 2.0F, 4.5F).setNoGravity(true);
        }
        captain.setTarget(target);
        float health = target.getHealth();
        if (scenario != CutlassTarget.CLEAR) {
            test.runAfterDelay(24, () -> {
                test.assertTrue(target.getHealth() == health, "The cutlass must miss for " + scenario);
                test.succeed();
            });
            return;
        }
        int damage = switch (test.getLevel().getDifficulty()) {
            case EASY -> 8;
            case HARD -> 12;
            default -> 10;
        };
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(captain.action() == DrownedCaptain.Action.MELEE, "Waiting for cutlass swing"))
                .thenExecute(() -> test.assertTrue(captain.actionTicks(0.0F) == 0.0F && target.getHealth() == health - damage,
                        "Cutlass damage must be applied on the same tick the swing starts"))
                .thenIdle(19)
                .thenExecute(() -> test.assertTrue(target.getHealth() == health - damage,
                        "No extra cutlass damage before the 20-tick cooldown ends"))
                .thenSucceed();
    }

    @GameTest(template = "predator_waterway", batch = BATCH, timeoutTicks = 150)
    public static void captainReturnsToShipwreckWithoutHealingAndDiesAfterFiftyTicks(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 2, 13, 4, 6)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var captain = test.spawn(ModEntityTypes.DROWNED_CAPTAIN.get(), 9.5F, 2, 4.5F);
        var target = test.spawn(EntityType.IRON_GOLEM, 10.5F, 2, 4.5F);
        target.setNoAi(true);
        target.setNoGravity(true);
        var home = test.absolutePos(new BlockPos(2, 2, 4));
        captain.bindShipwreck(home);
        captain.setHealth(29.0F);
        captain.setTarget(target);
        double startingDistance = home.distSqr(captain.blockPosition());
        target.setPos(home.getX() + 49.0, home.getY() + 0.5, home.getZ() + 0.5);
        test.runAfterDelay(4, () -> {
            test.assertTrue(captain.getTarget() == null && captain.action() == DrownedCaptain.Action.NONE,
                    "Captain pursued a target outside its 48-block shipwreck radius");
            test.assertTrue(home.distSqr(captain.blockPosition()) >= startingDistance - 20.0,
                    "Captain teleported while returning to the shipwreck");
            target.discard();
        });
        test.runAfterDelay(85, () -> {
            var restored = ModEntityTypes.DROWNED_CAPTAIN.get().create(test.getLevel());
            restored.load(captain.saveWithoutId(new CompoundTag()));
            test.assertTrue(home.equals(restored.shipwreck()) && home.distSqr(captain.blockPosition()) <= 30.0
                            && captain.getHealth() == 29.0F,
                    "Captain did not return naturally, preserve its shipwreck anchor, and retain damage");
            captain.hurt(captain.damageSources().genericKill(), Float.MAX_VALUE);
            test.assertTrue(captain.isDeadOrDying(), "Captain did not begin its death sequence");
        });
        test.runAfterDelay(130, () -> test.assertTrue(!captain.isRemoved() && captain.deathTime < 50,
                "Captain was removed before the 50-tick death clip ended"));
        test.runAfterDelay(137, () -> {
            test.assertTrue(captain.isRemoved() && captain.deathTime == 50, "Captain did not finish death at tick 50");
            test.succeed();
        });
    }

    @GameTest(template = "predator_waterway", batch = BATCH, timeoutTicks = 70)
    public static void captainKeepsItsDeathAnimationAcrossTerrainAndReload(GameTestHelper test) {
        test.setBlock(new BlockPos(2, 1, 4), Blocks.STONE);
        test.setBlock(new BlockPos(5, 2, 4), Blocks.STONE_SLAB);
        test.setBlock(new BlockPos(6, 2, 4), Blocks.AIR);
        for (var pos : BlockPos.betweenClosed(11, 2, 3, 13, 4, 5)) {
            test.setBlock(pos, Blocks.WATER);
        }
        var type = ModEntityTypes.DROWNED_CAPTAIN.get();
        var flat = test.spawn(type, 2.5F, 2.0F, 4.5F);
        var ledge = test.spawn(type, 6.12F, 2.5F, 4.5F);
        var wet = test.spawn(type, 12.5F, 2.0F, 4.5F);
        var air = test.spawn(type, 9.5F, 4.5F, 4.5F);
        for (var captain : List.of(flat, ledge, wet, air)) {
            captain.setNoAi(true);
            captain.setNoGravity(true);
        }
        ledge.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BARNACLE_FLINTLOCK.get()));
        test.runAfterDelay(5, () -> {
            test.assertTrue(wet.isInWaterOrBubble() && !flat.isInWaterOrBubble() && !ledge.isInWaterOrBubble(),
                    "The death animation fixture must contain separate dry and wet surfaces");
            assertDeathAnimation(test, flat, DrownedCaptain.DeathAnimation.LAND, ModItems.SEA_PLATINUM_CUTLASS.get());
            assertDeathAnimation(test, ledge, DrownedCaptain.DeathAnimation.LAND, ModItems.BARNACLE_FLINTLOCK.get());
            assertDeathAnimation(test, wet, DrownedCaptain.DeathAnimation.WATER, ModItems.SEA_PLATINUM_CUTLASS.get());
            test.assertTrue(!air.onGround() && !air.isInWaterOrBubble(), "Expected an airborne captain outside water");
            assertDeathAnimation(test, air, DrownedCaptain.DeathAnimation.LAND, ModItems.SEA_PLATINUM_CUTLASS.get());
            var wetPosition = wet.position();
            wet.setPos(flat.getX(), flat.getY(), flat.getZ());
            flat.setPos(wetPosition.x, wetPosition.y, wetPosition.z);
        });
        test.runAfterDelay(10, () -> {
            test.assertTrue(flat.isInWaterOrBubble() && !wet.isInWaterOrBubble()
                            && flat.deathAnimation() == DrownedCaptain.DeathAnimation.LAND
                            && wet.deathAnimation() == DrownedCaptain.DeathAnimation.WATER,
                    "Changing from dry land to water or the reverse changed the selected clip");

            var saved = flat.saveWithoutId(new CompoundTag());
            var restored = type.create(test.getLevel());
            restored.load(saved);
            test.assertTrue(restored.deathAnimation() == DrownedCaptain.DeathAnimation.LAND
                            && restored.deathTime == flat.deathTime,
                    "Reloading a corpse must preserve its selected clip and elapsed death ticks");
            saved.remove("LandDeath");
            restored.load(saved);
            test.assertTrue(restored.deathAnimation() == DrownedCaptain.DeathAnimation.WATER,
                    "A legacy corpse must resume the original clip");
        });
        test.runAfterDelay(54, () -> test.assertTrue(!ledge.isRemoved(), "The land clip ended before tick 50"));
        test.runAfterDelay(57, () -> {
            test.assertTrue(ledge.isRemoved() && ledge.deathTime == 50, "The land clip must end at tick 50");
            test.succeed();
        });
    }

    private static void assertDeathAnimation(GameTestHelper test, DrownedCaptain captain,
                                             DrownedCaptain.DeathAnimation expected, Item weapon) {
        captain.hurt(captain.damageSources().genericKill(), Float.MAX_VALUE);
        test.assertTrue(captain.deathAnimation() == expected && captain.getMainHandItem().is(weapon),
                "Wrong death animation or changed main-hand weapon for " + expected);
    }
}
