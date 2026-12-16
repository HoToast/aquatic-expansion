# Aquatic Expansion · Forge 47.4.29 · Minecraft 1.20.1

[简体中文安装指南](../README_cn.md) · [English installation guide](../README_en.md)

使用 JDK 17 和本目录的 Gradle Wrapper。Windows 运行 `.\gradlew.bat build`，macOS 和 Linux 运行 `./gradlew build`。正式 JAR 位于 `build/libs/aquatic_expansion-2.2.3.jar`。

使用 `runClient` 启动开发客户端，或使用 `runGameTestServer` 执行 `src/gameTest/` 中的测试。Curios 是可选依赖，开发运行时可加上 `-PwithoutCurios` 排除它。

Use JDK 17 and the Gradle Wrapper in this directory. Run `.\gradlew.bat build` on Windows or `./gradlew build` on macOS and Linux. The release JAR is `build/libs/aquatic_expansion-2.2.3.jar`.

Use `runClient` to launch the development client or `runGameTestServer` to run the tests in `src/gameTest/`. Curios is optional. Add `-PwithoutCurios` to run without it.
