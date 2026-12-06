# Aquatic Expansion · 海洋生态拓展

为 Minecraft Java 版加入海洋生物、深海群系、水下遗迹与潜水装备的 Mod。

This is an unofficial mod for Minecraft and is not approved by or associated with Mojang or Microsoft.

## 安装

在 [GitHub Releases](https://github.com/HoToast/aquatic-expansion/releases) 选择和游戏版本及加载器匹配的 JAR。更新前先备份存档并移出旧版，将下载的 JAR 放入 `mods/`。多人游戏的客户端和服务端使用相同的 Mod 版本。

| 源码 | Minecraft Java | 加载器 | Java |
| --- | --- | --- | --- |
| [Forge](forge-1.20.1/) | 1.20.1 | Forge 47.4.29 | 17 |
| [NeoForge](neoforge-1.21.1/) | 1.21.1 | NeoForge 21.1.267 | 21 |

[v2.1.0 更新内容](CHANGELOG.md)

## 从源码构建

保留整个仓库，在对应加载器目录用表中列出的 JDK 运行 Gradle Wrapper。Windows 使用 `.\gradlew.bat build`，Linux 和 macOS 使用 `./gradlew build`。正式 JAR 生成在该目录的 `build/libs/`，Forge 的正式 JAR 文件名无 `-unobfuscated` 后缀。

## 许可证

项目原创代码及资源采用 [MIT 许可证](LICENSE)。第三方内容的出处和许可证见[第三方声明](THIRD_PARTY_NOTICES.md)。
