package aquaticexpansion.entity.fish;

import aquaticexpansion.registry.*;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("aquatic_expansion")
@PrefixGameTestTemplate(false)
public final class BurrowingCrabGameTest {
    private static final String TANK = "sea_urchin_contact";

    @GameTest(template = TANK)
    public static void migrateOnlyLegacyCrabSpeeds(GameTestHelper test) {
        for (var type : List.of(ModEntityTypes.SWIMMING_CRAB.get(), ModEntityTypes.BROWN_CRAB.get())) {
            var crab = type.create(test.getLevel());
            var speed = crab.getAttribute(Attributes.MOVEMENT_SPEED);
            double current = speed.getBaseValue();
            speed.setBaseValue(current * 2);
            var tag = crab.saveWithoutId(new CompoundTag());
            crab.load(tag);
            test.assertTrue(speed.getBaseValue() == current * 2, "New custom speed overwritten");
            tag.remove("CrabSpeedUpdated");
            crab.load(tag);
            test.assertTrue(speed.getBaseValue() == current, "Old base speed survived migration");
            speed.setBaseValue(0.125);
            var custom = crab.saveWithoutId(new CompoundTag());
            custom.remove("CrabSpeedUpdated");
            crab.load(custom);
            test.assertTrue(speed.getBaseValue() == 0.125, "Old custom speed overwritten");
        }
        test.succeed();
    }

    @GameTest(template=TANK)
    public static void spawnPoolsAndFood(GameTestHelper t) {
        var level = t.getLevel();
        var order = List.of("warm_ocean","lukewarm_ocean","deep_lukewarm_ocean","ocean","deep_ocean",
                "cold_ocean","deep_cold_ocean","frozen_ocean","deep_frozen_ocean");
        for (boolean swims : List.of(true,false)) {
            var type = (swims ? ModEntityTypes.SWIMMING_CRAB : ModEntityTypes.BROWN_CRAB).get();
            var weights = swims ? new int[]{6,12,12,7,7,0,0,0,0} : new int[]{0,3,3,7,7,12,12,5,5};
            var mob = type.create(level);
            t.assertTrue(type.getCategory() == ModMobCategories.WATER_BENTHIC && mob.getMaxHealth() == (swims ? 4 : 6)
                    && mob.getAttributeValue(Attributes.MOVEMENT_SPEED) == (swims ? 0.0575 : 0.045), "Crab attributes");
            for (var biome : level.registryAccess().registryOrThrow(Registries.BIOME).holders().toList()) {
                var id = biome.key().location();
                int i = id.getNamespace().equals("minecraft") ? order.indexOf(id.getPath()) : -1;
                int weight = i < 0 ? 0 : weights[i];
                for (var cat : MobCategory.values()) {
                    var rows = biome.value().getMobSettings().getMobs(cat).unwrap().stream().filter(row -> row.type == type).toList();
                    t.assertTrue(cat != type.getCategory() || weight == 0 ? rows.isEmpty() : rows.size() == 1
                            && rows.get(0).getWeight().asInt() == weight && rows.get(0).minCount == 1
                            && rows.get(0).maxCount == (swims ? 3 : 2), "Wrong spawn in " + id);
                }
            }
            var species = EntityType.getKey(type).getPath();
            var raw = (swims ? ModItems.RAW_SWIMMING_CRAB : ModItems.RAW_BROWN_CRAB).get();
            var cooked = (swims ? ModItems.COOKED_SWIMMING_CRAB : ModItems.COOKED_BROWN_CRAB).get();
            t.assertTrue(raw.components().get(DataComponents.FOOD).nutrition() == (swims ? 2 : 3)
                    && Math.abs(raw.components().get(DataComponents.FOOD).saturation() - (swims ? 0.4F : 0.6F)) < 0.0001F
                    && cooked.components().get(DataComponents.FOOD).nutrition() == (swims ? 6 : 7)
                    && Math.abs(cooked.components().get(DataComponents.FOOD).saturation() - (swims ? 7.2F : 8.4F)) < 0.0001, "Food properties");
            for (String device : List.of("smelting","smoking","campfire")) {
                var recipe = level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("aquatic_expansion",
                        "cooked_" + species + "_from_" + device)).orElseThrow();
                t.assertTrue(recipe.value().getIngredients().get(0).test(new ItemStack(raw)) && recipe.value().getResultItem(level.registryAccess()).is(cooked), "Recipe");
            }
            var egg = (swims ? ModItems.SWIMMING_CRAB_SPAWN_EGG : ModItems.BROWN_CRAB_SPAWN_EGG).get();
            t.assertTrue(egg.getType(egg.getDefaultInstance()) == type, "Egg binding");
            for (int y : new int[]{-18,50}) {
                BlockPos p = new BlockPos(t.absolutePos(BlockPos.ZERO).getX(),y,t.absolutePos(BlockPos.ZERO).getZ());
                level.setBlockAndUpdate(p.below(),Blocks.CLAY.defaultBlockState());
                level.setBlockAndUpdate(p,Blocks.WATER.defaultBlockState());
                level.setBlockAndUpdate(p.above(),Blocks.WATER.defaultBlockState());
                t.assertTrue(BurrowingCrab.checkSpawnRules(type,level,MobSpawnType.NATURAL,p,level.random),"Underwater floor");
                level.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
                t.assertTrue(!BurrowingCrab.checkSpawnRules(type,level,MobSpawnType.NATURAL,p,level.random),"Dry spawn");
            }
        }
        for (var block : List.of(Blocks.DIRT,Blocks.SAND,Blocks.GRAVEL,Blocks.CLAY,Blocks.MUD))
            t.assertTrue(block.defaultBlockState().is(BurrowingCrab.SUBSTRATE),"Missing substrate");
        for (var block : List.of(Blocks.RED_SAND,Blocks.SOUL_SAND,Blocks.WHITE_CONCRETE_POWDER,Blocks.STONE))
            t.assertTrue(!block.defaultBlockState().is(BurrowingCrab.SUBSTRATE),"Extra substrate");
        t.succeed();
    }

    private static void floor(GameTestHelper t, boolean wet) {
        for (var p : BlockPos.betweenClosed(0,1,0,12,5,8)) {
            boolean wall = p.getX()==0 || p.getX()==12 || p.getZ()==0 || p.getZ()==8;
            t.setBlock(p, p.getY()==1 ? Blocks.CLAY : wall ? Blocks.GLASS : wet ? Blocks.WATER : Blocks.AIR);
        }
    }

    @GameTest(template=TANK,timeoutTicks=155,batch="burrow_materials")
    public static void bothSpeciesUseEachRealSubstrateAndLeaveWhenItBreaks(GameTestHelper t) {
        var materials = List.of(Blocks.SAND, Blocks.GRAVEL, Blocks.CLAY, Blocks.DIRT, Blocks.MUD, Blocks.STONE);
        var specimens = new LinkedHashMap<BlockPos, BurrowingCrab>();
        for (int i = 0; i < materials.size(); i++) {
            for (int species = 0; species < 2; species++) {
                var feet = new BlockPos(2 + 2 * i, 2, 2 + 2 * species);
                t.setBlock(feet.below(2), Blocks.STONE);
                t.setBlock(feet.below(), materials.get(i));
                for (int y = 0; y < 3; y++) {
                    var cell = feet.above(y);
                    t.setBlock(cell, Blocks.WATER);
                    for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL)
                        t.setBlock(cell.relative(direction), Blocks.GLASS);
                }
                var type = (species == 0 ? ModEntityTypes.SWIMMING_CRAB : ModEntityTypes.BROWN_CRAB).get();
                specimens.put(feet, t.spawn(type, feet.getX()+0.5F, feet.getY(), feet.getZ()+0.5F));
            }
        }
        var predator = t.spawnWithNoFreeWill(ModEntityTypes.HUMPHEAD_WRASSE.get(), 7, 5, 3);
        predator.setNoGravity(true);
        t.runAtTickTime(100, () -> {
            for (var entry : specimens.entrySet()) {
                var feet = entry.getKey();
                var crab = entry.getValue();
                boolean diggable = feet.getX() != 12;
                t.assertTrue((crab.action() == BurrowingCrab.Action.BURIED) == diggable,
                        crab.getType() + " on " + t.getBlockState(feet.below()) + ": " + crab.action());
                t.setBlock(feet.below(), Blocks.STONE);
            }
        });
        t.runAtTickTime(105, () -> {
            for (var crab : specimens.values()) {
                t.assertTrue(crab.action() != BurrowingCrab.Action.BURIED, "Crab stayed buried after substrate removal");
            }
            t.succeed();
        });
    }

    @GameTest(template=TANK,timeoutTicks=180,batch="buried_crabs")
    public static void concealmentDamageAndBuckets(GameTestHelper t) {
        floor(t,true);
        var s=t.spawn(ModEntityTypes.SWIMMING_CRAB.get(),4.5F,2,4.5F);
        var b=t.spawn(ModEntityTypes.BROWN_CRAB.get(),6.5F,2,4.5F);
        var wrasse=t.spawnWithNoFreeWill(ModEntityTypes.HUMPHEAD_WRASSE.get(),6,3,6);
        wrasse.setNoGravity(true);
        var tiger=ModEntityTypes.TIGER_SHARK.get().create(t.getLevel());
        var grouper=ModEntityTypes.GROUPER.get().create(t.getLevel());
        s.setBaby(true);
        s.setCustomName(Component.literal("Sand"));
        t.succeedWhen(()->{
            t.assertTrue(s.action()==BurrowingCrab.Action.BURIED && b.action()==BurrowingCrab.Action.BURIED,"Both must burrow");
            t.assertTrue(!tiger.canAttack(s) && !tiger.canAttack(b) && wrasse.canAttack(s) && wrasse.canAttack(b)
                    && s.isPredator(grouper) && !b.isPredator(grouper), "Predator visibility / species");
            var saved=b.saveWithoutId(new CompoundTag());
            var clone=ModEntityTypes.BROWN_CRAB.get().create(t.getLevel());
            clone.load(saved);
            t.assertTrue(clone.action()==BurrowingCrab.Action.BURIED,"Burrow state on reload");
            var player=new FakePlayer(t.getLevel(),new GameProfile(UUID.randomUUID(),"crab_bucket"));
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WATER_BUCKET));
            var age=s.saveWithoutId(new CompoundTag()).getInt("Age");
            t.assertTrue(s.interact(player,InteractionHand.MAIN_HAND).consumesAction() && s.isRemoved(),"Buried pickup");
            var bucket=player.getMainHandItem();
            t.assertTrue(bucket.is(ModItems.SWIMMING_CRAB_BUCKET.get()) && bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag().getInt("Age")==age,"Bucket age");
            var p=t.absolutePos(new BlockPos(2,2,2));
            ((MobBucketItem)bucket.getItem()).checkExtraContent(player,t.getLevel(),bucket,p);
            var released=t.getLevel().getEntitiesOfClass(BurrowingCrab.class,new AABB(p),c->c.fromBucket());
            t.assertTrue(released.size()==1 && released.get(0).isBaby() && released.get(0).action()==BurrowingCrab.Action.IDLE
                    && released.get(0).getName().getString().equals("Sand"),"Release identity");
            t.assertTrue(b.hurt(t.getLevel().damageSources().mobAttack(wrasse),1) && b.action()==BurrowingCrab.Action.FLEE
                    && tiger.canAttack(b),"Damage must immediately expose crab");
        });
    }

    @GameTest(template=TANK,timeoutTicks=200,batch="crab_breeding")
    public static void breedOnLandAndGrowOnlyInWater(GameTestHelper t) {
        floor(t,false);
        var level=t.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"crab_breeding"));
        for(boolean swimmer:List.of(true,false)) {
            var type=(swimmer?ModEntityTypes.SWIMMING_CRAB:ModEntityTypes.BROWN_CRAB).get();
            float x=swimmer?3:8;
            for(int i=0;i<2;i++){
                var adult=t.spawn(type,x+i,2,4);
                adult.setPos(adult.position().add(0,0.01,0));
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(i==0?Items.KELP:Items.SEAGRASS));
                adult.interact(player,InteractionHand.MAIN_HAND);
                t.assertTrue(adult.isInLove(),"Feeding adult");
            }
        }
        var area=AABB.encapsulatingFullBlocks(t.absolutePos(new BlockPos(0,1,0)),t.absolutePos(new BlockPos(12,5,8)));
        var ages=new HashMap<UUID,Integer>();
        t.runAtTickTime(115,()->{
            var babies=level.getEntitiesOfClass(BurrowingCrab.class,area,BurrowingCrab::isBaby);
            t.assertTrue(babies.size()==2 && babies.get(0).getType()!=babies.get(1).getType(),"One baby per species");
            for(var baby:babies){
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.KELP));
                baby.interact(player,InteractionHand.MAIN_HAND);
                int age=baby.saveWithoutId(new CompoundTag()).getInt("Age");
                t.assertTrue(age==-24000 && player.getMainHandItem().getCount()==1,"Dry growth or dry feeding");
                ages.put(baby.getUUID(),age);
                var bucket=baby.getBucketItemStack();
                baby.saveToBucketTag(bucket);
                baby.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            }
            floor(t,true);
        });
        t.runAtTickTime(150,()->{
            for(var entry:ages.entrySet()){
                var crab=(BurrowingCrab)level.getEntity(entry.getKey());
                int age=crab.saveWithoutId(new CompoundTag()).getInt("Age");
                t.assertTrue(age>entry.getValue() && age<=entry.getValue()+35,"Water growth");
            }
            t.succeed();
        });
    }
}
