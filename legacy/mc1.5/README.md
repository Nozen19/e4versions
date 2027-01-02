# e4versions Legacy for Minecraft 1.5.2

This legacy build targets **Minecraft 1.5.x** and provides **Forge** and **Ornithe** artifacts.

Place the Forge jar in the Forge `coremods` folder, or install the Ornithe jar in the Ornithe instance `mods` folder. Then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel (Playit.gg, Bore, Pinggy, Serveo or P2P) and a Tunnel Mode button on the Open to LAN screen. The Forge build is a coremod that bundles Mixin 0.7.11 and log4j 2.3.2 (shaded) and uses only the bundled ASM library; it does not bootstrap Mixin and needs no extra mod.

Test status: the Forge 1.5.2 build passed a host test in a Prism Launcher client: the coremod loaded, the LAN world started on port 54542, chat showed the join address `127.0.0.1:20046`, a Bore tunnel to a local Bore server used port 20046, and a TCP connection to the tunnel port succeeded. No guest joined. The Ornithe build passed Gradle only and was not run in-game, so its LAN screen and tunnel are not verified in-game.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jars are in `forge/build/libs/` and `ornithe/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's license files for notices.
