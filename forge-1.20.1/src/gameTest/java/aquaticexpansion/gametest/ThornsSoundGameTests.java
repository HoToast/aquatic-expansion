package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThornsSoundGameTests {
    private static final String ROOM = "sea_urchin_contact";

    @GameTest(template = ROOM)
    public static void lionfishStingPlaysThornsOnceDuringContactCooldown(GameTestHelper test) {
        var fish = test.spawnWithNoFreeWill(ModEntityTypes.LIONFISH.get(), 6, 3, 4);
        var target = test.spawnWithNoFreeWill(EntityType.PIG, 6, 3, 4);
        Vec3 position = fish.position();
        fish.setNoGravity(true);
        target.setNoGravity(true);
        var sound = new SoundProbe(test);
        MinecraftForge.EVENT_BUS.register(sound);
        test.onEachTick(() -> {
            hold(fish, position);
            hold(target, position);
        });
        test.runAtTickTime(12, () -> {
            try {
                test.assertTrue(target.hasEffect(MobEffects.POISON) && target.hasEffect(MobEffects.CONFUSION),
                        "Lionfish contact did not trigger the sting effects");
                test.assertTrue(sound.plays == 1, "Continuous lionfish contact played " + sound.plays + " thorns sounds");
                test.succeed();
            } finally {
                MinecraftForge.EVENT_BUS.unregister(sound);
            }
        });
    }

    @GameTest(template = ROOM)
    public static void spinesContactPlaysThornsOnce(GameTestHelper test) {
        checkSpinesSound(test, true, false, false);
    }

    @GameTest(template = ROOM)
    public static void spinesRetaliationPlaysThornsAgainstUndead(GameTestHelper test) {
        checkSpinesSound(test, false, true, false);
    }

    @GameTest(template = ROOM)
    public static void simultaneousSpinesContactAndRetaliationPlayThornsOnce(GameTestHelper test) {
        checkSpinesSound(test, true, true, false);
    }

    @GameTest(template = ROOM)
    public static void rejectedSpinesDamageDoesNotPlayThorns(GameTestHelper test) {
        checkSpinesSound(test, true, false, true);
    }

    private static void checkSpinesSound(GameTestHelper test, boolean overlap, boolean melee, boolean invulnerable) {
        var holder = test.spawnWithNoFreeWill(EntityType.ZOMBIE, 6, 3, 4);
        var target = test.spawnWithNoFreeWill(EntityType.ZOMBIE, 9, 3, 4);
        Vec3 holderPosition = holder.position();
        Vec3 targetPosition = overlap ? holderPosition : target.position();
        holder.setNoGravity(true);
        target.setNoGravity(true);
        target.setInvulnerable(invulnerable);
        float health = target.getHealth();
        var sound = new SoundProbe(test);
        MinecraftForge.EVENT_BUS.register(sound);
        boolean[] attacked = {false};
        test.runAtTickTime(3, () -> {
            hold(holder, holderPosition);
            hold(target, targetPosition);
            holder.addEffect(new MobEffectInstance(ModEffects.SPINES.get(), 100));
            if (melee) {
                attacked[0] = holder.hurt(test.getLevel().damageSources().mobAttack(target), 4.0F);
            }
        });
        test.onEachTick(() -> {
            if (test.getTick() >= 3) {
                hold(holder, holderPosition);
                hold(target, targetPosition);
            }
        });
        test.runAtTickTime(12, () -> {
            try {
                test.assertTrue(!melee || attacked[0], "The test melee damage was not delivered");
                test.assertTrue((target.getHealth() < health) == !invulnerable, "Unexpected Spines damage result");
                int expected = invulnerable ? 0 : 1;
                test.assertTrue(sound.plays == expected, "Expected " + expected + " thorns sound, got " + sound.plays);
                test.succeed();
            } finally {
                MinecraftForge.EVENT_BUS.unregister(sound);
            }
        });
    }

    private static void hold(LivingEntity entity, Vec3 position) {
        entity.setPos(position.x, position.y, position.z);
        entity.setDeltaMovement(Vec3.ZERO);
    }

    private static final class SoundProbe {
        private final Level level;
        private final AABB bounds;
        private int plays;

        private SoundProbe(GameTestHelper test) {
            level = test.getLevel();
            bounds = AABB.ofSize(test.absoluteVec(new Vec3(7.5, 3, 4)), 6, 4, 4);
        }

        @SubscribeEvent
        public void onSound(PlayLevelSoundEvent.AtPosition event) {
            if (event.getLevel() == level && bounds.contains(event.getPosition())
                    && event.getSound() != null && event.getSound().value() == SoundEvents.THORNS_HIT) {
                plays++;
            }
        }
    }
}
