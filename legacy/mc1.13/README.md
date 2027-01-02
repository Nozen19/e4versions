# e4all for Minecraft 1.13.2

This legacy build targets **Minecraft 1.13.2** and provides **Fabric**, **Forge**, **Ornithe** and **Rift** artifacts. Other 1.13.x releases are not supported yet.

Install the jar for your loader in the Minecraft `mods` folder, then open a singleplayer world to LAN. The LAN screen has a **Tunnel Mode** button and an **Online Mode** button. Use `/e4all offline` as a chat command; `/e4mc offline` remains as a compatibility alias. The Forge build does not bundle Mixin and needs the **Modern Mixins** mod in `mods` (ModLauncher 2.1.5 is too old for Mixin alone). The Rift build declares no extra dependency.

Test status: the Fabric and Ornithe builds were tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy). In the 3.2.2 host-only tests (Prism Launcher clients, local Bore server, no guest join), the Forge and Rift builds passed: the Forge build showed `e4all Legacy 3.2.2-beta` on the Mods screen and the Rift log showed `Loaded mod 'e4all_legacy'`; both showed **Online Mode: ON** and **Tunnel Mode: Bore** on the Open to LAN screen, started a LAN world (Forge port 57852, Rift port 57885), showed the join address in chat (Forge `127.0.0.1:20007`, Rift `127.0.0.1:20070`), created a Bore tunnel on that port, and a TCP connection to the tunnel port succeeded.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). Loader jars are in each loader project's `build/libs` directory (`fabric`, `forge`, `ornithe`, `rift`).

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's license files for notices.
