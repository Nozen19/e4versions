# e4all legacy builds

These isolated Gradle builds target Java 8 and use the upstream e4mc Retro platform adapters as their loader/version baseline. They are kept separate from e4all's Java 17+ builds because legacy Minecraft APIs, mappings, and Gradle plugins are incompatible with the current `common` project.

| Exact Minecraft version supported | Loader artifacts |
| --- | --- |
| 1.4.7 | Ornithe |
| 1.6.4 | Ornithe |
| 1.7.10 (1.7.1-1.7.10 on Ornithe) | Ornithe |
| 1.8.9 | Ornithe |
| 1.12.2 | Forge, Ornithe |
| 1.14.4 | Fabric, Forge, Quilt |
| 1.15.2 | Fabric, Forge, Quilt |
| 1.16.5 | Forge, Fabric, Quilt |

Forge is supported only on 1.12.2 and newer. Every version below 1.12.2 uses Ornithe only. The 1.6.4 Ornithe build needs the Ornithe Standard Libraries mod (OSL) in `mods`. e4mc-retro has no 1.5.x branch, so there is no 1.5.2 build.

Build a family from its directory with `gradlew build` (Windows: `gradlew.bat build`). For example, run `cd legacy/mc1.12` followed by `gradlew.bat build`. The jars are written to the matching loader folder under `legacy/mc1.12/<loader>/build/libs/`; for example, the Forge jar is in `legacy/mc1.12/forge/build/libs/`. The checked-in source is adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro) (Apache-2.0) and e4mc (MIT); retain their notices when redistributing. See [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) for the origins, versions and licenses of bundled binaries.

## Cross-version and host-only public relay (every legacy build)

Every legacy build includes the same host-only "cross platform" feature set as the modern e4all builds:

- **Host-only public relay:** When you open a LAN world, e4all joins the public e4mc TCP relay (broker `broker.e4mc.link`, relay `test.e4mc.link:25575` by default) and prints `[e4all] No mod needed for guests. Vanilla Minecraft can join at <domain> (port 25565).` Guests need no mod.
- **Cross-version translation:** e4all starts a local ViaProxy process (ViaVersion, ViaBackwards and add-ons) in front of the LAN world. Relay connections go through ViaProxy, so vanilla guests on older or newer supported Minecraft versions can join the same domain on port 25565.
- **ViaProxy runtime:** ViaProxy 3.5.1 needs Java 17+. The game still runs on Java 8. e4all finds a Java 17+ executable automatically (configured path, `E4ALL_JAVA_HOME` or `JAVA_HOME`, Prism Launcher runtimes, common JDK install folders, then `java` on `PATH`). ViaProxy is downloaded on first use (SHA-256 verified) into `config/e4all/viaproxy/`. Set `autoDownloadViaProxy=false` to put `ViaProxy-3.5.1.jar` there yourself.
- **P2P:** The e4mc-retro QUIC P2P session is still started. Its relay selection also defaults to the e4mc.link broker and relay.

Legacy config keys (`e4all-legacy` TOML in the config folder):

| Key | Default | Meaning |
| --- | --- | --- |
| `publicRelayEnabled` | `true` | Publish the LAN world through the public relay. |
| `crossVersionTranslation` | `true` | Run ViaProxy for cross-version guests. |
| `autoDownloadViaProxy` | `true` | Download ViaProxy on first use. |
| `viaProxyMemoryMb` | `512` | Maximum memory for the ViaProxy process. |
| `viaProxyJavaPath` | `""` | Optional full path to a Java 17+ executable. |
| `useBroker` / `brokerUrl` | `true` / `https://broker.e4mc.link/getBestRelay` | Relay broker selection. |
| `relayHost` / `relayPort` | `test.e4mc.link` / `25575` | Fixed relay when `useBroker=false`. |
| `debugLogging` | `false` | Verbose debug logging. |

## Other legacy features

These supported builds do not include e4all's Android natives. On the Open to LAN screen, use the **Online Mode: ON/OFF** button to choose whether joining players must authenticate with online accounts. The choice defaults to ON and is also available through `/e4all offline` while hosting (`/e4mc offline` remains as a compatibility alias). Dialtone P2P and Simple Voice Chat are supported on the 1.7.10-1.16.5 builds; both players need e4all and Simple Voice Chat installed to use voice chat. The 1.4.7 and 1.6.4 builds are based directly on e4mc-retro: they provide QUIC P2P, the public relay and ViaProxy, but no Simple Voice Chat and no Online Mode button.

The legacy builds also include e4mc's **hide domain in chat** option. Set `hideDomainInChat=true` in the generated `e4all-legacy` config to hide the address in the LAN announcement. The clickable label still makes the address available for copying (by suggesting it in chat on 1.8/1.12 and copying it directly on 1.16). Android natives are not included.
