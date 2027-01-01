# e4all for Minecraft 1.4.7

This legacy build targets **Minecraft 1.4.7** and provides an **Ornithe** artifact. Forge is not supported below 1.12.2.

Install the jar in the Ornithe instance `mods` folder, then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests and the relay-free vanilla join tunnel.

Test status: the build opened a LAN world with the tunnel active in a Prism Launcher client (no guest join).

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jar is in `ornithe/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
