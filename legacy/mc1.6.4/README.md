# e4all for Minecraft 1.6.4

This legacy build targets **Minecraft 1.6.4** and provides **Forge** and **Ornithe** artifacts. A real Ornithe 1.6.4 instance also needs the Ornithe Standard Libraries mod (OSL) in `mods`.

Install the jar for your loader in the instance `mods` folder, then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel and a Tunnel Mode button on the Open to LAN screen. The Forge build bundles Mixin 0.7.11 and a coremod, so it needs no extra mod.

Test status: the Forge 1.6.4 build passed a host test in a Prism Launcher client: the mod loaded, the Open to LAN screen showed a Tunnel Mode button with Bore, the LAN world started on port 53756, chat showed the join address `127.0.0.1:20004`, a Bore tunnel to a local Bore server used port 20004, and a TCP connection to the tunnel port succeeded. No guest joined. The Ornithe Gradle dev client failed during startup in the OSL lifecycle-events mixin (mapping mismatch on the dev classpath); the Ornithe build passed Gradle only and was not verified in-game.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jars are in `ornithe/build/libs/` and `forge/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE` and `LICENSE.e4mc` files for license notices.
