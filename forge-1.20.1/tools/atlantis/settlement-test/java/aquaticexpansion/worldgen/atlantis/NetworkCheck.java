package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.mixin.StructureTemplateAccess;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;

/** Two real Forge clients read back a block each from opposite parts of the same natural city. */
final class NetworkCheck {
    private static final List<String> PLAYERS=List.of("AtlantisWest","AtlantisEast");
    private static final String RUN=UUID.randomUUID().toString();
    private static boolean staged, finished;
    private static int ticks;

    static void tick(MinecraftServer server,Path out) {
        if (finished || ++ticks%10!=0) return;
        try {
            SettlementAudit.check(ticks<20*600,"Two-client test timed out");
            if (PLAYERS.stream().anyMatch(n->server.getPlayerList().getPlayerByName(n)==null)) return;
            if (!staged) {
                var rows=JsonParser.parseString(Files.readString(out.resolve(server.overworld().getSeed()+"-full.json"))).getAsJsonArray();
                var city=rows.get(2).getAsJsonObject();
                for (int i=0;i<PLAYERS.size();i++) {
                    var buildings=new java.util.ArrayList<JsonObject>();
                    for (var p:city.getAsJsonArray("pieces")) {
                        var row=p.getAsJsonObject();
                        if (row.get("id").getAsString().contains("/large/")) buildings.add(row);
                    }
                    stage(server.getPlayerList().getPlayerByName(PLAYERS.get(i)),buildings.get(i),out);
                }
                staged=true;
                LogUtils.getLogger().info("ATLANTIS_NETWORK Both clients joined; visiting natural start {}",city.get("chunk"));
            }
            var receipts=new JsonArray();
            for (var name:PLAYERS) {
                var path=out.resolve(name+"-seen.json");
                if (!Files.isRegularFile(path)) return;
                var receipt=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                if (!RUN.equals(receipt.get("run").getAsString())) return;
                SettlementAudit.check(receipt.get("peers").getAsInt()>=2,"Missing remote peer");
                receipts.add(receipt);
            }
            Files.writeString(out.resolve("multiplayer.json"),SettlementAudit.JSON.toJson(receipts));
            LogUtils.getLogger().info("ATLANTIS_AUDIT_PASS multiplayer seed={}",server.overworld().getSeed());
            finished=true;server.halt(false);
        } catch (Exception error) {
            LogUtils.getLogger().error("ATLANTIS_AUDIT_FAIL multiplayer",error);finished=true;server.halt(false);
        }
    }

    private static void stage(ServerPlayer player,JsonObject item,Path dir) throws Exception {
        var level=player.serverLevel();var origin=item.getAsJsonArray("origin");
        var pos=new BlockPos(origin.get(0).getAsInt(),origin.get(1).getAsInt(),origin.get(2).getAsInt());
        var turn=Rotation.valueOf(item.get("rotation").getAsString());
        var module=AtlantisCatalog.current().module(item.get("id").getAsString().split("atlantis/")[1]);
        var lot=module.at(pos,turn);var gate=lot.gate(0);
        var camera=gate.floor().relative(gate.outward(),11).above(6);
        var target=lot.box().getCenter();
        var template=level.getServer().getStructureManager().getOrCreate(module.id());
        var cell=((StructureTemplateAccess)template).aquaticExpansion$getPalettes().get(0).blocks().stream()
                .filter(b->b.pos().getY()==0 && BuiltInRegistries.BLOCK.getKey(b.state().getBlock()).getNamespace().equals("aquatic_expansion"))
                .min(java.util.Comparator.comparingDouble(b->pos.offset(b.pos().rotate(turn)).distSqr(gate.floor()))).orElseThrow();
        var marker=pos.offset(cell.pos().rotate(turn));
        var view=new JsonObject();view.addProperty("run",RUN);view.addProperty("template",module.id().toString());
        view.addProperty("x",marker.getX());view.addProperty("y",marker.getY());view.addProperty("z",marker.getZ());
        view.addProperty("block",BuiltInRegistries.BLOCK.getKey(cell.state().getBlock()).toString());
        player.setGameMode(GameType.SPECTATOR);player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,12000,0,false,false));
        int dx=target.getX()-camera.getX(), dz=target.getZ()-camera.getZ();
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        float pitch=(float)-Math.toDegrees(Math.atan2(target.getY()-camera.getY(),Math.hypot(dx,dz)));
        player.connection.teleport(camera.getX()+.5,camera.getY()-player.getEyeHeight()+.5,camera.getZ()+.5,yaw,pitch);
        Files.writeString(dir.resolve(player.getGameProfile().getName()+"-view.json"),SettlementAudit.JSON.toJson(view));
    }
}
