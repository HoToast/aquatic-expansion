package aquaticexpansion.worldgen.atlantis;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Opens two naturally generated core containers for the isolated Forge screenshot client. */
final class LootPhoto {
    private record Shot(String id,BlockPos pos) {}
    private static final List<String> KEYS=List.of("palace","library");
    private static final String RUN=Long.toUnsignedString(System.currentTimeMillis());
    private static int ticks, index, delay;
    private static boolean opened, finished;
    private static List<Shot> shots;

    static void tick(MinecraftServer server,Path dir) {
        if (finished || ++ticks%5!=0) return;
        try {
            SettlementAudit.check(ticks<20*360,"loot screenshot client timed out");
            var player=server.getPlayerList().getPlayerByName("AtlantisLoot");
            if (player==null) return;
            var level=server.overworld();
            if (shots==null) {
                var list=JsonParser.parseString(Files.readString(dir.resolve("loot-open-"+level.getSeed()+".json"))).getAsJsonArray();
                shots=new ArrayList<>();
                for (String key:KEYS) {
                    for (var elem:list) {
                        var row=elem.getAsJsonObject();
                        if (!row.get("table").getAsString().endsWith("/"+key+"_core")) continue;
                        var xyz=row.getAsJsonArray("pos");
                        shots.add(new Shot(key,new BlockPos(xyz.get(0).getAsInt(),xyz.get(1).getAsInt(),xyz.get(2).getAsInt())));
                        break;
                    }
                }
                SettlementAudit.check(shots.size()==KEYS.size(),"missing screenshot targets");
            }
            if (index==shots.size()) {
                Files.writeString(dir.resolve("loot-screenshots.txt"),RUN);
                LogUtils.getLogger().info("ATLANTIS_AUDIT_PASS loot_photo seed={}",level.getSeed());
                finished=true;server.halt(false);return;
            }
            var shot=shots.get(index);
            String image="loot-"+shot.id()+"-"+RUN;
            var pos=shot.pos();
            if (delay==0) {
                player.setGameMode(GameType.CREATIVE);
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,12000,0,false,false));
                var state=level.getBlockState(pos);
                var facing=state.getValue(net.minecraft.world.level.block.ChestBlock.FACING);
                var camera=pos.relative(facing,2);
                player.connection.teleport(camera.getX()+.5,camera.getY()+.03,camera.getZ()+.5,facing.getOpposite().toYRot(),18);
            }
            delay+=5;
            if (delay>=60 && !opened) {
                var be=(RandomizableContainerBlockEntity)level.getBlockEntity(pos);
                SettlementAudit.check(be!=null && be.saveWithoutMetadata().contains("LootTable"),"screenshot target is not a new loot chest");
                Files.writeString(dir.resolve("loot-photo-target.txt"),image);
                opened=player.openMenu(level.getBlockState(pos).getMenuProvider(level,pos)).isPresent();
                SettlementAudit.check(opened,"could not open chest GUI "+pos);
            }
            if(Files.isRegularFile(dir.resolve(image+".done"))) {
                player.closeContainer();index++;delay=0;opened=false;
            }
        } catch (Exception error) {
            LogUtils.getLogger().error("ATLANTIS_AUDIT_FAIL loot_photo",error);finished=true;server.halt(false);
        }
    }
}
