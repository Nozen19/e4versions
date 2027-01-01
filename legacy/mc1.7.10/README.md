# e4all for Minecraft 1.7.10

This legacy build targets **Minecraft 1.7.1 - 1.7.10** and provides an **Ornithe** artifact. Forge is not supported for this family.

Install the jar in the Ornithe instance `mods` folder, then open a singleplayer world to LAN. The LAN screen has an **Online Mode** button and a **Tunnel Mode** button. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel (Playit.gg, Bore, Pinggy, Serveo or P2P) and Dialtone P2P / Simple Voice Chat support.

Test status: tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy). The P2P session failed to start with a Netty `ChannelOption` error; after the fix, a 1.7.10 dev run bound the direct P2P endpoint, showed a Long Connection Code and registered a legacy short invite code. A full P2P guest join and voice chat were not tested.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The jar is in `ornithe/build/libs/`.

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
