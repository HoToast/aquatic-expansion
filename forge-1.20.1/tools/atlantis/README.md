# 亚特兰蒂斯遗址模板

Minecraft Java 1.20.1 通过 `StructureTemplateManager` 读取 32 个独立的压缩 NBT。建筑分为 7 个小型、5 个中型和 5 个大型模板。另有 15 个道路、广场和残垣模块。模板资源与方块注册共用 `aquatic_expansion` 命名空间。

## 在游戏中放置

在开启作弊的世界中站到预留地块的一角，用以下命令放置。坐标对应模板局部原点。旋转绕该点进行，结构可能向负 X 或负 Z 方向延伸。

```mcfunction
/place template aquatic_expansion:atlantis/small/house_02 ~ ~ ~
/place template aquatic_expansion:atlantis/medium/thermae ~ ~ ~ clockwise_90
/place template aquatic_expansion:atlantis/large/amphitheatre ~ ~ ~
```

## 模板与接口

- [结构资源目录](../../src/main/resources/data/aquatic_expansion/structures/atlantis)按四类分开，连接模块再分为道路、广场与装饰。每份模板的 `entities` 为空。
- [模板目录数据](../../src/main/resources/data/aquatic_expansion/atlantis/template_catalog.json)逐件记录中英文名、资源 ID、分类、大小值、尺寸、包围盒、材料计数、陈设、地形和可到达的内部空间。
- 坐标为局部 `[X,Y,Z]`，分别向东、向上、向南增加。包围盒两端均包括在内。`entrances[0]` 是主入口，`surface` 是门槛中心的地面方块，玩家双脚在上一格。`width` 是可对接街面的净宽。街梯两个端点的标高相差三格。
- 先用原版旋转变换计算门槛、朝向和包围盒。让道路端点位于门槛外侧的相邻格，校准两端地面高度。将水平包围盒向四周各扩展 `clearance_xz` 格，可得到建议预留空间。
- 基础底面为局部 Y=0。模板空位采用稀疏记录，放置时会保留原有环境。未来选址应预留整个建筑净空和稳定基底。
- 自然生成用 `setKeepLiquids(false)` 和 `AtlantisPiece.Flooding` 按世界高度决定含水状态。原版直接放置模板命令不经过这套处理器。
- 箱子和木桶在独立模板中为空。自然生成由 `AtlantisLoot` 按原槽位绑定战利品。附属遗迹不设槽位。

## 重新导出

从 Forge 工程根目录运行。导出与一致性检查只需 Python 标准库，图版工具另用 Pillow 和本机正版 1.20.1 客户端资源。

```text
python -B tools/atlantis/build.py
python -B tools/atlantis/build.py --check
python -B tools/atlantis/plates.py <client.jar> <图版输出目录>
```

`small.py`、`medium.py`、`large.py`、`civic.py`、`ruins.py` 分别保存单体设计。`masonry.py` 实现柱、半拱窗、双坡屋顶、拼花和器皿等共用构件。导出时检查门槛净宽、通往各指定房间的两格净空路线、陈设支撑、箱盖空间、残檐连接及材料白名单。附属遗迹选址及权重见[建筑群设计](../../../design/atlantis.md)。专服验收可用 `settlement-test` 的 `rise` 模式，复查时用同一世界运行 `reload`。

屋面使用原版平滑砂岩、切制砂岩和对应的楼梯或台阶。部分民居、港仓及宅邸用切制红砂岩和红砂岩台阶勾勒脊线、檐口或内庭排水边。城墙、柱身、基座及雕带沿用项目白砂岩系列。

[港城布局](showcase.json)是为验收手排的场景。[专服放置检查](verify/server/aquaticexpansion/qa/AtlantisAudit.java)和[客户端摄影](verify/client/aquaticexpansion/qa/AtlantisPhoto.java)通过各自的 Gradle 初始化脚本临时加载，仅参与本地测试。
