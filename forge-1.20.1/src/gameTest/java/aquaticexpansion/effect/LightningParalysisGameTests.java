package aquaticexpansion.effect;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LightningParalysisGameTests {
    private static final String ROOM = "predator_waterway";
    private static final String BATCH = "lightning_paralysis";

    @GameTest(template = ROOM, batch = BATCH)
    public static void realLightningParalyzesAndVisualLightningDoesNot(GameTestHelper test) {
        var fresh = cow(test, 2.5F, 10.0F);
        var alreadyParalyzed = cow(test, 4.0F, 10.0F);
        var visualOnly = cow(test, 12.5F, 10.0F);
        var canceled = cow(test, 2.5F, 26.0F);
        var pig = test.spawn(EntityType.PIG, 2.5F, 10.0F, 6.5F);
        pig.setNoAi(true);
        pig.setNoGravity(true);

        alreadyParalyzed.addEffect(new MobEffectInstance(ModEffects.PARALYSIS.get(), 40, 1));
        int firstBout = Paralysis.remaining(alreadyParalyzed);
        var veto = new StrikeVeto(canceled);
        MinecraftForge.EVENT_BUS.register(veto);
        bolt(test, fresh.position(), false);
        bolt(test, visualOnly.position(), true);
        bolt(test, canceled.position(), false);
        test.runAfterDelay(6, () -> {
            try {
                assertParalysisTwo(test, fresh);
                assertParalysisTwo(test, alreadyParalyzed);
                test.assertTrue(Paralysis.isActive(fresh), "A first real strike did not start action lock");
                test.assertTrue(Paralysis.remaining(alreadyParalyzed) < firstBout,
                        "A refresh restarted the current lock");
                test.assertTrue(fresh.getHealth() < fresh.getMaxHealth() && fresh.isOnFire(),
                        "Vanilla lightning damage or ignition was lost");
                test.assertTrue(pig.isRemoved() && !test.getLevel().getEntitiesOfClass(ZombifiedPiglin.class,
                                pig.getBoundingBox().inflate(3.0D)).isEmpty(),
                        "Vanilla lightning conversion was lost");
                test.assertTrue(!visualOnly.hasEffect(ModEffects.PARALYSIS.get())
                                && visualOnly.getHealth() == visualOnly.getMaxHealth(),
                        "A visual-only bolt affected a target");
                test.assertTrue(!canceled.hasEffect(ModEffects.PARALYSIS.get())
                                && canceled.getHealth() == canceled.getMaxHealth(),
                        "A canceled strike affected a target");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
            test.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void lightningPreservesBossImmunityAndStrongerParalysis(GameTestHelper test) {
        var level = test.getLevel();
        var wither = EntityType.WITHER.create(level);
        var dragon = EntityType.ENDER_DRAGON.create(level);
        var stronger = cow(test, 2.5F, 10.0F);
        stronger.addEffect(new MobEffectInstance(ModEffects.PARALYSIS.get(), 250, 2));
        var lightning = EntityType.LIGHTNING_BOLT.create(level);
        // Exercise the common strike event without running boss damage, phase logic or world combat.
        ForgeEventFactory.onEntityStruckByLightning(wither, lightning);
        ForgeEventFactory.onEntityStruckByLightning(dragon, lightning);
        bolt(test, stronger.position(), false);
        test.runAfterDelay(6, () -> {
            test.assertTrue(!wither.hasEffect(ModEffects.PARALYSIS.get()) && !Paralysis.isActive(wither)
                            && !dragon.hasEffect(ModEffects.PARALYSIS.get()) && !Paralysis.isActive(dragon),
                    "Lightning bypassed a boss's addEffect veto");
            var effect = stronger.getEffect(ModEffects.PARALYSIS.get());
            test.assertTrue(effect != null && effect.getAmplifier() == 2 && effect.getDuration() > 200
                            && stronger.getHealth() < stronger.getMaxHealth(),
                    "Lightning did not preserve the stronger, longer effect");
            test.succeed();
        });
    }

    private static LivingEntity cow(GameTestHelper test, float x, float y) {
        var cow = test.spawn(EntityType.COW, x, y, 4.5F);
        cow.setNoAi(true);
        cow.setNoGravity(true);
        return cow;
    }

    private static void bolt(GameTestHelper test, Vec3 position, boolean visualOnly) {
        LightningBolt lightning = EntityType.LIGHTNING_BOLT.create(test.getLevel());
        lightning.moveTo(position);
        lightning.setVisualOnly(visualOnly);
        test.getLevel().addFreshEntity(lightning);
    }

    private static void assertParalysisTwo(GameTestHelper test, LivingEntity target) {
        var effect = target.getEffect(ModEffects.PARALYSIS.get());
        test.assertTrue(effect != null && effect.getAmplifier() == 1
                        && effect.getDuration() >= 194 && effect.getDuration() <= 200,
                "Expected lightning to give or refresh 200 ticks of Paralysis II");
    }

    public record StrikeVeto(LivingEntity target) {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void cancel(EntityStruckByLightningEvent event) {
            if (event.getEntity() == target) {
                event.setCanceled(true);
            }
        }
    }
}
