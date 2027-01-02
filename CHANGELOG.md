# Changelog

## 3.2.2-beta

* Added a **Forge** build for Minecraft 1.3.2 (`legacy/mc1.3/forge`) and a **Forge** build for Minecraft 1.5.2 (`legacy/mc1.5/forge`). Both are coremods like the 1.4.7 Forge build: install the jar in the Forge `coremods` folder. They bundle Mixin 0.7.11 and log4j 2.3.2 (shaded) and use only the bundled ASM library; they do not bootstrap Mixin and need no extra mod.
* Added a **LiteLoader** build for Minecraft 1.7.10 (`legacy/mc1.7.10/liteloader`). Install the `.litemod` in the LiteLoader `mods` folder. It bundles Mixin 0.7.11, starts it with `MixinTweaker`, needs no extra mod, and reads its config from `config/e4all-legacy/e4all-legacy.toml` like the other legacy builds. Mixin cannot detect the client side on LiteLoader 1.7.10_04, so the build generates a LiteLoader mixin config with all mixins in the main list.
* The new Forge and LiteLoader builds are wired into the legacy build workflow and the publishing tasks. A Gradle dry-run of the publish tasks passed for 1.3.2, 1.5.2 and 1.7.10; no upload was done.
* Live test status (Prism Launcher clients, compiled base versions only, local Bore server in place of `bore.pub`, no guest join):
  * Forge 1.3.2: the client loaded the coremod, started a LAN world on port 58636, created a Bore tunnel on port 20076, and a TCP connection to the tunnel port succeeded.
  * Forge 1.4.7: the client loaded the coremod, started a LAN world on port 53127, showed the join address in chat, and created a Bore tunnel on port 20085.
  * Forge 1.5.2: the client loaded the coremod, started a LAN world on port 54542, showed the join address `127.0.0.1:20046` in chat, created a Bore tunnel on port 20046, and a TCP connection to the tunnel port succeeded.
  * Forge 1.6.4: the client loaded the mod, showed the **Tunnel Mode** button with Bore, started a LAN world on port 53756, showed the join address `127.0.0.1:20004` in chat, created a Bore tunnel on port 20004, and a TCP connection to the tunnel port succeeded.
  * Forge 1.7.10: the client loaded the mod with UniMixins, applied `GuiShareToLanMixin`, started a LAN world on port 63947, showed the join address `127.0.0.1:20007` in chat, created a Bore tunnel on port 20007, and a TCP connection to the tunnel port succeeded.
  * Forge 1.13.2: the Mods screen showed `e4all Legacy 3.2.2-beta`, the Open to LAN screen showed **Online Mode: ON** and **Tunnel Mode: Bore**, the world started on port 57852, chat showed the join address `127.0.0.1:20007`, a Bore tunnel used port 20007, and a TCP connection succeeded.
  * Rift 1.13.2: the log showed `Loaded mod 'e4all_legacy'`, the Open to LAN screen showed **Online Mode: ON** and **Tunnel Mode: Bore**, the world started on port 57885, chat showed the join address `127.0.0.1:20070`, a Bore tunnel used port 20070, and a TCP connection succeeded.
  * LiteLoader 1.7.10: the client loaded `e4all Legacy 3.2.2-beta` from the `.litemod` and read its config from `config/e4all-legacy/e4all-legacy.toml`, so the Open to LAN screen showed **Online Mode: ON** and **Tunnel Mode: Bore**; the world started on port 55596, chat showed the join address `127.0.0.1:20051`, a Bore tunnel used port 20051, and a TCP connection succeeded.
* Not tested in this release: a guest join through the tunnel, P2P joins, voice chat, patch releases other than the compiled base version, the public `bore.pub` server (it was not reachable from the test machine; a LiteLoader test with the default `bore.pub` server failed with `Bore tunnel failed`), and the publish upload itself.
* Bumped all builds to 3.2.2-beta.

## 3.2.1-beta

* Added a **Forge** build for Minecraft 1.7.10 (`legacy/mc1.7.10/forge`). It does not bundle Mixin and needs the **UniMixins** mod in `mods` (declared as a Modrinth dependency).
* Added a **Forge** build for Minecraft 1.6.4 (`legacy/mc1.6.4/forge`). It bundles Mixin 0.7.11 and a coremod; install the jar in `mods`.
* Added a **Forge** build for Minecraft 1.4.7 (`legacy/mc1.4.7/forge`). It is a coremod that bundles Mixin 0.7.11 (shaded); the coremod only uses its ASM library. Install the jar in the Forge `coremods` folder.
* Added **Forge** and **Rift** builds for Minecraft 1.13.2 (`legacy/mc1.13/forge`, `legacy/mc1.13/rift`). The Forge build does not bundle Mixin (ModLauncher 2.1.5 is too old) and needs the **Modern Mixins** mod in `mods` (declared as a Modrinth dependency). The Rift build declares no extra dependency.
* The new Forge builds for 1.7.10, 1.6.4, 1.4.7 and 1.13.2 and the new Rift 1.13.2 build are published to Modrinth; the same Forge builds and the Rift 1.13.2 build are also published to CurseForge. Forge 1.13.2 declares Modern Mixins as a Modrinth dependency.
* Forge 1.3.2, Forge 1.5.2 and LiteLoader are not included in this release. Minecraft 1.3.2 and 1.5.2 still provide Ornithe only.
* Test status: the new Forge 1.7.10, 1.6.4, 1.4.7 and 1.13.2 builds and the Rift 1.13.2 build passed their Gradle builds. They were not run in-game, so their screens, tunnels, Mixin application and commands are unverified.
* Bumped all builds to 3.2.1-beta.

## 3.2.0-beta

* Added a **NeoForge** build for Minecraft 1.20.2 - 1.20.4 (`neoforge-legacy`, compiled against 1.20.2 with NeoForge 20.2.93, Java 17). Widened the existing NeoForge build to list Minecraft 1.20.5 - 1.21.11 and 26.1 - 26.4.1 (compiled against 1.21.1 with NeoForge 21.1.269). Geyser is enabled only on the NeoForge 1.20.5+ build. The NeoForge 1.21.1 and NeoForge 1.20.2 dev clients were tested in-game; the other NeoForge versions passed the Gradle build only.
* Changed publishing to stop uploading extra sources jars to Modrinth and CurseForge. Each loader now publishes one main jar per version. The modern and legacy build workflows also leave sources jars out of their uploaded artifacts.
* Verified the new NeoForge 1.20.2 (`neoforge-legacy`) dev client in-game: the client started, mixins applied, the Open to LAN screen showed `e4all Server Settings`, `Online Mode` and `Tunnel Mode` with no Bedrock (Geyser) button, and **Start LAN World** started the LAN session, ViaProxy 3.5.1 and the direct P2P session with a Long Connection Code and a registered short invite code. A guest join and NeoForge 1.20.3, 1.20.4 and 1.20.5+ were not tested in-game.
* Bumped all builds to 3.2.0-beta.
* Added a **Bedrock (Geyser)** toggle button to the modern Open to LAN screen (Fabric 1.20.5+ and NeoForge 1.20.5+). It switches `geyserEnabled` on or off; the setting applies when you start hosting. The button is only shown on builds where Geyser is supported.
* Fixed Fabric Geyser support detection. The Fabric build now reports Geyser as supported on Minecraft 1.20.5 and newer instead of always returning false. This change was compiled but not run in a Fabric 1.20.5+ client.
* Added `kaleido-config` to the platform dev runtime classpaths (`developmentNeoForge` and `developmentForge`) so dev clients do not fail with a missing `TrackedValue` class. The NeoForge 1.21.1 dev client was run with this; the Forge dev clients were not run.
* Verified the Geyser toggle on the NeoForge 1.21.1 dev client: the Open to LAN screen showed `Bedrock (Geyser): Off`, the button switched it to `On`, the setting was saved as `geyserEnabled = true`, and starting the LAN world started Geyser Standalone 2.13.0 build 1359 on port 19132. A Bedrock client join was not tested.
* Verified the 1.7.10 Ornithe P2P session start after the Dialtone fix: the dev run bound the direct P2P endpoint, printed a Long Connection Code and registered a legacy short invite code. A full P2P guest join was not tested.

## 3.1.2-beta

* Fixed the modern Open to LAN screen layout on small windows so Server Settings, Online Mode and Tunnel Mode no longer overlap the port field or the Start LAN World buttons.
* Added Serveo TCP tunnels through the system `ssh` client (`serveo.net`, port 22). New config options: `serveoServer` and `serveoPort`.
* Added Playit.gg support with unclaimed guest linking. Select Tunnel Mode: Playit.gg, open the printed `https://playit.gg/claim/<code>` link in a browser and continue as a guest; the guest agent key is saved to `playitSecretKey`. e4versions downloads the official Playit.gg `playitd` 2.1.1 agent with SHA-256 verification when no agent is installed. New config options: `playitSecretKey`, `playitAgentPath` and `playitAutoDownload`.
* Changed the Auto tunnel order to Playit.gg, Bore, Pinggy, Serveo and then P2P (direct router port mapping). The Tunnel Mode button now cycles `auto` -> `playit` -> `bore` -> `pinggy` -> `serveo` -> `direct` (shown as P2P) -> `off`.
* Added experimental built-in Geyser support for Fabric 1.20.5+ and NeoForge 1.21.1 only. Enable `geyserEnabled` to run a SHA-256 verified Geyser Standalone 2.13.0 build 1359 process for Bedrock clients on port `geyserPort` (default 19132: UDP for Bedrock gameplay and TCP for NetherNet WebRTC signaling). New config options: `geyserEnabled`, `geyserPort` and `autoDownloadGeyser`. Bedrock cross-play is experimental and was not tested with a real Bedrock client.
* Widened version metadata and published game-version lists for the existing legacy families to list every patch release in their series: 1.4.x, 1.6.x, 1.7.x, 1.8.x, 1.9.x, 1.10.x, 1.11.x, 1.12.x, 1.14.x, 1.15.x and 1.16.x. The jars are still compiled against the base version of each family; other patch releases are not yet verified in-game. Added legacy builds for 1.3.x and 1.5.x (Ornithe only), 1.13.x (Fabric and Ornithe) and 1.17.x (Fabric and Forge), with the same cross-version and vanilla join tunnel support. The 1.13.2 Forge project was removed. Only the 1.14.4 Forge build needs MixinBootstrap; the 1.15.2, 1.16.5 and 1.17.1 Forge builds no longer require it.
* Fixed the 1.14.2, 1.14.4, 1.15.2 and 1.16.5 connection mixin injection error (`ConnectionMixin`) that could crash on startup.
* Changed the legacy `DialtoneServerChannel` to create its voice-mode `ChannelOption` in a Netty 4.0-compatible way. This targets the Netty `NoSuchMethodError` that stopped the P2P session from starting on 1.7.10. The change is compiled into all legacy jars, but a 1.7.10 rerun and a P2P join were not done.
* Live test status: a vanilla Minecraft 1.8.9 guest joined hosts on 1.7.10 Ornithe, 1.8.8 Ornithe, 1.8.9 Ornithe, 1.9 Ornithe, 1.9.4 Ornithe, 1.12.2 Forge and Ornithe, 1.13.2 Fabric and Ornithe, 1.14.2 Fabric, 1.14.4 Fabric, 1.15.2 Fabric, 1.16.5 Fabric, and 1.17.1 Fabric and Forge through the vanilla join tunnel with ViaProxy. The 1.4.7 build opened a LAN world with the tunnel active (no guest join). The remaining legacy builds (Forge 1.8.9, 1.14.4, 1.15.2 and 1.16.5; Quilt 1.14.4, 1.15.2 and 1.16.5; Ornithe 1.3.2, 1.5.2 and 1.6.4) passed their Gradle builds but were not verified with a guest. Patch releases other than the base version of each family were not tested in-game.
* Bumped all builds to 3.1.2-beta.

## 3.1.1-beta

* Updated the mod icon/logo on every modern and legacy build.
* Added Nozen19 as an author in all mod metadata.
* Added a **Tunnel Mode** button to the Open to LAN screen on every build. It cycles `auto` -> `bore` -> `pinggy` -> `direct` -> `off`.
* Added `boreServer` and `borePort` config options to all legacy builds. Legacy builds previously used the fixed `bore.pub:7835` server.
* Fixed vanilla join on Minecraft 1.4.7. The LAN address returned by `shareToLAN` is a plain port number, so the tunnel did not start before.
* Fixed the Minecraft version constraints for Forge 1.14.x/1.15.x and Quilt 1.14.x/1.15.x so the loaders accept those builds.
* Pinggy now also finds `ssh` in the default Windows OpenSSH folder when `ssh` is not on `PATH`. It also writes the temporary SSH known-hosts entry to the system temp folder instead of a `NUL` file in the game folder on Windows.
* Bumped all builds to 3.1.1-beta.
* Note: if the public `bore.pub` server is unreachable, `auto` falls back to Pinggy. Use `boreServer`/`borePort` for a self-hosted Bore server, or select Pinggy, Direct or Off with the Tunnel Mode button.

## 3.1.0-beta

* Added a Bore TCP tunnel (`bore.pub`, port 7835) for vanilla joins. `vanillaTunnelMode=auto` now tries a direct router port mapping first, then Bore, then Pinggy. Modern builds add the `bore` mode and `boreServer`/`borePort` config options. All legacy builds also try Bore before Pinggy (fixed `bore.pub:7835`).
* Restored e4all P2P and invite-code compatibility: the public e4all invite-code and signaling workers are now the defaults, so e4versions and e4all users can join each other with long `v1_...` codes and short `XXXX-XXXX` codes. Blank or retired worker URLs in old configs are updated to the new defaults. Game traffic still goes directly between peers; no game relay is used.
* Added Minecraft 1.21.1 NeoForge support.
* Added legacy builds: 1.8.8 Ornithe, 1.8.9 Forge, 1.9 Ornithe, 1.9.4 Ornithe and 1.14.2 Fabric.
* Updated mod metadata, README and privacy notices for the Bore tunnel and the e4all P2P backend defaults.
* Bumped all builds to 3.1.0-beta.
* Note: Steam relay support is not included in this release. The j4mc relay is not included (closed-source backend without public API docs).


## 3.0.0

* Switched to direct-only P2P (no more relays, brokers, or relay fallback). Both host and guests need e4all installed now.
* Added optional Cloudflare Workers for short invite codes and signaling (`services/`). Game traffic never goes through them.
* Added Long Connection Codes (`v1_...`) with direct IPv4/IPv6/LAN candidates that work offline without any backend. Chat now shows `v1... (click to copy)` instead of flooding the chat box.
* Added the e4all Join screen in Multiplayer with Short Invite Code (`XXXX-XXXX`) and Long Connection Code (`v1_...`) inputs + paste buttons.
* Added STUN discovery, UPnP/NAT-PMP/PCP port mapping, and coordinated UDP hole punching (also for Simple Voice Chat).
* Natives are now bundled directly in the jar instead of downloaded at runtime (with SHA-256 verification and glibc/musl/bionic checks). Android ARM64 now has bundled iroh natives for direct P2P.
* Removed the external `iroh-java` dependency and vendored the bindings.
* Added Minecraft 26.4.1 support for Fabric, NeoForge, and Forge, plus Forge 26.4 support.
* Added Minecraft 1.7.10 legacy support (Forge, Legacy Fabric, Ornithe) with Online Mode, UUID Fixer, P2P, SVC, and commands.
* Dropped the `legacy-fabric-api` requirement on legacy 1.8.9/1.12.2 Fabric and removed `cloudflared` from 1.12.2.
* Reworked `/e4all doctor` to drop relay/broker checks and show bundled native and direct-network info instead.
* Replaced the old relay/broker config options with backend, STUN, UPnP/NAT-PMP/PCP, DHT (off by default), and direct timeout options.
* Added Italian (`it_it`) and Venetian (`vec_it`) translations (thanks @ToastedPotat) and updated English/German text.
* Added the e4all server settings: optional password protection, saved short invite codes (up to 30days saved) and MOTD settings. Icons aren't supported yet or will not get added altogether.
* Reworked guest joins to **Direct First with automatic signaling coordination**: guests attempt a direct connection immediately and only start signaling preparation asynchronously after a definite retryable direct failure or after the provisional `directFirstSignalingThresholdMs` (default `2000` ms) while keeping the running direct attempt alive. No new mandatory settings are required.
* Shared per-attempt join budget (`directConnectTimeoutMs * 2`) with at most one automatic signaling-assisted additional run; manual retries get a fresh budget. Password/auth, invalid/expired code, deliberate refusal, incompatibility, and cancellation failures never trigger automatic signaling fallback.
* Switched host signaling to a long-lived WebSocket (`/api/v1/sessions/{id}/ws?role=host&peerId=...`) with bounded exponential reconnects and incompatible-worker detection instead of HTTP polling. Legacy HTTP signaling endpoints and invite-code behavior remain preserved for released clients, and Long Connection Codes (`v1_...`) continue working without either worker.
* Forwarded `ConnectScreen` cancellation (`channelFuture.cancel` / `connect.aborted`) to the join orchestrator and isolated per-ticket password storage in `PendingPasswordAuth`.


## 2.6.1-beta

* Added Minecraft 26.4 ("Deep Freeze") support for Fabric and NeoForge.
* Fabric 26.4 support uses the modern build (no Fabric API required); NeoForge 26.4 support requires NeoForge 26.4.0.0-beta or newer.
* Forge stays on 1.18.x - 26.3 for now, since MinecraftForge has not published a 26.4 build yet.
* Updated the supported-versions table in the README.
* Fixed a Simple Voice Chat bug.


## 2.6.0

* Added UUID Fixer to resolve real Mojang UUIDs for offline-mode players (with async lookups, persistent TTL caching, and offline-UUID fallback across modern and legacy builds).
* Fixed a glitch that prevented joining public multiplayer servers unrelated to e4all.


## 2.5.5

* Updated the Discord invite link in `fabric.mod.json`.
* Fixed relay map fallback caching so failed fetches aren't stuck cached for 10 min.
* Fixed some `DialtoneChannel` read/write queue issues and added limits/cleanup to `NetDns` lookups.
* Voice chat P2P fixes (async Dialtone/RTT, buffer/queue handling, cleanup on player leave). Added `/e4all voice retry [player]`.
* Added `/e4all status`. `/e4all conninfo <player>` now works on 1.18-1.20.1. Added tooltip for Online Mode button (1.19.3+) and a whitelist hint when hosting offline.
* Fixed missing translation keys, updated English/German translations.
* `/e4all doctor` and native host checks run in parallel now, also cached native hash/config files.
* Split `VoiceControlPayload` into smaller classes, cached reflection lookups for screens.
* ARM64 support for Windows, Linux and macOS desktops.
* Android just uses the regular jar now, it downloads natives on first launch (no more separate -android file).
* `/e4all doctor` now shows native download info.
* Forge builds for 1.18 through 26.3 (legacy jar for 1.18-1.20.4, modern jar for 1.20.5+).
* 26.4-pre-1, 26.4-pre-2, 26.4-pre-3, and 26.4-rc-1 (Fabric) support (including the 26.4-pre-1 login encryption changes).
* Removed the required Fabric API dependency on Fabric (command registration now works directly via mixin without Fabric API).
* Fixed the "Online Mode" button appearing in the wrong place on some versions.
* Fixed "Invalid Session" for offline players joining LAN worlds.
* Legacy builds (1.8.9, 1.12.2 and 1.16.5) are out of beta now.
* Added Simple Voice Chat support to legacy builds (alongside P2P and Offline Mode). Both players still need e4all and SVC installed.
* Fixed guests bypassing the whitelist/ban list when the host was the only one in the world.

## 2.5.0

* Java 8 legacy builds for 1.8.9, 1.12.2 and 1.16.5 (Forge, Fabric, Legacy Fabric, Ornithe, Quilt). Were in beta at the time, now full releases with SVC.
* GitHub issue templates for bug reports, feature requests and translations.

## 2.3.0

* Ported Forge to Minecraft 1.20.6 - 26.3.
* The Forge version of 2.3.0 for 1.18-1.20.4 will come out late.
* Added 26.4 snapshot support up to snapshot 5 (Fabric & NeoForge).
* Added a new chat box when hosting a world.
* Fixed NoChatReports crash on newer Minecraft versions (1.21+).
* Fixed random disconnects and timeout issues on Dialtone (P2P).
* Other minor fixes and cleanups.

## 2.2.0

* Synced upstream changes from e4mc 6.2.1 through 6.2.3.
* Added `/e4all conninfo <player>` command (or `/e4mc conninfo`) to check connection details and see if someone is on direct P2P or relay (1.20.2+).
* Updated dependencies (iroh-java 0.1.2, mixinextras-forge 0.5.4).
* Added 26.4 snapshot 2 support (Fabric).
* Fixed Krypton compatibility and world joining issues. (krypton is useless alongside e4all but there's still people installing krypton and e4all)
* Fixed crash on Minecraft versions 1.19-1.19.2 caused by the NoChatReports integration.
* Reverted some earlier connection changes that weren't in e4mc.
* Removed Mod Menu config screen and internal cleanups.
* Other minor fixes.

## 2.1.1

- Added 26.3 support.
- Fixed guests getting kicked a few seconds after joining on 1.18-1.20.1.
- Fixed voice chat on 1.18-1.20.1 and missing chat names on 1.20.1.
- Fixed hosting crashes on 1.18-1.20.4 and Android.
- Direct connections now fall back to the relay if they fail.
- Fixed "Timed out" issue only happening on 1.21.1
## 2.1.0

### Bug Fixes
* Some bug fixes, like fixing Sable compatibility with e4all's SVC feature, fixing relay problems and other problems some individuals had. Though one person experiences a bug where they couldn't break any blocks, which I confirmed but I could genuinly not find out the reason, I also coudln't recreate this bug with another person, it was a bug only he had, this still isn't fixed. Another bug fixed is: I fixed the NCR implementation in this mod.

### P2P SVC
* Voice chat (SVC) now runs ONLY over direct player-to-player connections, this is because I don't want to put extra weight on e4mc's relay that I use. If somebody doesn't support P2P then they can't use SVC.

### Android
* Relay hosting works on Android
* The "-android" jar variant bundles the aarch64 natives; the plain release jar stays slim.

### Krypton
* If e4all is installed alongside Krypton it shouldn't be a problem anymore :) (though I don't recommend using Krypton alongside e4all as it's useless)

## 2.0.0-beta.3
### New Features & Compatibility
* Ported `e4all` to support Minecraft `26.3-snapshot-9` for Fabric and NeoForge.
* Fixed really bad bugs.

## 2.0.0-beta.2 (upstream port: e4mc 6.2.1)

### Upstream Port
 * Ported changes from upstream e4mc 6.1.1 through 6.2.1
 * Updated Gradle (8.14.4 → 9.6.1), Shadow plugin (8.3.6 → 9.6.1), and mod-publish-plugin (1.1.0 → 2.1.1)
 * Fixed Dialtone connection issues in Minecraft 1.19 by removing stale address caching (upstream 6.2.1 fix)
 * Also fixed some bugs in the mod

### 2.0.0-beta

### Fixes
 * SVC (Simple Voice Chat): Ongoing bug fixes (WIP).
 * Xaero's Mods: Fixed compatibility issues with Xaero's Minimap and WorldMap (WIP).

### 2.0.0-alpha
* Voice chat integration

### 1.6.4
* **Fixes:**
  * Improved offline mode compatibility by injecting into server authentication checks and adding missing yarn mapping redirects.

### 1.6.3
* **Fixes:**
  * Fixed "Invalid Session" connection issues for offline players joining LAN worlds.
* **Removals:**
  * Removed Simple Voice Chat (SVC) integration temporarily to resolve connection bugs.

### 1.6.2
* **Fixes:**
  * Fixed connection errors, invalid sessions, and voice chat bridge crashes.
  * Gated secure profile disabling and chat signature changes under offline mode.
* **Translations:**
  * Integrated new community translations from upstream e4mc pull requests:
    * @nunoguevara - Indonesian translation (new) [e4mc PR #293]
    * @NuruddinPlays - Updated Malay & Malay (Jawi) translations [e4mc PR #292]
    * @zelear - Added missing German & Russian translation keys [e4mc PR #280]


### 1.6.0
* https://github.com/Synquox/e4all/pull/7 Pull request from khoingt helped making this fix.
* Fixed offline mode connection issues on Dialtone.
* Voice Chat sadly doesn't work :( 
* Fixed errors not showing up when using commands.
* Fixed some crashes with other mods.
* Integrated community translations from the original e4mc repository. Huge thanks to the translators:
  * @zelear (Bashkir, German, Russian, Tatar)
  * @emi0x0 (Dutch)
  * @Fjuro & @Luky12568 (Czech)
  * @Axillux (Kazakh, Russian, Vietnamese)
  * @KiwiCabreaoo (Andalusian Spanish)
  * @kluas005 (Portuguese Brazil)
  * @Lucanoria (German)
  * @NuruddinPlays (Malay)
  * @Biquaternions (Spanish)
  * @Tarteroycc (Ukrainian)
  * @vazanoir (French)
  *(Note: English is 100% finished. Other languages are only ~30% finished as they lack translations for the newer e4all Offline Mode features).*

### 1.5.6
* Fixed voice chat. correction: doesn't work :(
* Fixed an issue that made 26.1.x for Fabric not work.

### 1.5.2
* **Major Netty & Voice Chat Overhaul:**
  * Fixed TCP timeout issues and Ghost Servers on Minecraft 26.1.x (Netty 4.2) by rewriting the `VoiceChatBridgeInitializer` to comply with Netty 4.2's `@Sharable` limitations.
  * Fixed Simple Voice Chat bridge for proxy connections! You can now use voice chat over the public proxy IP, not just peer-to-peer (Dialtone) connections.
  * Fixed a pipeline race condition that caused Voice Chat data to be silently dropped on all versions.
* **Offline Mode & UI Improvements (from 1.4.0/1.5.0):**
  * Added an "Online Mode" toggle button directly to the "Open to LAN" screen for Forge, Fabric, and NeoForge (Minecraft 1.20.1+). This already existed but glitched...
  * Built-in No-Chat-Reports: Player signatures are automatically stripped when Offline Mode is active, preventing annoying chat warnings. Secure profiles are automatically disabled.
  * Added red warning messages in chat when starting a LAN server with Offline Mode enabled.
* **Compatibility & Stability (from 1.4.0/1.5.1):**
  * Fixed some things.

### 1.3.0
* Added Simple Voice Chat support! Voice chat now works fine over e4all tunneled connections.
* Fixed memory leaks related to voice chat packet handling.
* Fixed accidental disconnections when a Dialtone connection failed.
* Fixed wrong icon paths in Forge and NeoForge mod files.
* Updated the repository links in the Fabric mod files.

### 1.2.0
* Fixed a DecoderException ("incorrect header check") on Dialtone connections by skipping unnecessary Minecraft packet compression.
* Better UI compatibility across versions by using reflection for the "Open to LAN" screen changes.
* Made sure networking tunnels clean up their resources properly.
* Prepped everything for wider release under the new e4all brand.

## 6.1.0

- Support for 26.1 added. Note that Fabric requires the use of a separate modern jar for 26.1!

## 6.0.6

- Slightly improved mod compatibility. Should now work with the next version of ViaFabricPlus.

## 6.0.5

- Fixed connecting to servers not working on Forge due to a Loom bug.
- Fixed Dialtone connections not working on Forge due to a Mixin limitation.

## 6.0.4

- Fixed an erroneous warning message. oops!

## 6.0.3

- Fixed a crash with certain Minecraft versions. Again.

## 6.0.2

- Fixed Dialtone being broken for 1.18-1.20.

## 6.0.1

- Fixed a crash with certain Minecraft versions.

## 6.0.0

- Changed mod ID to `e4mc` from `e4mc_minecraft`.
- Introduced Dialtone! When installed on *both sides*, e4mc will now establish a direct connection.

## 5.5.4

- Fixed a regression on 1.21.11 and above due to Minecraft using Netty 4.2.

## 5.5.3

- Mildly improved performance and footprint by reusing Minecraft's `EventLoopGroup`.
- Fixed the inability to join using certain Forge versions with the message "Disconnected".
- Fixed an issue where e4mc would keep an unjoinable ghost session running after closing the world.

## 5.5.2

- Fixed some errors by updating dependencies.

## 5.5.1

- Fixed a crash on some NeoForge versions

## 5.5.0

- Added `/e4mc doctor`, which prints e4mc-related diagnostics for troubleshooting

## 5.4.2

- Now supports 1.21.9, 1.21.10, 1.21.11

## 5.4.1

- You can no longer lock yourself out of a world by banning yourself or forgetting to whitelist yourself

## 5.4.0

- Now supports 1.21.6
- Now restores basic administration commands such as /ban and /whitelist for LAN servers.

## 5.3.1

- Now supports 1.21.5

## 5.3.0

- Added Malay and Malay (Jawi) translations (by  NuruddinPlays)
- Added Spanish translation (by Biquaternions)
- Fixed constant redownloads of natives

## 5.2.1

- Removed accidentally added debug message

## 5.2.0

- Added NeoForge support
- Added French translation (by vazanoir)
- Added Ukrainian translation (by Tarteroycc)
