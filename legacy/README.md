# e4versions legacy builds

These isolated Gradle builds target Java 8 and use the upstream e4mc Retro platform adapters as their loader/version baseline. They are kept separate from e4versions' Java 17+ builds because legacy Minecraft APIs, mappings, and Gradle plugins are incompatible with the current `common` project.

| Exact Minecraft version supported | Loader artifacts |
| --- | --- |
| 1.3.2 | Forge (coremod), Ornithe |
| 1.4.7 | Forge (coremod), Ornithe |
| 1.5.2 | Forge (coremod), Ornithe |
| 1.6.4 | Forge, Ornithe |
| 1.7.10 (1.7.1-1.7.10 on Ornithe) | Forge, LiteLoader, Ornithe |
| 1.8.8 | Ornithe |
| 1.8.9 | Forge, Ornithe |
| 1.9 | Ornithe |
| 1.9.4 | Ornithe |
| 1.12.2 | Forge, Ornithe |
| 1.13.2 | Fabric, Forge, Ornithe, Rift |
| 1.14.2 | Fabric |
| 1.14.4 | Fabric, Forge, Quilt |
| 1.15.2 | Fabric, Forge, Quilt |
| 1.16.5 | Forge, Fabric, Quilt |
| 1.17.1 | Fabric, Forge |

Forge builds exist for 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.9, 1.12.2, 1.13.2, 1.14.4, 1.15.2, 1.16.5 and 1.17.1. Fabric builds exist for 1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5 and 1.17.1, Quilt builds exist for 1.14.4, 1.15.2 and 1.16.5, a LiteLoader build exists for 1.7.10, and a Rift build exists for 1.13.2. Place the Forge 1.3.2, 1.4.7 and 1.5.2 coremod jars in the Forge `coremods` folder; place all other loader jars and the LiteLoader `.litemod` in `mods`. The Forge 1.3.2, 1.4.7 and 1.5.2 coremods bundle Mixin 0.7.11 and log4j 2.3.2 (shaded) and use only the bundled ASM library. The LiteLoader 1.7.10 build bundles Mixin 0.7.11 in the `.litemod` and needs no extra mod. The 1.6.4 Ornithe build needs the Ornithe Standard Libraries mod (OSL) in `mods`. The 1.7.10 Forge build does not bundle Mixin and needs UniMixins in `mods`. The 1.13.2 Forge build does not bundle Mixin and needs Modern Mixins in `mods` (ModLauncher 2.1.5 is too old for Mixin alone). The Rift 1.13.2 build declares no extra dependency. The 1.3.2, 1.5.2 and 1.13.2 families use Calamus gen2 mappings on Ornithe. The 1.14.4 Forge build does not bundle Mixin and needs MixinBootstrap in a real Forge 1.14.4 install.

Build a family from its directory with `gradlew build` (Windows: `gradlew.bat build`). For example, run `cd legacy/mc1.12` followed by `gradlew.bat build`. The jars are written to the matching loader folder under `legacy/mc1.12/<loader>/build/libs/`; for example, the Forge jar is in `legacy/mc1.12/forge/build/libs/`. The checked-in source is adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro) (Apache-2.0) and e4mc (MIT); retain their notices when redistributing. See [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) for the origins, versions and licenses of bundled binaries. Source: https://github.com/Nozen19/e4versions.

## Cross-version and vanilla join tunnel (every legacy build)

Every legacy build includes the same host-only "cross platform" feature set as the modern e4versions builds. e4mc/e4all relay servers are **not** used.

- **Vanilla join tunnel:** When you open a LAN world, e4versions forwards a local TCP port to ViaProxy (when cross-version translation is on) or to the LAN world, then publishes that port in Auto order: Playit.gg (when linked), Bore, Pinggy, Serveo, then a P2P direct router TCP port mapping (UPnP IGD, NAT-PMP or PCP). Guests need no mod. Direct mappings are removed when hosting stops (lease 24 hours; some routers may expire them earlier). All legacy builds support `boreServer` and `borePort` (defaults `bore.pub` and `7835`), including self-hosted Bore servers.
- **Bore limits:** `bore.pub` is a free third-party service, so its availability is not guaranteed. If it is unreachable, `auto` falls back to Pinggy, or set `boreServer`/`borePort` to a self-hosted Bore server.
- **Auto order:** Playit.gg, then Bore, then Pinggy, then Serveo, then P2P direct router mapping. Playit.gg uses the official `playitd` 2.1.1 agent (SHA-256 verified download into `config/e4all/playit/`) and a guest claim link. Pinggy free tunnels expire after 60 minutes and reconnect automatically with a new address. Serveo public TCP requires a free Serveo account with your SSH key added in the Serveo console. OpenSSH (`ssh`) must be installed (on `PATH`, or in the default Windows OpenSSH folder) for Pinggy and Serveo.
- **Cross-version translation:** e4versions starts a local ViaProxy process (ViaVersion, ViaBackwards and add-ons) in front of the LAN world. Tunnel connections go through ViaProxy, so vanilla guests on older or newer supported Minecraft versions can join the same `host:port` address.
- **ViaProxy runtime:** ViaProxy 3.5.1 needs Java 17+. The game still runs on Java 8. e4versions finds a Java 17+ executable automatically (configured path, `E4ALL_JAVA_HOME` or `JAVA_HOME`, Prism Launcher runtimes, common JDK install folders, then `java` on `PATH`). ViaProxy is downloaded on first use (SHA-256 verified) into `config/e4all/viaproxy/`. Set `autoDownloadViaProxy=false` to put `ViaProxy-3.5.1.jar` there yourself.
- **P2P:** On 1.7.10-1.16.5 builds, direct P2P is still available. The public e4all invite-code and signaling workers are enabled by default (`inviteCodeServiceUrl` and `signalingServiceUrl`), so legacy e4versions users and e4all users can join each other with long `v1_...` codes or short `XXXX-XXXX` codes. Blank or retired worker URLs from old configs are updated to these defaults. Game traffic never goes through the workers, and no e4mc/e4all relay is used. The 1.4.7 and 1.6.4 builds have no P2P session; they use the vanilla join tunnel only.

Legacy config keys (`e4all-legacy` TOML in the config folder; on LiteLoader 1.7.10, `liteconfig/common/e4all-legacy/e4all-legacy.toml`):

| Key | Default | Meaning |
| --- | --- | --- |
| `vanillaJoinEnabled` | `true` | Publish the LAN world for vanilla clients. |
| `vanillaTunnelMode` | `"auto"` | `auto` (Playit.gg, then Bore, then Pinggy, then Serveo, then P2P direct mapping), `playit`, `bore`, `pinggy`, `serveo`, `direct` (P2P), or `off`. |
| `boreServer` | `"bore.pub"` | Bore TCP tunnel server (default public server or your self-hosted server). |
| `borePort` | `7835` | Bore TCP tunnel control port. |
| `pinggyServer` | `"free.pinggy.io"` | Pinggy SSH server for the fallback tunnel. |
| `pinggyPort` | `443` | Pinggy SSH port. |
| `serveoServer` | `"serveo.net"` | Serveo SSH server. |
| `serveoPort` | `22` | Serveo SSH port. |
| `playitSecretKey` | `""` | Playit.gg agent key (saved automatically after the guest claim link is accepted). |
| `playitAgentPath` | `""` | Optional path to a `playitd` executable; empty downloads the official agent. |
| `playitAutoDownload` | `true` | Download the SHA-256 verified Playit.gg agent on first use. |
| `crossVersionTranslation` | `true` | Run ViaProxy for cross-version guests. |
| `autoDownloadViaProxy` | `true` | Download ViaProxy on first use. |
| `viaProxyMemoryMb` | `512` | Maximum memory for the ViaProxy process. |
| `viaProxyJavaPath` | `""` | Optional full path to a Java 17+ executable. |
| `inviteCodeServiceUrl` | `https://e4all-invite-code-worker.e4all.workers.dev` | Invite-Code Worker for short codes (public e4all worker by default; set your own or empty). |
| `signalingServiceUrl` | `https://e4all-signaling-v2.e4all.workers.dev` | P2P signaling worker (public e4all worker by default; set your own or empty). |
| `debugLogging` | `false` | Verbose debug logging. |

## Other legacy features

These supported builds do not include e4all's Android natives. On the Open to LAN screen of the builds tested in-game (1.7.10 Ornithe, 1.7.10 LiteLoader, 1.8.8 Ornithe, 1.8.9 Ornithe, 1.9 Ornithe, 1.9.4 Ornithe, 1.12.2 Forge and Ornithe, 1.13.2 Forge and Rift, 1.14.2 Fabric, 1.14.4 Fabric, 1.15.2 Fabric, 1.16.5 Fabric and 1.17.1 Fabric/Forge), the **Online Mode** button chooses whether joining players must authenticate with online accounts, and the **Tunnel Mode** button cycles Auto, Playit.gg, Bore, Pinggy, Serveo, P2P and Off. The buttons default to Online Mode ON and Tunnel Mode Auto, and `/e4all offline` (`/e4mc offline` remains as a compatibility alias) is also available while hosting. The Forge and Rift 1.13.2 builds showed the Online Mode button on the Open to LAN screen in the 3.2.2 tests (Online Mode: ON, Tunnel Mode: Bore); the Fabric and Ornithe 1.13.2 builds joined by a guest earlier, but their Online Mode button is not confirmed in-game. The 1.4.7 Ornithe build opened a LAN world with the tunnel active in an earlier test. In the 3.2.2 host-only tests, the Forge 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10 and 1.13.2 builds, the Rift 1.13.2 build and the LiteLoader 1.7.10 build loaded, started a LAN world and created a Bore tunnel to a local Bore server (no guest joined). A TCP connection to the tunnel port succeeded for Forge 1.3.2, 1.5.2, 1.6.4, 1.7.10 and 1.13.2, Rift 1.13.2 and LiteLoader 1.7.10 (not rechecked for Forge 1.4.7). The Forge 1.3.2, 1.4.7, 1.5.2 and 1.6.4 builds have a Tunnel Mode button but no Online Mode button. The 1.3.2, 1.5.2 and 1.6.4 Ornithe builds were not run in-game, so their screens are not verified. Dialtone P2P and Simple Voice Chat are present on the 1.7.10-1.16.5 builds; both players need e4all/e4versions and, for voice chat, Simple Voice Chat. The 1.7.10 P2P session previously failed to start with a Netty `ChannelOption` error; after the fix, a 1.7.10 dev run bound the direct P2P endpoint, showed a Long Connection Code and registered a short invite code. A full P2P guest join, P2P on the other versions and voice chat were not tested. The 1.4.7 and 1.6.4 builds (Ornithe and Forge), and the 1.3.2 and 1.5.2 Forge coremods adapted from 1.4.7 Forge, are based directly on e4mc-retro: they provide the vanilla join tunnel and ViaProxy, but no Simple Voice Chat and no Online Mode button. The Forge 1.7.10, LiteLoader 1.7.10, Forge 1.13.2 and Rift 1.13.2 builds use the same common code as the Ornithe/Fabric builds of their family. The 1.7.10-1.16.5 legacy builds other than 1.13.x also include e4mc's **hide domain in chat** option. Set `hideDomainInChat=true` in the generated `e4all-legacy` config to hide the address in the LAN announcement. The clickable label still makes the address available for copying (by suggesting it in chat on 1.8/1.12 and copying it directly on 1.16). Android natives are not included.

## Live test status

Tested in-game with a vanilla Minecraft 1.8.9 guest (offline account `Guest189`, Prism Launcher, no mod), joining through the host's vanilla join tunnel with ViaProxy cross-version translation and a Bore tunnel to a local Bore server:

- 1.7.10 Ornithe (guest joined via the tunnel; a later dev run after the Dialtone fix started the P2P session with a Long Connection Code and a registered short invite code, but no P2P guest join was tested)
- 1.8.8 Ornithe
- 1.8.9 Ornithe (guest on the same version)
- 1.9 Ornithe
- 1.9.4 Ornithe
- 1.12.2 Forge and Ornithe
- 1.13.2 Fabric and Ornithe
- 1.14.2 Fabric
- 1.14.4 Fabric
- 1.15.2 Fabric
- 1.16.5 Fabric
- 1.17.1 Fabric and Forge

Tested only as a host (LAN world opened with the tunnel active, no guest join): 1.4.7 Ornithe (Prism Launcher, earlier test); in the 3.2.2 tests with Prism Launcher clients and a local Bore server, a TCP connection to the tunnel port succeeded for Forge 1.3.2, 1.5.2, 1.6.4, 1.7.10 and 1.13.2, Rift 1.13.2 and LiteLoader 1.7.10, and a Bore tunnel was created for Forge 1.4.7. No guest joined these tests. The public `bore.pub` server was not reachable from the test machine; a LiteLoader test with the default `bore.pub` server failed with `Bore tunnel failed`.

Only built with Gradle, not run in-game: 1.3.2, 1.5.2 and 1.6.4 Ornithe; Forge 1.8.9; 1.14.4 Forge and Quilt; 1.15.2 Forge and Quilt; 1.16.5 Forge and Quilt. The 1.6.4 dev client failed during startup in the OSL lifecycle-events mixin (mapping mismatch on the dev classpath); a real 1.6.4 install needs the Ornithe Standard Libraries mod in `mods`.

The 1.14.4 Forge dev client loads without Mixin because Forge 1.14.4 does not bundle Mixin. The Forge jar declares `MixinConfigs` in its manifest and needs MixinBootstrap in a real Forge 1.14.4 install. The 1.15.2 Forge dev client started, but opening a world failed in the Gradle dev launcher with a class loader constraint violation between the app class loader and ModLauncher's transforming class loader. No production Forge 1.15.2 or 1.16.5 install, and no Quilt install, was tested.

Patch releases other than the compiled base version of each family (for example 1.7.5, 1.8.0-1.8.8, 1.9.0-1.9.3, 1.12.0-1.12.1, 1.14.0-1.14.3, 1.15.0-1.15.1, 1.16.0-1.16.4 and 1.17.0) were not tested in-game.
