# 亚特兰蒂斯群落实测

在 Forge 1.20.1 工程根目录使用 JDK 17 和项目的 Gradle Wrapper。测试使用已有的本机 Forge 依赖及已接受 Minecraft EULA 的本地测试服。所有测试存档、客户端和输出都在 `build/atlantis-worldgen`。

```powershell
$env:ORG_GRADLE_PROJECT_mod_version = '2.2.0'
.\tools\atlantis\settlement-test\run.ps1 controlled 42
.\tools\atlantis\settlement-test\run.ps1 discover 42
.\tools\atlantis\settlement-test\run.ps1 full 42
.\tools\atlantis\settlement-test\run.ps1 reverse 42
.\tools\atlantis\settlement-test\run.ps1 reload 42
.\tools\atlantis\settlement-test\run.ps1 concurrent 42
```

- `controlled` 在平坦、起伏和带局部低洼的测试海床上放置四种规模的最低、中点与最高预算，逐方块检查原版结构放置、含水和方块实体，另测禁用群系及不可用海床。
- `discover` 用原版结构集布点和普通主世界噪声生成器建立起点。`full` 挑选四种规模各一个自然起点生成到 FULL 区块，并执行原版定位命令。其他种子请依次运行这两个模式。
- `extra_large_full` 使用同一种子的发现结果，只加载并核验其中使用建筑值最高的超大型遗迹。
- `reverse` 用全新存档反序请求区块。`concurrent` 用第三个存档从两端同时请求重合的 FULL 区块。`reload` 重开正序存档。三者都与 `full` 的建筑布局、结构方块及容器校验值比较。脚本的第三个参数可指定一组新的存档名，同组测试请保持相同。
- `interactive` 启动本机专服，默认地址为 `127.0.0.1:25568`。开发服 OP 可运行 `/atlantis_preview large 48 <x> <z>` 跟踪真实海床的规划结果。附加 `place` 才会在已加载范围实际放置。正式模组可使用 `/locate structure aquatic_expansion:atlantis_ruins`。

### 双客户端

先为种子 42 完成 `discover` 和 `full`，然后开启 `run.ps1 multiplayer 42`。另用两个终端把以下命令中的 `AtlantisWest` 分别设为 `AtlantisWest`、`AtlantisEast`。两端使用独立游戏目录及 Gradle 缓存。

```powershell
$peer = 'AtlantisWest'
.\gradlew.bat --offline --project-cache-dir "build/atlantis-worldgen/client-cache-$peer" "-Datlantis.peer=$peer" -I tools/atlantis/settlement-test/clients.gradle runClient
```

两端进入同一处自然大型遗址，各自从客户端世界读取指定方块并截图。服务器核对两份回执后关闭。此工具用到的观察行为、置顶和开发命令仅属于测试源集。

### 战利品

- `loot_tables` 会对 20 个容器奖池各执行 10,000 次抽取，对 17 种建筑各按四个方向实际放置，输出 `loot-tables.json`。
- 在同一测试种子与存档名下先运行 `discover`，再依次运行 `loot_open` 和 `loot_reload`，检查自然容器首次开启及重启后的库存。种子 42 覆盖五种目标建筑。
- `run.ps1 loot_photo 42 atlantis-loot-photo` 启动独立验收专服。将上述客户端命令的 `$peer` 设置为 `AtlantisLoot`，可拍摄王宫和图书馆的自然核心箱菜单。每次重拍应指定新的验收存档名。

### 布局图

项目的 `tools/atlantis/settlement-test/preview.py` 使用 Python、Pillow 和 Windows 微软雅黑字体，把 `results/<种子>-full.json` 中的已保存模块坐标、方向与原始 NBT 的屋顶合成为各规模的俯视图。

```powershell
python -B tools/atlantis/settlement-test/preview.py build/atlantis-worldgen/results/42-full.json build/atlantis-worldgen/previews
```
