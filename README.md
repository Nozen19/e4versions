<div align="center">
  <h1>e4all</h1>
  <p><b>The e4mc fork that lets anyone join your LAN world from anywhere, even with offline accounts. Supports Simple Voice Chat, Android, and more!</b></p>

  <p align="center">
    <a href="https://modrinth.com/mod/e4all">
      <img src="https://img.shields.io/badge/Modrinth-Download-00AD5C?style=for-the-badge&logo=modrinth&logoColor=white" alt="Modrinth Download" />
    </a>
    <a href="https://www.curseforge.com/minecraft/mc-mods/e4all">
      <img src="https://img.shields.io/badge/CurseForge-Download-F16436?style=for-the-badge&logo=curseforge&logoColor=white" alt="CurseForge" />
    </a>
    <a href="https://github.com/Synquox/e4all">
      <img src="https://img.shields.io/badge/GitHub-Repository-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub" />
    </a>
    <a href="https://discord.gg/mUYW9Rw2ae">
      <img src="https://img.shields.io/badge/Discord-Join%20Server-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord Support" />
    </a>
  </p>
</div>

---

### Cross-version fork (this repository)

This fork adds built-in cross-version support to e4all. When the host opens a LAN world, e4all starts a local **ViaProxy** process that bundles **ViaVersion** and **ViaBackwards** (plus ViaRewind, ViaLegacy and the other ViaVersion add-ons). Incoming e4all tunnel connections are bridged through ViaProxy to the world, so guests on older or newer Minecraft versions can join through the e4all tunnel.

- **Hosts:** Install this fork on a supported host build and open a LAN world as usual. On first use, e4all downloads ViaProxy 3.5.1 from the official GitHub release (SHA-256 verified) into `config/e4all/viaproxy/`. Set `autoDownloadViaProxy = false` in the config if you want to place `ViaProxy-3.5.1.jar` there yourself.
- **Host-only relay:** e4all now also joins a public e4mc TCP relay and prints a domain such as `<name>.e4mc.link` in chat. Guests do **not** need the mod: they join that domain on port 25565 with a vanilla Minecraft client of any ViaProxy-supported version. Relay streams go through ViaProxy when cross-version translation is on, and go directly to the world when it is off. This matches the original e4all 2.0.0 host-only relay behavior. The P2P code path (`v1_...` / short code) still needs e4all on both sides.
- **Guests:** Install nothing. Use **Multiplayer -> Direct Connect** and enter the domain and port 25565. The domain is a best-effort public relay; if it is unavailable, use the P2P code path with e4all installed. Fork builds with the same support are available for Fabric/Forge/Quilt 1.14.4, 1.15.2 and 1.16.5; Ornithe 1.4.7, 1.6.4, 1.7.10 (1.7.1-1.7.10), 1.8.9 and 1.12.2; and Forge 1.12.2. Fabric and Forge below 1.12.2 were replaced by Ornithe. There is no fork build for Fabric 1.17.x, and e4mc-retro has no 1.5.x branch, so there is no 1.5.2 build.
- **Online Mode:** When the host uses Online Mode, vanilla guests cannot complete a Mojang login through the relay. Use Offline mode for vanilla guests, or use the P2P code path with an e4all client.
- **Short codes for legacy P2P guests:** Minecraft 1.12.2 limits the Direct Connect address to 128 characters, but a long `v1_...` code is longer. When cross-version translation is on, the host automatically creates a short `XXXX-XXXX` invite code. Legacy guests that use e4all should enter the short code.
- **Protocol translation errors:** e4all starts ViaProxy with `--ignore-protocol-translation-errors`. With ViaProxy 3.5.1, packets that fail translation (for example `Unknown command argument type id: 48` for 1.12.2 clients on a 1.20.2 host) are dropped instead of disconnecting the guest. In a live test, a vanilla Minecraft 1.12.2 guest joined a Fabric 1.20.2 host through the public relay domain, stayed connected, and could move in the world.
- **Config:** `crossVersionTranslation` turns the feature on or off (default on), and `viaProxyMemoryMb` sets the proxy memory limit (default 512 MB). Public relay settings are `publicRelayEnabled` (default on), `publicRelayUseBroker` (default on), `publicRelayBrokerUrl`, `publicRelayHost`, and `publicRelayPort`. Use `/e4all status` to see the translation server state.

> ViaProxy is downloaded at runtime and is not bundled inside the mod jar. ViaVersion, ViaBackwards and ViaRewind are distributed inside ViaProxy under their own licenses.
>
> **Source code and binaries:** the full source for every build (modern 1.18+ / 26.x+ and legacy 1.4.7-1.16.5) is in this repository. The native libraries are built by public GitHub Actions from [Synquox/e4all-natives](https://github.com/Synquox/e4all-natives). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for the exact origin, version, hash and license of every native and third-party binary, and use `.github/workflows/build-modern.yml` / `.github/workflows/build-legacy.yml` to rebuild the jars from source.

---

### What is e4all?
e4all is a Minecraft mod that lets you open your singleplayer LAN world to friends over the internet. No port forwarding, no router setup, and no third-party VPN apps like Hamachi or Radmin required.

It is a fork of **e4mc** with fixes and extra features: **offline account support** (Online Mode toggle), **e4all Server Settings** (optional password protection, saved short invite codes up to 30 days, and MOTD), **Simple Voice Chat (SVC)**, **Android** support, **ARM64 desktop** support, and **Krypton** compatibility (tho Krypton being installed with e4all is useless). Also, please don't misunderstand, **this mod works on Windows, Linux and Mac, it just also supports Android!**

---

### Quick Tutorial

#### As the Host:
1. Put `e4all` in your `mods` folder and launch Minecraft.
2. Load your singleplayer world.
3. Hit Esc and click Open to LAN.
4. Configure your game mode and cheats as usual.
5. If you or your friends use offline accounts, click the **Online Mode** button to switch to **False (Offline)**, or **False + UUID Fix** to resolve real Mojang UUIDs so premium players keep their inventories and progress (falls back to offline UUIDs if not found). You can also toggle it in-game via `/e4all uuidfixer` (`on` / `off` / `status` / `clear`).
6. Optionally open **e4all Server Settings** to set a password, save your short invite code (up to 30 days), or set a MOTD (icons aren't supported).
7. Click Start LAN World.
8. Copy the **Long Connection Code** (`v1_...`, works offline) or **Short Invite Code** (`XXXX-XXXX`, if configured) from chat.
9. Send the code to your friends!

#### As the Joining Friend:
1. Open Minecraft and go to Multiplayer -> **e4all Join**.
2. Paste the code and click **Join Direct P2P**.
3. Everything goes directly between host and guest (no relays).

#### Using Simple Voice Chat (SVC):
- Both the host and joining player need e4all and Simple Voice Chat installed.

---

### ALL Differences Between e4mc and e4all

| Feature | e4mc | e4all | Details |
| :--- | :---: | :---: | :--- |
| **Offline Mode** | ❌ | ✅ | e4all adds an **Online Mode** toggle right in the Open to LAN menu so offline accounts can join. |
| **UUID Fixer** | ❌ | ✅ | In **False + UUID Fix** mode, resolves real Mojang UUIDs for joining players so premium accounts keep their inventories, advancements, and stats (falls back to offline UUIDs). |
| **e4all Server Settings** | ❌ | ✅ | Optional password protection, saved short invite codes (up to 30 days), and MOTD settings (icons aren't supported). |
| **Simple Voice Chat (SVC)** | ❌ | ✅ | Voice chat works over P2P. |
| **Android** | ❌ | ✅ | Works on Android Java launchers like PojavLauncher. |
| **ARM64 Desktop** | ❌ | ✅ | ARM64 (like Snapdragon) support on Windows, Linux and macOS. |
| **Forge 1.18-26.4.1** | ❌ | ✅ | e4all supports Forge from 1.18.x up to 26.4.1; e4mc only supports Forge through 1.20.4. |
| **Legacy Versions** | ❌ | ✅ | Java 8 builds for 1.4.7, 1.6.4, 1.7.10, 1.8.9 and 1.12.2 (Ornithe, plus Forge on 1.12.2) and for 1.14.4, 1.15.2 and 1.16.5 (Fabric, Forge, Quilt). Every legacy build includes the host-only public relay and ViaProxy cross-version support. Online Mode, P2P and Simple Voice Chat are available on the 1.7.10-1.16.5 builds. |
| **Krypton Compatibility** | ❌ | ✅ | Krypton works if used with e4all, this was just an incompatibility before. |
| **Public relay (host-only)** | ✅ | ✅ in this fork | Upstream e4all has no relays, so every player needs e4all. This fork adds a host-only public e4mc relay plus ViaProxy cross-version support, so vanilla guests need no mod. Direct P2P stays relay-free. |


---

### Supported Versions & Mod Loaders

This table lists the supported builds in this fork. NeoForge is not supported. Unmodified e4all clients work as guests only on an Offline Mode host.

| Loader | Supported Minecraft Versions | Status |
| :--- | :--- | :---: |
| **Fabric** | 1.18.x - 26.4.1 | Supported |
| **Forge** | 1.18.x - 26.4.1 | Supported (26.4 needs Forge 67.0.0+, 26.4.1 needs Forge 68.0.0+) |
| **Legacy Ornithe** | 1.4.7, 1.6.4, 1.7.10, 1.8.9 and 1.12.2 | Supported (cross-version + host-only public relay; the 1.6.4 build also needs Ornithe Standard Libraries) |
| **Legacy Forge** | 1.12.2 | Supported (cross-version + host-only public relay) |
| **Legacy Fabric / Forge / Quilt** | 1.14.4, 1.15.2 and 1.16.5 | Supported (cross-version + host-only public relay; Fabric 1.15.2 and 1.16.5 live-tested with render distance 4, Fabric 1.14.4 not confirmed) |

---

#### Why doesn't e4all work for me?

e4all doesn't work for everyone. You may run into connection issues when using school Wi-Fi, restrictive networks, or mobile hotspots (although it can work on some hotspots). This is often caused by CGNAT (Carrier-Grade NAT), which can prevent two players from establishing a direct connection. These issues can be especially common for users in Russia and Israel.

Unlike e4all, e4mc uses its own servers to help establish connections, which avoids many of these problems. Unfortunately, running and maintaining servers costs money, and e4all is just a hobby project. My goal is to improve on e4mc while keeping e4all serverless, so I can't provide the same workaround. e4mc can also have regional limitations, particularly in Russia.

Sometimes, switching who hosts the world can help. If the connection doesn't work when one player hosts, try having the other player host instead. Different networks handle peer-to-peer connections differently.

One more thing: e4all may run into issues if one player uses IPv4 and the other uses IPv6. However, there are exceptions. Some network setups support both IPv4 and IPv6 (Dual Stack), or use other compatibility mechanisms that may allow the connection to work anyway. So even if you think your network might have this issue, it's always worth giving e4all a try!

Note that e4all had to undergo massive changes in 3.0.0 so it's currently in beta, because of that it could be that it's actually a bug. That's why you can always try and get support in my Discord server!

---

### Contributing
Please contribute

---

### Video Showcase
Check out the e4all showcase: https://www.youtube.com/watch?v=El76Tv5-z1I

---

## Building

Gradle is used to build e4all.

### System requirements

- Java JDK 17 minimum (JDK 21 recommended for building)
- Git

### Compiling from source

```
git clone https://github.com/Synquox/e4all
cd e4all/
./gradlew :fabric:assemble :forge-legacy:assemble :forge-modern:assemble
```

On Windows use `gradlew.bat`. This builds every modern jar without running tests:

- `fabric/build/libs/e4all-fabric-<version>.jar` (Fabric 1.18.x - 1.21.11)
- `fabric/build/libs/e4all-fabric-<version>-modern.jar` (Fabric 26.1+)
- `forge-legacy/build/libs/e4all-forge-legacy-<version>.jar` (Forge 1.18.x - 1.20.4)
- `forge-modern/build/libs/e4all-forge-modern-<version>.jar` (Forge 1.20.6+)

`./gradlew build` also runs the tests. The build downloads the pinned native libraries from https://github.com/Synquox/e4all-natives/releases/tag/natives-5 and verifies their SHA-256 hashes against `gradle/natives.lock`; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

### Legacy builds (1.4.7, 1.6.4, 1.7.10, 1.8.9, 1.12.2, 1.14.4, 1.15.2, 1.16.5)

Each legacy family is a separate Gradle build. Run Gradle with JDK 21; it provisions the Java 8 toolchain automatically (or use JDK 8 directly):

1. `cd` into the version folder, e.g. `legacy/mc1.12`.
2. Run `./gradlew build` (or `gradlew.bat build` on Windows).

Output jars are in `legacy/<mc version>/<loader>/build/libs/`. Publishable jars have no `-all`, `-dev` or `-sources` suffix.

| Folder | Versions | Loaders built |
| :--- | :--- | :--- |
| `legacy/mc1.4.7` | 1.4.7 | Ornithe |
| `legacy/mc1.6.4` | 1.6.4 | Ornithe |
| `legacy/mc1.7.10` | 1.7.1 - 1.7.10 | Ornithe |
| `legacy/mc1.8` | 1.8.9 | Ornithe |
| `legacy/mc1.12` | 1.12.2 | Ornithe, Forge |
| `legacy/mc1.14` | 1.14.4 | Fabric, Forge, Quilt |
| `legacy/mc1.15` | 1.15.2 | Fabric, Forge, Quilt |
| `legacy/mc1.16` | 1.16.5 | Fabric, Forge, Quilt |

### Build automation and binary verification

GitHub Actions rebuilds every published jar from this repository:

- `.github/workflows/build-modern.yml` builds the Fabric and Forge jars and their sources jars, and uploads them as workflow artifacts.
- `.github/workflows/build-legacy.yml` builds all eight legacy families (every loader) and uploads the jars as workflow artifacts.

Both workflows can be started manually from the Actions tab ("Run workflow") and also run on `v*` tags. The origins, exact versions, hashes and licenses of the bundled native libraries and third-party libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

e4all is licensed under the GNU Lesser General Public License v3.0 or later (`LGPL-3.0-or-later`). See `LICENSE` for more info.

### Credits & Links

* Forked from the original [e4mc](https://modrinth.com/mod/e4mc) by vgskye.
* Legacy versions are based on [e4mc-retro](https://modrinth.com/mod/e4mc-retro).
* **Discord Community & Support:** [https://discord.gg/mUYW9Rw2ae](https://discord.gg/mUYW9Rw2ae)
* **GitHub Repository:** [https://github.com/Synquox/e4all](https://github.com/Synquox/e4all)
* **Modrinth Page:** [https://modrinth.com/mod/e4all](https://modrinth.com/mod/e4all)
* **CurseForge:** [https://www.curseforge.com/minecraft/mc-mods/e4all](https://www.curseforge.com/minecraft/mc-mods/e4all)
