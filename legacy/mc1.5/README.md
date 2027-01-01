# e4versions Legacy for Minecraft 1.5.2

This legacy build targets **Minecraft 1.5.x** and provides an **Ornithe** artifact. Forge is not supported below 1.12.2.

Install the jar in the Ornithe instance `mods` folder, then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel (Playit.gg, Bore, Pinggy, Serveo or P2P) and a Tunnel Mode button on the Open to LAN screen.

Test status: the build passes Gradle; the game client was not run yet, so the LAN screen and tunnel are not verified in-game.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jar is in `ornithe/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
