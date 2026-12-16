# 海洋生态拓展 · Aquatic Expansion

简体中文 · [English](README_en.md) · [更新日志](CHANGELOG_cn.md)

探索沉沦城邦，潜入午夜区，或在家里养一群鲷鱼。《海洋生态拓展》为 Minecraft Java 版加入海洋生物、海洋群系、水下遗迹和潜水装备。

沉沦城邦的四类普通箱可以开出亚龙皮。六种神仙鱼有了独立的幼体外观。南极犬牙鱼受击后会逃跑。燧发枪改用左键，G 留给其他模组。

## 安装

**从 v2.2.1 或更早版本升级时，请先查看 [v2.2.2 的帝王蟹物品变更](CHANGELOG_cn.md)。联机时请同时更新客户端和服务器。升级前请备份存档。**

1. 在 [GitHub Releases](https://github.com/HoToast/aquatic-expansion/releases) 的 **Assets** 中选择与游戏版本和加载器匹配的 JAR。下表列出了 v2.2.3 的文件名。
2. 关闭游戏或专用服务器。升级前备份存档，从 `mods/` 移出旧版 Aquatic Expansion。
3. 把下载的 JAR 放入 `mods/`，再启动游戏。多人游戏中，客户端和服务器应使用相同的加载器和模组版本。

| Minecraft Java 版 | 加载器与源码 | Java | 安装包 |
| --- | --- | --- | --- |
| 1.20.1 | [Forge 47.4.29](forge-1.20.1/) | 17 | `aquatic_expansion-1.20.1-forge-2.2.3.jar` |
| 1.21.1 | [NeoForge 21.1.267](neoforge-1.21.1/) | 21 | `aquatic_expansion-1.21.1-neoforge-2.2.3.jar` |

## 从源码构建

保留完整仓库，进入对应的加载器目录，使用上表所列版本的 JDK 和项目自带的 Gradle Wrapper。

- Windows 运行 `.\gradlew.bat build`。
- Linux 和 macOS 运行 `./gradlew build`。

构建完成后，使用该目录下的 `build/libs/aquatic_expansion-2.2.3.jar`。Forge 另外生成的 `-unobfuscated.jar` 供开发使用。

## 许可证

项目原创代码及资源采用 [MIT 许可证](LICENSE)。第三方内容的出处和许可证见[第三方声明](THIRD_PARTY_NOTICES.md)。

本项目是非官方 Minecraft 模组，未经 Mojang 或 Microsoft 批准，与两家公司均无关联。
