package aquaticexpansion.gametest;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ParalysisPotionGameTests {
    private static final String TEMPLATE = "sea_platinum_test";

    @GameTest(template = TEMPLATE)
    public static void paralysisBrewingStandConsumesFuelAndBrewsAllRoutes(GameTestHelper test) {
        var level = test.getLevel();
        var at = test.absolutePos(new BlockPos(2, 2, 2));
        var block = Blocks.BREWING_STAND.defaultBlockState();
        level.setBlockAndUpdate(at, block);
        var stand = (BrewingStandBlockEntity) level.getBlockEntity(at);
        var jellyfish = ModItems.BOUNCING_JELLYFISH.get();
        test.assertTrue(BuiltInRegistries.ITEM.get(id("bouncing_jellyfish")) == jellyfish
                        && jellyfish.getMaxStackSize(new ItemStack(jellyfish)) == 64
                        && !new ItemStack(jellyfish).isDamageableItem() && !new ItemStack(jellyfish).has(DataComponents.FOOD),
                "Bouncing Jellyfish must be an ordinary stackable ingredient");

        var specs = specs();
        var base = specs.get(0);
        var extended = specs.get(1);
        var strong = specs.get(2);
        stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        brew(test, stand, potion(Items.POTION, Potions.AWKWARD), jellyfish, Items.POTION, base, 19);
        brew(test, stand, potion(Items.POTION, base.potion()), Items.REDSTONE, Items.POTION, extended, 18);
        brew(test, stand, potion(Items.POTION, base.potion()), Items.GLOWSTONE_DUST, Items.POTION, strong, 17);
        int fuel = 16;
        for (Spec spec : specs) {
            test.assertTrue(BuiltInRegistries.POTION.get(id(spec.id())) == spec.potion().value()
                            && spec.potion().value().getEffects().size() == 1 && spec.potion().value().getEffects().get(0).getEffect() == ModEffects.PARALYSIS,
                    "Potion must use the registered Paralysis effect: " + spec.id());
            brew(test, stand, potion(Items.POTION, spec.potion()), Items.GUNPOWDER, Items.SPLASH_POTION, spec, fuel--);
            brew(test, stand, potion(Items.SPLASH_POTION, spec.potion()), Items.DRAGON_BREATH, Items.LINGERING_POTION, spec, fuel--);
            test.assertTrue(!level.potionBrewing().hasMix(potion(Items.POTION, spec.potion()), new ItemStack(jellyfish)),
                    "Bouncing Jellyfish requires an awkward potion");
        }
        for (Spec branch : List.of(extended, strong)) {
            for (Item bottle : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
                for (Item reagent : List.of(Items.REDSTONE, Items.GLOWSTONE_DUST)) {
                    test.assertTrue(!level.potionBrewing().hasMix(potion(bottle, branch.potion()), new ItemStack(reagent)),
                            "A completed branch must not brew another level or duration");
                }
            }
        }
        test.assertTrue(!level.potionBrewing().hasMix(potion(Items.POTION, Potions.WATER), new ItemStack(jellyfish)),
                "Water bottles must not skip awkward potions");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void paralysisDrinkingRefreshMilkAndExpiry(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        move(player, test.absoluteVec(new Vec3(2.5, 2, 2.5)));
        var specs = specs();
        for (Spec spec : specs) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
            player.startUsingItem(InteractionHand.MAIN_HAND);
            potion(Items.POTION, spec.potion()).finishUsingItem(level, player);
            effect(test, player, spec.duration(), spec.amplifier());
            if (spec == specs.get(0)) {
                test.assertTrue(Paralysis.isActive(player) && !player.isUsingItem(), "Drinking must use the existing interruption");
                int remaining = Paralysis.remaining(player);
                potion(Items.POTION, specs.get(1).potion()).finishUsingItem(level, player);
                effect(test, player, 1800, 0);
                test.assertTrue(Paralysis.remaining(player) == remaining, "A refreshed potion must not restart the current paralysis bout");
            }
            new ItemStack(Items.MILK_BUCKET).finishUsingItem(level, player);
            test.assertTrue(!player.hasEffect(ModEffects.PARALYSIS) && !Paralysis.isActive(player), "Milk must clear paralysis");
            for (int tick = 0; tick < 25; tick++) player.tick();
        }
        var strong = specs.get(2);
        potion(Items.POTION, strong.potion()).finishUsingItem(level, player);
        for (int tick = 0; tick < strong.duration(); tick++) player.tick();
        test.assertTrue(!player.hasEffect(ModEffects.PARALYSIS) && !Paralysis.isActive(player),
                "Paralysis must clear when its potion expires");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        player.startUsingItem(InteractionHand.MAIN_HAND);
        test.assertTrue(player.isUsingItem(), "The player must be able to use items after recovery");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void paralysisSplashScalesForPlayersAndMobs(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 origin = test.absoluteVec(new Vec3(2.5, 2, 2.5));
        for (Spec spec : specs()) {
            var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            move(player, origin.add(0.5, 0, 0));
            var pig = test.spawn(EntityType.PIG, new Vec3(4.5, 2, 2.5));
            pig.setNoAi(true);
            test.assertTrue(level.addFreshEntity(player), "Could not add the player target");
            try {
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                player.startUsingItem(InteractionHand.OFF_HAND);
                for (int tick = 0; tick < 5; tick++) player.tick();
                test.assertTrue(player.isBlocking(), "The shield must be raised before the splash");
                var splash = new ImpactPotion(level, origin, potion(Items.SPLASH_POTION, spec.potion()));
                splash.impact(new EntityHitResult(player));
                effect(test, player, spec.duration(), spec.amplifier());
                effect(test, pig, spec.duration() / 2, spec.amplifier());
            } finally {
                player.discard();
                pig.discard();
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void paralysisLingeringUsesVanillaDurationAndReapplication(GameTestHelper test) {
        var level = test.getLevel();
        Vec3 origin = test.absoluteVec(new Vec3(2.5, 2, 2.5));
        for (Spec spec : specs()) {
            var pig = test.spawn(EntityType.PIG, new Vec3(2.5, 2, 2.5));
            pig.setNoAi(true);
            var bottle = new ImpactPotion(level, origin, potion(Items.LINGERING_POTION, spec.potion()));
            bottle.impact(new BlockHitResult(origin, Direction.UP, BlockPos.containing(origin).below(), false));
            var clouds = level.getEntitiesOfClass(AreaEffectCloud.class, new AABB(origin, origin).inflate(1));
            test.assertTrue(clouds.size() == 1, "The lingering potion must spawn one vanilla cloud");
            var cloud = clouds.get(0);
            try {
                test.assertTrue(cloud.getRadius() == 3.0F && cloud.getWaitTime() == 10 && cloud.getDuration() == 600,
                        "Vanilla cloud settings must be preserved");
                advanceCloud(cloud, 9);
                test.assertTrue(!pig.hasEffect(ModEffects.PARALYSIS), "The cloud must wait before applying its potion");
                advanceCloud(cloud, 10);
                effect(test, pig, spec.lingering(), spec.amplifier());
                int remaining = Paralysis.remaining(pig);
                pig.getEffect(ModEffects.PARALYSIS).tick(pig, () -> {});
                advanceCloud(cloud, 29);
                effect(test, pig, spec.lingering() - 1, spec.amplifier());
                advanceCloud(cloud, 30);
                effect(test, pig, spec.lingering(), spec.amplifier());
                test.assertTrue(Paralysis.remaining(pig) == remaining,
                        "A cloud refresh must preserve the existing paralysis bout");
            } finally {
                cloud.discard();
                pig.discard();
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void paralysisArrowRecipeAndEntityImpacts(GameTestHelper test) {
        var level = test.getLevel();
        for (Spec spec : specs()) {
            var grid = new TransientCraftingContainer(new CraftingMenu(0, test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory()), 3, 3);
            for (int slot = 0; slot < 9; slot++) {
                grid.setItem(slot, slot == 4 ? potion(Items.LINGERING_POTION, spec.potion()) : new ItemStack(Items.ARROW));
            }
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow().value();
            var arrows = recipe.assemble(grid.asCraftInput(), level.registryAccess());
            test.assertTrue(arrows.is(Items.TIPPED_ARROW) && arrows.getCount() == 8
                            && TestSupport.potionContents(arrows).potion().orElseThrow().value() == spec.potion().value(),
                    "The vanilla arrow recipe must carry the unscaled potion NBT");

            Vec3 position = test.absoluteVec(new Vec3(3.5, 2, 2.5));
            var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            move(player, position);
            test.assertTrue(level.addFreshEntity(player), "Could not add the arrow target");
            try {
                checkArrowHit(test, arrows, player, spec);
            } finally {
                player.discard();
            }
            var pig = test.spawn(EntityType.PIG, new Vec3(3.5, 2, 2.5));
            pig.setNoAi(true);
            try {
                checkArrowHit(test, arrows, pig, spec);
            } finally {
                pig.discard();
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void paralysisSplashAndArrowsUseVanillaDispenser(GameTestHelper test) {
        var level = test.getLevel();
        var at = test.absolutePos(new BlockPos(1, 2, 2));
        var state = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(at, state);
        var dispenser = (DispenserBlockEntity) level.getBlockEntity(at);
        var area = new AABB(at).inflate(2);
        var spec = specs().get(2);
        dispenser.setItem(0, potion(Items.SPLASH_POTION, spec.potion()));
        state.tick(level, at, level.random);
        var splashes = level.getEntitiesOfClass(ThrownPotion.class, area);
        test.assertTrue(splashes.size() == 1 && TestSupport.potionContents(splashes.get(0).getItem()).potion().orElseThrow().value() == spec.potion().value()
                        && dispenser.getItem(0).isEmpty(), "The dispenser must throw the correct vanilla splash bottle");
        splashes.get(0).discard();

        dispenser.setItem(0, potion(Items.TIPPED_ARROW, spec.potion()));
        state.tick(level, at, level.random);
        var arrows = level.getEntitiesOfClass(Arrow.class, area);
        test.assertTrue(arrows.size() == 1 && TestSupport.potionContents(arrows.get(0).getPickupItemStackOrigin()).potion()
                        .map(holder -> holder.value() == spec.potion().value()).orElse(false) && dispenser.getItem(0).isEmpty(),
                "The dispenser must fire a vanilla arrow carrying the registered potion");
        arrows.get(0).discard();
        test.succeed();
    }

    private static void brew(GameTestHelper test, BrewingStandBlockEntity stand, ItemStack input, Item reagent,
                             Item bottle, Spec result, int expectedFuel) {
        for (int slot = 0; slot < 3; slot++) stand.setItem(slot, input.copy());
        stand.setItem(3, new ItemStack(reagent, 2));
        for (int tick = 0; tick <= 400; tick++) {
            BrewingStandBlockEntity.serverTick(test.getLevel(), stand.getBlockPos(), stand.getBlockState(), stand);
        }
        test.assertTrue(stand.getItem(4).isEmpty() && stand.saveWithoutMetadata(test.getLevel().registryAccess()).getByte("Fuel") == expectedFuel
                        && stand.getItem(3).is(reagent) && stand.getItem(3).getCount() == 1,
                "A batch must use one reagent and one fuel charge");
        for (int slot = 0; slot < 3; slot++) {
            var output = stand.getItem(slot);
            test.assertTrue(output.is(bottle) && TestSupport.potionContents(output).potion().orElseThrow().value() == result.potion().value()
                            && TestSupport.potionContents(output).getAllEffects().iterator().next().getDuration() == result.duration()
                            && TestSupport.potionContents(output).getAllEffects().iterator().next().getAmplifier() == result.amplifier()
                            && (TestSupport.potionContents(output).getColor() & 0xFFFFFF) == ModEffects.PARALYSIS.value().getColor(),
                    "Wrong bottle, effect, duration or potion color for " + result.id() + ": "
                            + output.getComponents());
        }
    }

    private static void checkArrowHit(GameTestHelper test, ItemStack arrows, LivingEntity victim, Spec spec) {
        var shot = new Arrow(test.getLevel(), victim.getX() - 1.5, victim.getY() + 0.45, victim.getZ(), arrows.copy(), null);
        shot.setDeltaMovement(2, 0, 0);
        shot.setBaseDamage(1.0);
        float before = victim.getHealth();
        shot.tick();
        test.assertTrue(victim.getHealth() < before, "The vanilla arrow must still deal its normal damage");
        effect(test, victim, spec.arrow(), spec.amplifier());
    }

    private static void move(LivingEntity target, Vec3 point) {
        target.moveTo(point.x, point.y, point.z, 0, 0);
        target.setNoGravity(true);
    }

    private static void advanceCloud(AreaEffectCloud cloud, int age) {
        while (cloud.tickCount < age) {
            cloud.tickCount++;
            cloud.tick();
        }
    }

    private static void effect(GameTestHelper test, LivingEntity target, int duration, int amplifier) {
        var effect = target.getEffect(ModEffects.PARALYSIS);
        test.assertTrue(effect != null && effect.getAmplifier() == amplifier && effect.getDuration() == duration,
                "Expected Paralysis amplifier " + amplifier + " for " + duration + " ticks on " + target);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, name);
    }

    private static ItemStack potion(Item form, net.minecraft.core.Holder<Potion> potion) {
        return PotionContents.createItemStack(form, potion);
    }

    private static List<Spec> specs() {
        return List.of(new Spec("paralysis", ModPotions.PARALYSIS, 0, 900, 225, 112),
                new Spec("long_paralysis", ModPotions.LONG_PARALYSIS, 0, 1800, 450, 225),
                new Spec("strong_paralysis", ModPotions.STRONG_PARALYSIS, 1, 440, 110, 55));
    }

    private record Spec(String id, net.minecraft.core.Holder<Potion> potion, int amplifier, int duration, int lingering, int arrow) {}

    private static final class ImpactPotion extends ThrownPotion {
        private ImpactPotion(ServerLevel level, Vec3 position, ItemStack stack) {
            super(level, position.x, position.y, position.z);
            setItem(stack);
        }

        private void impact(HitResult hit) {
            onHit(hit);
        }
    }
}
