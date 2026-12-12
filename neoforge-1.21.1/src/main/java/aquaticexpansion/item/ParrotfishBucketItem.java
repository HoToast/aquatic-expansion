package aquaticexpansion.item;

import aquaticexpansion.entity.fish.Parrotfish;
import aquaticexpansion.registry.ModEntityTypes;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

public final class ParrotfishBucketItem extends ReefFishBucketItem {
    public ParrotfishBucketItem(Properties properties) {
        super(ModEntityTypes.PARROTFISH, Parrotfish.VARIANTS, properties);
    }

    @Override
    public void checkExtraContent(@Nullable Player player, Level level, ItemStack stack, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        var configure = EntityType.<Parrotfish>createDefaultStackConfig(server, stack, null).andThen(fish -> {
            fish.loadFromBucketTag(stack.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, CustomData.EMPTY).copyTag());
            fish.setFromBucket(true);
        });
        Parrotfish fish = ModEntityTypes.PARROTFISH.get().spawn(server, configure,
                pos, MobSpawnType.BUCKET, true, false);
        if (fish != null && fish.isAddedToLevel()) {
            // A successful release transfers the pending drop once, even if creative mode keeps the bucket.
            CustomData.update(DataComponents.BUCKET_ENTITY_DATA, stack, tag -> tag.remove(Parrotfish.DIGESTION_TICKS_TAG));
            level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
        }
    }
}
