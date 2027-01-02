# e4all for Minecraft 1.4.7

This legacy build targets **Minecraft 1.4.7** and provides **Forge** and **Ornithe** artifacts.

Install the Ornithe jar in the instance `mods` folder, or place the Forge jar in the Forge `coremods` folder. Then open a singleplayer world to LAN. The build includes ViaProxy cross-version guests and the relay-free vanilla join tunnel. The Forge build is a coremod and bundles Mixin 0.7.11 (shaded); its RelaunchClassLoader cannot bootstrap Mixin, so only the bundled ASM library is used.

Test status: the Ornithe build opened a LAN world with the tunnel active in a Prism Launcher client (no guest join). The Forge 1.4.7 coremod passed a host test in a Prism Launcher client: 4 mods loaded, the LAN world started on port 53127, chat showed the join address, and a Bore tunnel to a local Bore server used port 20085. No guest joined.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jars are in `ornithe/build/libs/` and `forge/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE` and `LICENSE.e4mc` files for license notices.
