# e4all for Minecraft 1.17.1

This legacy build targets **Minecraft 1.17.1** and provides **Fabric** and **Forge** artifacts. Other 1.17.x releases are not supported yet.

Install the jar for your loader in the Minecraft `mods` folder, then open a singleplayer world to LAN. On the tested builds, the LAN screen has an **Online Mode** button and a **Tunnel Mode** button. Use `/e4all offline` as a chat command; `/e4mc offline` remains as a compatibility alias.

Test status: both the Fabric and Forge builds were tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy).

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). Loader jars are in each loader project's `build/libs` directory.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
