# e4all for Minecraft 1.8.9

This legacy build targets **Minecraft 1.8.9** and provides **Ornithe** and **Forge** artifacts. Other 1.8.x releases are not supported yet.

Install the jar for your loader in the Minecraft `mods` folder, then open a singleplayer world to LAN. On the tested Ornithe build, the LAN screen has an **Online Mode** button and a **Tunnel Mode** button. Use `/e4all offline` as a chat command; `/e4mc offline` remains as a compatibility alias.

Test status: the Ornithe build was tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy). The Forge build passed its Gradle build but was not verified in-game.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). Loader jars are in each loader project's `build/libs` directory.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
