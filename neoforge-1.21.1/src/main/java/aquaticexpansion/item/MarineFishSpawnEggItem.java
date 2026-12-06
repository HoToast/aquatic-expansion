package aquaticexpansion.item;

import net.minecraft.core.component.DataComponents;

import aquaticexpansion.entity.fish.AbstractBreedableMarineFish;
import aquaticexpansion.entity.fish.AbstractMarineFish;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.EventHooks;

public final class MarineFishSpawnEggItem extends DeferredSpawnEggItem {
    public MarineFishSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int backgroundColor,
                                  int highlightColor, Properties properties) {
        super(type, backgroundColor, highlightColor, properties);
    }

    @Override
    public Optional<Mob> spawnOffspringFromSpawnEgg(Player player, Mob target, EntityType<? extends Mob> type,
                                                   ServerLevel level, Vec3 position, ItemStack stack) {
        if (!(target instanceof AbstractMarineFish)) {
            return super.spawnOffspringFromSpawnEgg(player, target, type, level, position, stack);
        }
        if (!spawnsEntity(stack, type)) {
            return Optional.empty();
        }

        Mob fish = type.create(level);
        if (fish == null) {
            return Optional.empty();
        }

        // The vanilla entity-click path skips spawn initialization and requires the new mob to be a baby.
        fish.moveTo(position.x, position.y, position.z, 0.0F, 0.0F);
        EventHooks.finalizeMobSpawn(fish, level, level.getCurrentDifficultyAt(fish.blockPosition()),
                MobSpawnType.SPAWN_EGG, null);
        if (fish instanceof AbstractBreedableMarineFish breedable) {
            breedable.setBaby(true);
        }
        if (stack.has(DataComponents.CUSTOM_NAME)) {
            fish.setCustomName(stack.getHoverName());
        }
        if (!level.addFreshEntity(fish)) {
            return Optional.empty();
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return Optional.of(fish);
    }
}
