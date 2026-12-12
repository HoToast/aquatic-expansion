package aquaticexpansion.worldgen.atlantis;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Included only by settlement-test/verify.gradle. Optional placement follows the vanilla per-chunk path. */
@Mod.EventBusSubscriber(modid="aquatic_expansion")
public final class PreviewCommand {
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        var root=Commands.literal("atlantis_preview").requires(source->source.hasPermission(2));
        for (var scale:AtlantisPlanner.Scale.values()) {
            root.then(Commands.literal(scale.name().toLowerCase(Locale.ROOT))
                    .then(Commands.argument("budget",IntegerArgumentType.integer(scale.minBudget,scale.maxBudget))
                    .then(Commands.argument("xz",ColumnPosArgument.columnPos())
                    .executes(c->preview(c,scale,false))
                    .then(Commands.literal("place").executes(c->preview(c,scale,true))))));
        }
        event.getDispatcher().register(root);
    }

    private static int preview(CommandContext<CommandSourceStack> command, AtlantisPlanner.Scale scale, boolean place)
            throws CommandSyntaxException {
        var source=command.getSource();var level=source.getLevel();
        var pos=ColumnPosArgument.getColumnPos(command,"xz").toChunkPos();
        int budget=IntegerArgumentType.getInteger(command,"budget");
        var ctx=SettlementAudit.context(level,level.getChunkSource().getGenerator(),pos);
        var result=AtlantisStructure.plan(ctx,scale,budget);
        if (result.isEmpty()) {source.sendFailure(Component.literal("此处海床无法容纳这座遗址。"));return 0;}
        var plan=result.get();var pieces=new ArrayList<StructurePiece>();var chunks=new LinkedHashSet<ChunkPos>();
        for (var lot:plan.lots()) {
            pieces.add(new AtlantisPiece(ctx.structureTemplateManager(),lot,pieces.isEmpty()?plan:null,AtlantisCatalog.current().loot,level.getSeed()));
            var b=lot.box();
            for (int x=b.minX()>>4;x<=b.maxX()>>4;x++) for (int z=b.minZ()>>4;z<=b.maxZ()>>4;z++) chunks.add(new ChunkPos(x,z));
        }
        if (place) {
            for (var chunk:chunks) if (!level.hasChunk(chunk.x,chunk.z)) {
                source.sendFailure(Component.literal("请先加载整个预览范围。缺少区块 "+chunk+"。"));return 0;
            }
            var start=new StructureStart(SettlementAudit.structure(level),pos,0,new PiecesContainer(pieces));
            for (var cp:chunks) {
                var clip=new BoundingBox(cp.getMinBlockX(),level.getMinBuildHeight(),cp.getMinBlockZ(),
                        cp.getMaxBlockX(),level.getMaxBuildHeight()-1,cp.getMaxBlockZ());
                start.placeInChunk(level,level.structureManager(),ctx.chunkGenerator(),RandomSource.create(cp.toLong()),clip,cp);
            }
        }
        source.sendSuccess(()->Component.literal((place?"已放置 ":"规划就绪 ")+scale+" · "+plan.spent()+"/"+budget+
                " 点 · "+pieces.size()+" 件 · "+chunks.size()+" 个区块"),false);
        return plan.spent();
    }
}
