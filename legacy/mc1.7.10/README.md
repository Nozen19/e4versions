# e4all for Minecraft 1.7.10

This legacy build targets **Minecraft 1.7.1 - 1.7.10** and provides **Forge**, **LiteLoader** and **Ornithe** artifacts.

Install the jar or `.litemod` for your loader in the instance `mods` folder, then open a singleplayer world to LAN. The LAN screen has an **Online Mode** button and a **Tunnel Mode** button. The build includes ViaProxy cross-version guests, the relay-free vanilla join tunnel (Playit.gg, Bore, Pinggy, Serveo or P2P) and Dialtone P2P / Simple Voice Chat support.

The Forge build does not bundle Mixin and needs the **UniMixins** mod in `mods`. The LiteLoader build is a `.litemod` that bundles Mixin 0.7.11 and needs no extra mod; LiteLoader reads its config from `config/e4all-legacy/e4all-legacy.toml` like the other legacy builds. Mixin 0.7.11 cannot detect the client side on LiteLoader 1.7.10_04 and logs a side warning, so the build generates its LiteLoader mixin config with all mixins in the main list.

Test status: the Ornithe build was tested in-game with a vanilla Minecraft 1.8.9 guest joining through the vanilla join tunnel (ViaProxy). The P2P session failed to start with a Netty `ChannelOption` error; after the fix, a 1.7.10 dev run bound the direct P2P endpoint, showed a Long Connection Code and registered a legacy short invite code. A full P2P guest join and voice chat were not tested. In the 3.2.2 host-only tests (Prism Launcher clients, local Bore server, no guest join), the Forge build loaded with UniMixins, applied `GuiShareToLanMixin`, started a LAN world on port 63947, showed the join address `127.0.0.1:20007` in chat, created a Bore tunnel on port 20007, and a TCP connection to the tunnel port succeeded; the LiteLoader build loaded `e4all Legacy 3.2.2-beta` from the `.litemod`, read its config from `config/e4all-legacy/e4all-legacy.toml` and showed **Online Mode: ON** and **Tunnel Mode: Bore**, started a LAN world on port 55596, showed the join address `127.0.0.1:20051` in chat, created a Bore tunnel on port 20051, and a TCP connection to the tunnel port succeeded.

Build from this directory with `gradlew build` (Windows: `gradlew.bat build`). The artifacts are in `ornithe/build/libs/`, `forge/build/libs/` and `liteloader/build/libs/` (`.litemod`).

The legacy platform adapters are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro). See this directory's `LICENSE.e4mc-retro` and `LICENSE.e4mc` files for license notices.
