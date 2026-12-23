# Aquatic Expansion

[简体中文](README_cn.md) · English · [Changelog](CHANGELOG_en.md)

Explore the Sunken Polis ruins, dive into the Midnight Zone, and raise sea bream in Minecraft Java Edition. Aquatic Expansion adds marine life, ocean biomes, underwater structures, and diving gear.

Pilot the MAKO-01 across the reworked Midnight Zone. Search submarine wrecks for blueprints, stock up on fuel and oxygen, and steer clear of anchored mines.

**Back up your world and update the server and all clients together.** New terrain generates in new chunks. Elevation may change abruptly at old chunk borders. Existing Sunken Polis structure references migrate on load. Update custom commands and data packs from `aquatic_expansion:atlantis_ruins` to `aquatic_expansion:sunken_polis` and check related tags.

## Installation

**Upgrading from v2.2.1 or earlier? Review the [v2.2.2 King Crab item changes](CHANGELOG_en.md) first. Back up your world and update the server and all clients together.**

1. Open **Assets** on [GitHub Releases](https://github.com/HoToast/aquatic-expansion/releases) and choose the JAR for your Minecraft version and mod loader. The table lists the v2.3.0 files.
2. Close the game or stop the dedicated server. If you are upgrading, back up your world and move the old Aquatic Expansion JAR out of `mods/`.
3. Put the downloaded JAR in `mods/` and start the game. In multiplayer, use the same loader and mod version on the server and all clients.

| Minecraft Java Edition | Loader and source | Java | File |
| --- | --- | --- | --- |
| 1.20.1 | [Forge 47.4.29](forge-1.20.1/) | 17 | `aquatic_expansion-1.20.1-forge-2.3.0.jar` |
| 1.21.1 | [NeoForge 21.1.267](neoforge-1.21.1/) | 21 | `aquatic_expansion-1.21.1-neoforge-2.3.0.jar` |

## Building from source

Keep the entire repository together. Open the loader directory and use the JDK version listed above with the included Gradle Wrapper.

- On Windows, run `.\gradlew.bat build`.
- On Linux and macOS, run `./gradlew build`.

The release file is `build/libs/aquatic_expansion-2.3.0.jar` in that directory. Forge also produces a separate `-unobfuscated.jar` for development.

## License

The original code and assets are available under the [MIT License](LICENSE). See [Third-party notices](THIRD_PARTY_NOTICES.md) for credits and licenses.

This is an unofficial mod for Minecraft and is not approved by or associated with Mojang or Microsoft.
