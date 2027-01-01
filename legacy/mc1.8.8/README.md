# e4all for Minecraft 1.8.8

This legacy build targets **Minecraft 1.8.8** and provides an **Ornithe** artifact. Other 1.8.x releases are not supported yet.

Install the jar in the Ornithe instance `mods` folder, then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel (Playit.gg, Bore, Pinggy, Serveo or P2P) and the Online Mode and Tunnel Mode buttons on the Open to LAN screen.

Test status: tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy). The LAN screen showed an Online Mode button and a Tunnel Mode button.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jar is in `ornithe/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
