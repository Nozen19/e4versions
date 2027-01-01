# e4all for Minecraft 1.13.2

This legacy build targets **Minecraft 1.13.2** and provides **Fabric**, **Forge**, **Ornithe** and **Rift** artifacts. Other 1.13.x releases are not supported yet.

Install the jar for your loader in the Minecraft `mods` folder, then open a singleplayer world to LAN. The LAN screen has a **Tunnel Mode** button; an **Online Mode** button was added for 1.13 and is not yet confirmed in-game. Use `/e4all offline` as a chat command; `/e4mc offline` remains as a compatibility alias. The Forge build does not bundle Mixin and needs the **Modern Mixins** mod in `mods` (ModLauncher 2.1.5 is too old for Mixin alone). The Rift build declares no extra dependency.

Test status: the Fabric and Ornithe builds were tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy). The Forge and Rift builds passed Gradle only and were not run in-game.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). Loader jars are in each loader project's `build/libs` directory (`fabric`, `forge`, `ornithe`, `rift`).

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
