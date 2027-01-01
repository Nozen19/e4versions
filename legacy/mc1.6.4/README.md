# e4all for Minecraft 1.6.4

This legacy build targets **Minecraft 1.6.4** and provides an **Ornithe** artifact. Forge is not supported below 1.12.2. A real Ornithe 1.6.4 instance also needs the Ornithe Standard Libraries mod (OSL) in `mods`.

Install the jar in the Ornithe instance `mods` folder, then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel and a Tunnel Mode button on the Open to LAN screen.

Test status: the build passes Gradle. The Gradle dev client failed during startup in the OSL lifecycle-events mixin (mapping mismatch on the dev classpath), so the game client was not verified in-game.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jar is in `ornithe/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
