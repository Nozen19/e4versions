# e4versions legacy builds

These isolated Gradle builds target Java 8 and use the upstream e4mc Retro platform adapters as their loader/version baseline. They are kept separate from e4versions' Java 17+ builds because legacy Minecraft APIs, mappings, and Gradle plugins are incompatible with the current `common` project.

| Exact Minecraft version supported | Loader artifacts |
| --- | --- |
| 1.4.7 | Ornithe |
| 1.6.4 | Ornithe |
| 1.7.10 (1.7.1-1.7.10 on Ornithe) | Ornithe |
| 1.8.8 | Ornithe |
| 1.8.9 | Forge, Ornithe |
| 1.9 | Ornithe |
| 1.9.4 | Ornithe |
| 1.12.2 | Forge, Ornithe |
| 1.14.2 | Fabric |
| 1.14.4 | Fabric, Forge, Quilt |
| 1.15.2 | Fabric, Forge, Quilt |
| 1.16.5 | Forge, Fabric, Quilt |

Forge is supported on 1.8.9 and 1.12.2. Every other version below 1.12.2 uses Ornithe only. The 1.6.4 Ornithe build needs the Ornithe Standard Libraries mod (OSL) in `mods`. e4mc-retro has no 1.5.x branch, so there is no 1.5.2 build.

Build a family from its directory with `gradlew build` (Windows: `gradlew.bat build`). For example, run `cd legacy/mc1.12` followed by `gradlew.bat build`. The jars are written to the matching loader folder under `legacy/mc1.12/<loader>/build/libs/`; for example, the Forge jar is in `legacy/mc1.12/forge/build/libs/`. The checked-in source is adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro) (Apache-2.0) and e4mc (MIT); retain their notices when redistributing. See [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) for the origins, versions and licenses of bundled binaries. Source: https://github.com/Nozen19/e4versions.

## Cross-version and vanilla join tunnel (every legacy build)

Every legacy build includes the same host-only "cross platform" feature set as the modern e4versions builds. e4mc/e4all relay servers are **not** used.

- **Vanilla join tunnel:** When you open a LAN world, e4versions forwards a local TCP port to ViaProxy (when cross-version translation is on) or to the LAN world, then publishes that port. First choice is a direct router TCP port mapping (UPnP IGD, NAT-PMP or PCP). If that fails, it opens a Bore TCP tunnel through `bore.pub` (control port 7835). If Bore fails too, it starts a Pinggy TCP tunnel with the system `ssh` client (`free.pinggy.io`) and prints an address such as `[e4versions] No mod needed for guests. Vanilla Minecraft can join at xxxxxxx-xx-xx-xx-xx.run.pinggy-free.link:33421.` Guests need no mod. Direct mappings are removed when hosting stops (lease 24 hours; some routers may expire them earlier). All legacy builds support `boreServer` and `borePort` (defaults `bore.pub` and `7835`), including self-hosted Bore servers.
- **Bore limits:** `bore.pub` is a free third-party service, so its availability is not guaranteed. If it is unreachable, `auto` falls back to Pinggy, or set `boreServer`/`borePort` to a self-hosted Bore server.
- **Pinggy limits:** The free tunnel expires after 60 minutes. e4versions reconnects automatically with a new address. OpenSSH (`ssh`) must be installed (on `PATH`, or in the default Windows OpenSSH folder).
- **Cross-version translation:** e4versions starts a local ViaProxy process (ViaVersion, ViaBackwards and add-ons) in front of the LAN world. Tunnel connections go through ViaProxy, so vanilla guests on older or newer supported Minecraft versions can join the same `host:port` address.
- **ViaProxy runtime:** ViaProxy 3.5.1 needs Java 17+. The game still runs on Java 8. e4versions finds a Java 17+ executable automatically (configured path, `E4ALL_JAVA_HOME` or `JAVA_HOME`, Prism Launcher runtimes, common JDK install folders, then `java` on `PATH`). ViaProxy is downloaded on first use (SHA-256 verified) into `config/e4all/viaproxy/`. Set `autoDownloadViaProxy=false` to put `ViaProxy-3.5.1.jar` there yourself.
- **P2P:** On 1.7.10-1.16.5 builds, direct P2P is still available. The public e4all invite-code and signaling workers are enabled by default (`inviteCodeServiceUrl` and `signalingServiceUrl`), so legacy e4versions users and e4all users can join each other with long `v1_...` codes or short `XXXX-XXXX` codes. Blank or retired worker URLs from old configs are updated to these defaults. Game traffic never goes through the workers, and no e4mc/e4all relay is used. The 1.4.7 and 1.6.4 builds have no P2P session; they use the vanilla join tunnel only.

Legacy config keys (`e4all-legacy` TOML in the config folder):

| Key | Default | Meaning |
| --- | --- | --- |
| `vanillaJoinEnabled` | `true` | Publish the LAN world for vanilla clients. |
| `vanillaTunnelMode` | `"auto"` | `auto` (direct port mapping first, then Bore, then Pinggy), `direct`, `bore`, `pinggy`, or `off`. |
| `boreServer` | `"bore.pub"` | Bore TCP tunnel server (default public server or your self-hosted server). |
| `borePort` | `7835` | Bore TCP tunnel control port. |
| `pinggyServer` | `"free.pinggy.io"` | Pinggy SSH server for the fallback tunnel. |
| `pinggyPort` | `443` | Pinggy SSH port. |
| `crossVersionTranslation` | `true` | Run ViaProxy for cross-version guests. |
| `autoDownloadViaProxy` | `true` | Download ViaProxy on first use. |
| `viaProxyMemoryMb` | `512` | Maximum memory for the ViaProxy process. |
| `viaProxyJavaPath` | `""` | Optional full path to a Java 17+ executable. |
| `inviteCodeServiceUrl` | `https://e4all-invite-code-worker.e4all.workers.dev` | Invite-Code Worker for short codes (public e4all worker by default; set your own or empty). |
| `signalingServiceUrl` | `https://e4all-signaling-v2.e4all.workers.dev` | P2P signaling worker (public e4all worker by default; set your own or empty). |
| `debugLogging` | `false` | Verbose debug logging. |

## Other legacy features

These supported builds do not include e4all's Android natives. On the Open to LAN screen, use the **Online Mode: ON/OFF** button to choose whether joining players must authenticate with online accounts, and the **Tunnel Mode** button to cycle Auto, Bore, Pinggy, Direct and Off for vanilla joins on every legacy build. The choice defaults to ON and is also available through `/e4all offline` while hosting (`/e4mc offline` remains as a compatibility alias). Dialtone P2P and Simple Voice Chat are supported on the 1.7.10-1.16.5 builds; both players need e4all/e4versions and Simple Voice Chat installed to use voice chat. The 1.4.7 and 1.6.4 builds are based directly on e4mc-retro: they provide the vanilla join tunnel, ViaProxy and the Tunnel Mode button, but no Simple Voice Chat and no Online Mode button.

The 1.7.10-1.16.5 legacy builds also include e4mc's **hide domain in chat** option. Set `hideDomainInChat=true` in the generated `e4all-legacy` config to hide the address in the LAN announcement. The clickable label still makes the address available for copying (by suggesting it in chat on 1.8/1.12 and copying it directly on 1.16). Android natives are not included.
