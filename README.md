<div align="center">
  <h1>e4versions</h1>
  <p><b>The e4all cross-version fork that lets anyone join your LAN world from anywhere, including vanilla clients. Supports 1.3.2 to 1.16.5 legacy builds and modern versions, offline accounts, Simple Voice Chat, and more. No e4mc relays.</b></p>

  <p align="center">
    <a href="https://modrinth.com/mod/e4versions">
      <img src="https://img.shields.io/badge/Modrinth-Download-00AD5C?style=for-the-badge&logo=modrinth&logoColor=white" alt="Modrinth Download" />
    </a>
    <a href="https://www.curseforge.com/minecraft/mc-mods/e4versions">
      <img src="https://img.shields.io/badge/CurseForge-Download-F16436?style=for-the-badge&logo=curseforge&logoColor=white" alt="CurseForge Download" />
    </a>
    <a href="https://github.com/Nozen19/e4versions">
      <img src="https://img.shields.io/badge/GitHub-Repository-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub" />
    </a>
  </p>
</div>

---

### e4versions fork (this repository)

e4versions is a fork of [Synquox/e4all](https://github.com/Synquox/e4all) that keeps built-in cross-version support and vanilla-client join, but it does **not** use any e4mc/e4all relay servers (no `e4mc.link` broker, no `test.e4mc.link` relay, no e4mc QUIC relay). All relay code was removed or disabled to follow the e4mc compliance update.

- **Cross-version translation:** When the host opens a LAN world, e4versions starts a local **ViaProxy** process that bundles **ViaVersion**, **ViaBackwards**, **ViaRewind**, **ViaLegacy** and the other ViaVersion add-ons. Tunnel connections go through ViaProxy, so guests on older or newer Minecraft versions can join the same address.
- **Vanilla join without e4mc relays:** e4versions forwards a local TCP port to ViaProxy (when translation is on) or directly to the LAN world (when it is off), and publishes that port in this Auto order:
  - **Playit.gg (first choice, when linked):** Playit.gg runs the official `playitd` 2.1.1 agent with SHA-256 verification. If no agent key is saved, select **Tunnel Mode: Playit.gg** once, open the printed `https://playit.gg/claim/<code>` link in a browser, and continue as a guest. The guest agent key is saved to `playitSecretKey`. Playit.gg needs to download the agent on first use (about 8 MB). Configure `playitAgentPath`, `playitAutoDownload` or `playitSecretKey` if you want to manage the agent yourself.
  - **Bore TCP tunnel (second choice):** e4versions opens a Bore tunnel through `bore.pub` (control port 7835) and prints the public `host:port` address. Bore uses its own TCP protocol and needs no account or extra program. You can change `boreServer` and `borePort` in the config, including to a self-hosted Bore server. The public `bore.pub` server is a free third-party service, so its availability is not guaranteed.
  - **Pinggy TCP tunnel (third choice):** e4versions runs the system `ssh` client to open a reverse TCP tunnel through Pinggy (`free.pinggy.io`, port 443) and prints an address such as `xxxxxxx-xx-xx-xx-xx.run.pinggy-free.link:33421`. This works behind CGNAT and needs no account, but the free tunnel expires after 60 minutes and e4versions reconnects automatically with a new address. OpenSSH (`ssh`) must be installed (on `PATH`, or in the default Windows OpenSSH folder); Windows 10/11, Linux and macOS usually include it.
  - **Serveo TCP tunnel (fourth choice):** e4versions runs the system `ssh` client to open a reverse TCP tunnel through Serveo (`serveo.net`, port 22). Serveo public TCP needs a free Serveo account with your SSH public key added in the Serveo console; anonymous SSH access no longer works for public TCP. Change `serveoServer` and `serveoPort` in the config if needed.
  - **P2P direct router port mapping (fifth choice):** UPnP IGD, NAT-PMP or PCP adds a temporary TCP port mapping on your router, and the host prints its public IPv4 address plus port. No third-party tunnel is involved. The mapping is removed when hosting stops (lease 24 hours; some routers may expire it earlier). This works only when your router supports UPnP/NAT-PMP/PCP and you are not behind CGNAT.
  - Guests with a **vanilla Minecraft client** join the printed `host:port` address with **Multiplayer -> Direct Connect**. They need no mod. For the best results, the host should use **Offline Mode** (or `False + UUID Fix`) when vanilla guests join an online-mode account.
  - Tunnel modes: `auto` (Playit.gg, then Bore, then Pinggy, then Serveo, then P2P direct mapping), `playit` (Playit.gg only), `bore`, `pinggy`, `serveo`, `direct` (P2P router mapping only, shown as P2P), or `off`. Use the **Tunnel Mode** button on the Open to LAN screen (or edit `vanillaTunnelMode` in the config) to choose between them; the button cycles `auto` -> `playit` -> `bore` -> `pinggy` -> `serveo` -> `direct` (P2P) -> `off` and is available on every modern build and on the legacy builds tested in-game (see [legacy/README.md](legacy/README.md)).
- **Hosts:** Install this fork on a supported host build and open a LAN world. On first use, e4versions downloads ViaProxy 3.5.1 from the official GitHub release (SHA-256 verified) into `config/e4all/viaproxy/`. Set `autoDownloadViaProxy = false` in the config if you want to place `ViaProxy-3.5.1.jar` there yourself.
- **Experimental Geyser (Bedrock) support:** On Fabric 1.20.5+ and NeoForge 1.20.5+ only, use the **Bedrock (Geyser)** button on the Open to LAN screen (or set `geyserEnabled = true`) to run SHA-256 verified Geyser Standalone 2.13.0 build 1359. The button is only shown on builds where Geyser is supported. The toggle was verified on the NeoForge 1.21.1 dev client; Fabric 1.20.5+ and the other NeoForge versions were compiled but not run in-game. It listens on port `geyserPort` (default 19132) and connects to the LAN/ViaProxy port. Bedrock players join the host's LAN IP on UDP port 19132; NetherNet WebRTC signaling also opens TCP on the same port, so forward both UDP and TCP if you use a manual port forward. This feature is experimental and off by default; `autoDownloadGeyser` controls the first-use download.
- **Direct P2P:** The `v1_...` / short-code P2P path needs e4versions or e4all on both sides and does not use e4mc relays. The public e4all invite-code and signaling workers are enabled by default (`inviteCodeServiceUrl` and `signalingServiceUrl`), so e4versions and e4all users can join each other with long codes or short `XXXX-XXXX` codes. Blank or retired worker URLs in old configs are updated to these defaults. Game traffic still never goes through the workers, and `v1_...` codes work without any backend. The legacy 1.3.2, 1.4.7, 1.5.2 and 1.6.4 builds use the vanilla join tunnel only (they have no P2P session; their e4mc QUIC relay sessions were removed).
- **Guests with the mod:** Install nothing. Use **Multiplayer -> Direct Connect** and enter the printed `host:port` address. Fork builds are available for Fabric/Forge/Quilt 1.14.4, 1.15.2 and 1.16.5; Fabric 1.14.2; Fabric and Forge 1.17.1; Fabric, Forge, Ornithe and Rift 1.13.2; Forge and Ornithe 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10 (1.7.1-1.7.10), 1.8.9 and 1.12.2; LiteLoader 1.7.10; Ornithe 1.8.8, 1.9 and 1.9.4; and NeoForge 1.20.2 - 1.20.4 and 1.20.5 - 26.4.1.
- **Short codes for legacy P2P guests:** Minecraft 1.12.2 limits the Direct Connect address to 128 characters, but a long `v1_...` code is longer. When cross-version translation is on, the host automatically creates a short `XXXX-XXXX` invite code. Legacy guests that use e4versions should enter the short code.
- **Protocol translation errors:** e4versions starts ViaProxy with `--ignore-protocol-translation-errors`. With ViaProxy 3.5.1, packets that fail translation are dropped instead of disconnecting the guest.
- **Config:** `crossVersionTranslation` turns the feature on or off (default on), and `viaProxyMemoryMb` sets the proxy memory limit (default 512 MB). Vanilla join settings are `vanillaJoinEnabled` (default on), `vanillaTunnelMode` (`auto`), `boreServer` (`bore.pub`), `borePort` (`7835`), `pinggyServer` (`free.pinggy.io`), `pinggyPort` (`443`), `serveoServer` (`serveo.net`), `serveoPort` (`22`), `playitSecretKey`, `playitAgentPath` and `playitAutoDownload`. Geyser settings are `geyserEnabled` (default off), `geyserPort` (`19132`) and `autoDownloadGeyser`. `inviteCodeServiceUrl` and `signalingServiceUrl` default to the public e4all workers for e4all compatibility; set them to empty to disable backend workers. Use `/e4all status` to see the translation server state.

> ViaProxy, the Playit.gg `playitd` agent and Geyser Standalone are downloaded at runtime and are not bundled inside the mod jar. ViaVersion, ViaBackwards and ViaRewind are distributed inside ViaProxy under their own licenses. Pinggy and Serveo are external SSH services; no Pinggy or Serveo binary is bundled. Playit.gg and Geyser are third-party services with their own terms.
>
> **Source code and binaries:** the full source for every build (modern 1.18+ / 26.x+ and legacy 1.4.7-1.16.5) is in this repository: https://github.com/Nozen19/e4versions. The native libraries are built by public GitHub Actions from [Synquox/e4all-natives](https://github.com/Synquox/e4all-natives). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for the exact origin, version, hash and license of every native and third-party binary, and use `.github/workflows/build-modern.yml` / `.github/workflows/build-legacy.yml` to rebuild the jars from source.

---

### What is e4all?
e4all is a Minecraft mod that lets you open your singleplayer LAN world to friends over the internet. No port forwarding, no router setup, and no third-party VPN apps like Hamachi or Radmin required.

It is a fork of **e4mc** with fixes and extra features: **offline account support** (Online Mode toggle), **e4all Server Settings** (optional password protection, saved short invite codes up to 30 days, and MOTD), **Simple Voice Chat (SVC)**, **Android** support, **ARM64 desktop** support, and **Krypton** compatibility. e4versions adds built-in cross-version translation and a relay-free vanilla join tunnel.

---

### Quick Tutorial

#### As the Host:
1. Put `e4versions` in your `mods` folder and launch Minecraft.
2. Load your singleplayer world.
3. Hit Esc and click Open to LAN.
4. Configure your game mode and cheats as usual. Optionally click the **Tunnel Mode** button to choose how vanilla clients connect: **Auto** (default), **Playit.gg**, **Bore**, **Pinggy**, **Serveo**, **P2P**, or **Off**.
5. If you or your friends use offline accounts, click the **Online Mode** button to switch to **False (Offline)**, or **False + UUID Fix** so premium players keep their inventories and progress. You can also toggle it in-game via `/e4all uuidfixer`.
6. Optionally open **e4all Server Settings** to set a password, save your short invite code (up to 30 days), or set a MOTD.
7. Click Start LAN World.
8. For **vanilla guests**, copy the printed `host:port` address from chat (Playit.gg, Bore, Pinggy, Serveo or P2P direct mapping). For **P2P guests with the mod**, copy the **Long Connection Code** (`v1_...`) or **Short Invite Code** (`XXXX-XXXX`).
9. Send the address or code to your friends.

#### As the Joining Friend:
- **Vanilla client:** Multiplayer -> **Direct Connect**, enter the printed `host:port` address. No mod needed.
- **With e4versions installed:** Multiplayer -> **e4all Join**, paste the P2P code and click **Join Direct P2P** (direct connection, no relays).

#### Using Simple Voice Chat (SVC):
- Both the host and joining player need e4all/e4versions and Simple Voice Chat installed.

---

### Differences Between e4mc, e4all and e4versions

| Feature | e4mc | e4all | e4versions | Details |
| :--- | :---: | :---: | :---: | :--- |
| **Cross-version support** | ❌ | ❌ | ✅ | Built-in ViaProxy lets vanilla clients on other versions join. |
| **Vanilla join (no mod)** | ✅ (e4mc relays) | ❌ | ✅ (no e4mc relays) | Playit.gg, Bore, Pinggy, Serveo or P2P direct router mapping (UPnP/NAT-PMP/PCP) in that Auto order. |
| **Tunnel Mode button** | ❌ | ❌ | ✅ | Cycles Auto, Playit.gg, Bore, Pinggy, Serveo, P2P and Off in the Open to LAN menu on every modern build and on the tested legacy builds. |
| **e4mc/e4all relays** | ✅ | ❌ | ❌ removed | No e4mc.link broker or relay is used. |
| **Offline Mode** | ❌ | ✅ | ✅ | Online Mode toggle right in the Open to LAN menu. |
| **UUID Fixer** | ❌ | ✅ | ✅ | Resolves real Mojang UUIDs for joining players in False + UUID Fix mode. |
| **e4all Server Settings** | ❌ | ✅ | ✅ | Optional password, saved short invite codes, and MOTD. |
| **Simple Voice Chat (SVC)** | ❌ | ✅ | ✅ | Voice chat works over P2P. |
| **Android / ARM64** | ❌ | ✅ | ✅ | Works on Android Java launchers and ARM64 desktops. |
| **Legacy Versions** | ❌ | ✅ | ✅ | Builds for 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.8, 1.8.9, 1.9, 1.9.4, 1.12.2, 1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5 and 1.17.1, with ViaProxy cross-version and the relay-free vanilla join tunnel. |

---

### Supported Versions & Mod Loaders

This table lists the supported builds in this fork.

| Loader | Supported Minecraft Versions | Status |
| :--- | :--- | :---: |
| **Fabric** | 1.18.x - 26.4.1 | Supported |
| **NeoForge** | 1.20.2 - 26.4.1 | Supported (1.20.2 - 1.20.4 via `neoforge-legacy`; NeoForge 1.20.2 and 1.21.1 tested in-game) |
| **Forge** | 1.18.x - 26.4.1 | Supported (26.4 needs Forge 67.0.0+, 26.4.1 needs Forge 68.0.0+) |
| **Legacy Ornithe** | 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.8, 1.8.9, 1.9, 1.9.4, 1.12.2, 1.13.2 | Supported (cross-version + vanilla join tunnel; the 1.6.4 build also needs Ornithe Standard Libraries) |
| **Legacy Forge** | 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.9, 1.12.2, 1.13.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1 | Supported (cross-version + vanilla join tunnel; 1.3.2, 1.4.7 and 1.5.2 are coremods in `coremods`; 1.7.10 needs UniMixins; 1.13.2 needs Modern Mixins; 1.14.4 needs MixinBootstrap) |
| **Legacy Fabric / Quilt** | 1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1 | Supported (cross-version + vanilla join tunnel; 1.14.2 is Fabric only) |
| **Legacy Rift** | 1.13.2 | Supported (cross-version + vanilla join tunnel) |
| **Legacy LiteLoader** | 1.7.10 | Supported (cross-version + vanilla join tunnel) |

Each legacy jar is compiled against the base version of its family (for example 1.12.2) and its metadata declares every patch release in that series (1.3.x, 1.4.x, 1.5.x, 1.6.x, 1.7.x, 1.8.x, 1.9.x, 1.10.x, 1.11.x, 1.12.x, 1.13.x, 1.14.x, 1.15.x, 1.16.x, 1.17.x). Only the compiled base versions were tested in-game, and not all loaders: a vanilla Minecraft 1.8.9 guest (no mod) joined hosts on 1.7.10 Ornithe, 1.8.8 Ornithe, 1.8.9 Ornithe, 1.9 Ornithe, 1.9.4 Ornithe, 1.12.2 Forge and Ornithe, 1.13.2 Fabric and Ornithe, 1.14.2 Fabric, 1.14.4 Fabric, 1.15.2 Fabric, 1.16.5 Fabric and 1.17.1 Fabric and Forge through the vanilla join tunnel with ViaProxy. The 1.4.7 Ornithe build opened a LAN world with the tunnel active in an earlier test. In the 3.2.2 host-only tests (Prism Launcher clients, local Bore server, no guest join), these builds loaded, started a LAN world and created a Bore tunnel: Forge 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10 and 1.13.2; Rift 1.13.2; LiteLoader 1.7.10. A TCP connection to the tunnel port succeeded for Forge 1.3.2, 1.5.2, 1.6.4, 1.7.10 and 1.13.2, Rift 1.13.2 and LiteLoader 1.7.10 (not rechecked for Forge 1.4.7). The remaining loaders (Forge 1.8.9, 1.14.4, 1.15.2 and 1.16.5; Quilt 1.14.4, 1.15.2 and 1.16.5; Ornithe 1.3.2, 1.5.2 and 1.6.4) passed their Gradle builds but were not run in-game. No guest joined the new Forge, Rift or LiteLoader builds. Patch releases other than the compiled base version have not been run in-game. See [legacy/README.md](legacy/README.md) for the full list and known limits.

---

#### Why doesn't e4versions work for me?

Direct P2P needs a working path between host and guest; restrictive networks, CGNAT and some mobile hotspots can block it. The vanilla join tunnel works around CGNAT through Playit.gg, Bore (`bore.pub`), Pinggy or Serveo, but these are third-party services. Playit.gg needs a guest claim link first, Serveo public TCP needs a free Serveo account with an SSH key, the public Bore server can be busy or unreachable, and the free Pinggy tunnel expires after 60 minutes and reconnects with a new address. Direct router mapping needs UPnP, NAT-PMP or PCP on your router, or a manual TCP port forward. If one player hosts and it fails, try having the other player host.

---

## Building

Gradle is used to build e4versions.

### System requirements

- Java JDK 17 minimum (JDK 21 recommended for building)
- Git

### Compiling from source

```
git clone https://github.com/Nozen19/e4versions
cd e4versions/
./gradlew :fabric:assemble :forge-legacy:assemble :forge-modern:assemble :neoforge:assemble :neoforge-legacy:assemble
```

On Windows use `gradlew.bat`. This builds every modern jar without running tests:

- `fabric/build/libs/e4versions-fabric-<version>.jar` (Fabric 1.18.x - 1.21.11)
- `fabric/build/libs/e4versions-fabric-<version>-modern.jar` (Fabric 26.1+)
- `forge-legacy/build/libs/e4versions-forge-legacy-<version>.jar` (Forge 1.18.x - 1.20.4)
- `forge-modern/build/libs/e4versions-forge-modern-<version>.jar` (Forge 1.20.6+)
- `neoforge/build/libs/e4versions-neoforge-<version>.jar` (NeoForge 1.20.5 - 26.4.1)
- `neoforge-legacy/build/libs/e4versions-neoforge-legacy-<version>.jar` (NeoForge 1.20.2 - 1.20.4)

`./gradlew build` also runs the tests. The build downloads the pinned native libraries from https://github.com/Synquox/e4all-natives/releases/tag/natives-5 and verifies their SHA-256 hashes against `gradle/natives.lock`; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Legacy builds (1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.8, 1.8.9, 1.9, 1.9.4, 1.12.2, 1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1)

Each legacy family is a separate Gradle build. Run Gradle with JDK 21; it provisions the Java 8 toolchain automatically (or use JDK 8 directly):

1. `cd` into the version folder, e.g. `legacy/mc1.12`.
2. Run `./gradlew build` (or `gradlew.bat build` on Windows).

Output jars are in `legacy/<mc version>/<loader>/build/libs/` (the LiteLoader artifact is a `.litemod` file). Publishable jars have no `-all`, `-dev` or `-sources` suffix.

| Folder | Versions | Loaders built |
| :--- | :--- | :--- |
| `legacy/mc1.3` | 1.3.2 | Forge, Ornithe |
| `legacy/mc1.4.7` | 1.4.7 | Forge, Ornithe |
| `legacy/mc1.5` | 1.5.2 | Forge, Ornithe |
| `legacy/mc1.6.4` | 1.6.4 | Forge, Ornithe |
| `legacy/mc1.7.10` | 1.7.1 - 1.7.10 | Forge, LiteLoader, Ornithe |
| `legacy/mc1.8` | 1.8.9 | Ornithe, Forge |
| `legacy/mc1.8.8` | 1.8.8 | Ornithe |
| `legacy/mc1.9` | 1.9 | Ornithe |
| `legacy/mc1.9.4` | 1.9.4 | Ornithe |
| `legacy/mc1.12` | 1.12.2 | Ornithe, Forge |
| `legacy/mc1.13` | 1.13.2 | Fabric, Forge, Ornithe, Rift |
| `legacy/mc1.14` | 1.14.4 | Fabric, Forge, Quilt |
| `legacy/mc1.14.2` | 1.14.2 | Fabric |
| `legacy/mc1.15` | 1.15.2 | Fabric, Forge, Quilt |
| `legacy/mc1.16` | 1.16.5 | Fabric, Forge, Quilt |
| `legacy/mc1.17` | 1.17.1 | Fabric, Forge |

### Build automation and binary verification

GitHub Actions rebuilds every jar from this repository:

- `.github/workflows/build-modern.yml` builds the Fabric, Forge and NeoForge jars and uploads them as workflow artifacts (sources jars are not uploaded).
- `.github/workflows/build-legacy.yml` builds all legacy families (every loader) and uploads the jars as workflow artifacts.

Both workflows can be started manually from the Actions tab ("Run workflow") and also run on `v*` tags. The origins, exact versions, hashes and licenses of the bundled native libraries and third-party libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Automatic publishing to Modrinth and CurseForge

`.github/workflows/publish.yml` builds every variant and publishes it when you publish a GitHub Release, or when you run the **Publish to Modrinth and CurseForge** workflow manually from the Actions tab.

- **Modrinth:** every build is published. This includes modern Fabric, Forge and NeoForge (1.20.2 - 1.20.4 and 1.20.5 - 26.4.1), legacy Ornithe (1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.8, 1.8.9, 1.9, 1.9.4, 1.12.2, 1.13.2), legacy Forge (1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.9, 1.12.2, 1.13.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1), legacy LiteLoader (1.7.10), legacy Rift (1.13.2), and legacy Fabric and Quilt (1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1; each family publishes only the loaders it builds).
- **CurseForge:** Forge 1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.9, 1.12.2 and 1.13.2, LiteLoader 1.7.10, Rift 1.13.2, NeoForge 1.20.2 - 26.4.1, and every build for 1.14 and newer are published. This includes legacy Fabric, Forge, Rift and Quilt (1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1; each family publishes only the loaders it builds) and modern Fabric, Forge and NeoForge. Ornithe builds are not sent to CurseForge because CurseForge does not recognize Ornithe.

Each loader publishes one main jar to Modrinth and CurseForge; sources jars are built but no longer uploaded as extra release files. For 3.2.2-beta, the publish task graph was checked with a Gradle dry-run for the 1.3.2, 1.5.2 and 1.7.10 families only; no upload was made.

Add these repository secrets in GitHub under **Settings -> Secrets and variables -> Actions**:

| Secret | Where to get it |
| :--- | :--- |
| `MODRINTH_TOKEN` | A Modrinth personal access token with permission to create versions for the project: https://modrinth.com/settings/pats |
| `CURSEFORGE_TOKEN` | A CurseForge API token from the project owner account: https://authors.curseforge.com/#/settings/api-tokens |

To release an update:

1. Change `mod_version` in the root `gradle.properties` and in the `legacy/mc*/gradle.properties` files you want to publish (for example `3.0.1` or `3.0.1-beta`).
2. Update the top section of `CHANGELOG.md`. It becomes the release changelog.
3. Create and publish a GitHub Release, for example with tag `v3.0.1`. The workflow builds and uploads all variants.

The workflow supports `-beta` versions and sends them to Modrinth/CurseForge as beta releases. Published version numbers must be 32 characters or fewer because of the Modrinth limit; the build fails early if a version is longer. For modern builds, `-crossversion` is left out of the published version number, for example `3.0.0-beta-fabric-modern`.

## License

e4all is licensed under the GNU Lesser General Public License v3.0 or later (`LGPL-3.0-or-later`). See `LICENSE` for more info.

### Credits & Links

* **e4versions fork author and maintainer:** Nozen19.
* Forked from [e4all](https://github.com/Synquox/e4all) by Synquox, e4all is a fork of [e4mc](https://modrinth.com/mod/e4mc) by vgskye.
* Legacy versions are based on [e4mc-retro](https://modrinth.com/mod/e4mc-retro).
* **GitHub Repository (e4versions):** [https://github.com/Nozen19/e4versions](https://github.com/Nozen19/e4versions)
* **Upstream GitHub Repository (e4all):** [https://github.com/Synquox/e4all](https://github.com/Synquox/e4all)
* **Modrinth Page:** [https://modrinth.com/mod/e4versions](https://modrinth.com/mod/e4versions)
* **CurseForge Page:** [https://www.curseforge.com/minecraft/mc-mods/e4versions](https://www.curseforge.com/minecraft/mc-mods/e4versions)
