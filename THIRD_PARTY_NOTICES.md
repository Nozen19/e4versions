# Source code, build automation and third-party notices

e4all is licensed under the GNU Lesser General Public License v3.0 or later (`LGPL-3.0-or-later`). See `LICENSE`.

e4versions is a fork of [Synquox/e4all](https://github.com/Synquox/e4all) at https://github.com/Nozen19/e4versions. It removes all e4mc/e4all relay use and publishes vanilla join through a direct router TCP port mapping (UPnP/NAT-PMP/PCP), a Bore TCP tunnel (`bore.pub`), or a Pinggy TCP tunnel.

This repository contains the source code for every e4versions build:

- Modern builds (Fabric 1.18+, Fabric 26.x+, Forge Legacy 1.18-1.20.4, Forge Modern 1.20.6+, NeoForge 1.20.2 - 1.20.4 and 1.20.5+): `common/`, `fabric/`, `forge-shared/`, `forge-legacy/`, `forge-modern/`, `neoforge/`, `neoforge-legacy/`.
- Legacy builds (1.3.2, 1.4.7, 1.5.2, 1.6.4, 1.7.10, 1.8.8, 1.8.9, 1.9, 1.9.4, 1.12.2, 1.13.2, 1.14.2, 1.14.4, 1.15.2, 1.16.5, 1.17.1): `legacy/shared/` and `legacy/mc1.3/`, `legacy/mc1.4.7/`, `legacy/mc1.5/`, `legacy/mc1.6.4/`, `legacy/mc1.7.10/`, `legacy/mc1.8/`, `legacy/mc1.8.8/`, `legacy/mc1.9/`, `legacy/mc1.9.4/`, `legacy/mc1.12/`, `legacy/mc1.13/`, `legacy/mc1.14/`, `legacy/mc1.14.2/`, `legacy/mc1.15/`, `legacy/mc1.16/`, `legacy/mc1.17/`.

Legacy builds are adapted from [xhyrom/e4mc-retro](https://github.com/xhyrom/e4mc-retro) (Apache-2.0) and [e4mc](https://github.com/vgskye/e4mc-minecraft-architectury) (MIT). The license texts are included in the legacy folders: `LICENSE.e4mc` (MIT) in every legacy folder, plus `LICENSE.e4mc-retro` (Apache-2.0) in `legacy/mc1.7.10` to `legacy/mc1.16`, or `LICENSE` (Apache-2.0) in `legacy/mc1.3`, `legacy/mc1.4.7`, `legacy/mc1.5`, `legacy/mc1.6.4` and `legacy/mc1.13`.

## Build automation

Every jar published to Modrinth is built from this repository by Gradle:

- Modern builds: `.github/workflows/build-modern.yml` runs `./gradlew :fabric:assemble :forge-legacy:assemble :forge-modern:assemble :neoforge:assemble :neoforge-legacy:assemble` and uploads the built jars (without sources jars).
- Legacy builds: `.github/workflows/build-legacy.yml` runs `./gradlew build` in each `legacy/mc*` folder.

Both workflows run on GitHub Actions and upload the built jars as workflow artifacts. The local build commands are in the "Building" section of `README.md`.

## Native libraries

### Bundled iroh native library (modern builds)

Modern builds (Fabric and Forge) bundle the pinned `e4all-native-5` JNI libraries as `assets/e4all/natives/<platform>/e4all-native-5-<platform>.<ext>` for Windows x64/ARM64, Linux x64/ARM64, macOS x64/ARM64 and Android ARM64.

- Source code and build automation: https://github.com/Synquox/e4all-natives (MIT), tag [`natives-5`](https://github.com/Synquox/e4all-natives/tree/natives-5), commit `010fa1ee238d5a0af0ac0749a78535c2abf42278`.
- Native Rust source: https://github.com/Synquox/iroh-java (MIT, fork of [vgskye/iroh-java](https://github.com/vgskye/iroh-java)), branch `meower`, commit `45ab4c3f9b856dda2d1a656d7ef4291ec80e3760`. This commit is pinned in the natives-5 workflow.
- Workflow: [`build-desktop-natives.yml`](https://github.com/Synquox/e4all-natives/blob/natives-5/.github/workflows/build-desktop-natives.yml) builds the JNI libraries on GitHub Actions with Rust 1.98.0, release LTO and stripped symbols, then publishes them in the [natives-5 release](https://github.com/Synquox/e4all-natives/releases/tag/natives-5).
- Staging in this repository: `gradle/natives.gradle` downloads the release files and verifies each SHA-256 hash against `gradle/natives.lock` (the source of truth for the hashes) before packaging them. The current pinned hashes are:
  - `windows-x64`: `c48e3e3eedc526e3bc846d3aa119addf8ffe3057f3848ce7a7195a9303ff0c2c`
  - `windows-aarch64`: `fc4b1222f0dae3d0862a239d4108877fe256bb65fadae3e6327018bf8e19c00d`
  - `linux-x64`: `9d78e078d0839f51b8b1eb4a449180d1b23dc28382400dfac2caaa7ddba5a13e`
  - `linux-aarch64`: `4a732af2ca25fe7a926b8db53c10d10bef737883b1341b5ffec3aae42ecaea6d`
  - `macos-x64`: `3583eb7f9aabeea392dade8c32af2e2c455b261920b9adc8bada46749f5024ac`
  - `macos-aarch64`: `b9368245bbe4db4c7967f98b13f1298c21c66c37edcf3d24ae6db46123f6a9bb`
  - `android-arm64-v8a`: `21af15333d0702b7ba4b2e190c36e4906ca0a26e73cc9212b4c8cb867158671d`
- Runtime loading: `common/src/main/java/link/e4all/natives/BundledNatives.java` extracts the matching library from the jar and verifies it against the bundled manifest.

### Legacy runtime native libraries (downloaded on first use)

Legacy builds do not bundle the iroh native libraries. At runtime, `legacy/shared/src/main/java/link/e4all/natives/NativeDownloader.java` downloads the pinned `e4all-native-2-<platform>` libraries (and `e4all-quiche-2-windows-aarch64.dll` on Windows ARM64) from the [natives-2 release](https://github.com/Synquox/e4all-natives/releases/tag/natives-2), verifies them against the SHA-256 hashes in `legacy/shared/src/main/resources/e4all-native-hashes.properties`, and caches them in `config/e4all/natives/`.

- Source code and build automation: https://github.com/Synquox/e4all-natives (MIT), tag [`natives-2`](https://github.com/Synquox/e4all-natives/tree/natives-2), commit `9db828e06168d99d6eb8324a7324c34193f97f64`.
- The natives-2 workflow builds `e4all-native-2-*` from [vgskye/iroh-java](https://github.com/vgskye/iroh-java) and `e4all-quiche-2-windows-aarch64.dll` from [vgskye/netty-incubator-codec-quic](https://github.com/vgskye/netty-incubator-codec-quic) commit `adb76feb04d014ad5fd00e5727b78ac5ada9e1fb`.
- Legacy config also names `nativeVersion=1` / the [natives-1 release](https://github.com/Synquox/e4all-natives/releases/tag/natives-1) as a fallback. The desktop builds use `desktopNativeVersion=2`, so they download from `natives-2`.

### Bundled Netty QUIC native libraries (legacy builds)

Legacy loader jars bundle QUIC and Netty native libraries, relocated under `META-INF/native/` and `dev/xhyrom/e4mc/shadow/`:

- `io.netty:netty-all:4.1.122.Final` - Netty, Apache-2.0, https://github.com/netty/netty (tag `netty-4.1.122.Final`).
- `io.netty.incubator:netty-incubator-codec-native-quic:0.0.73.Final` with classifiers `linux-x86_64`, `linux-aarch_64`, `osx-x86_64`, `osx-aarch_64` and `windows-x86_64` - https://github.com/netty/netty-incubator-codec-quic, Apache-2.0. The native libraries contain BoringSSL and quiche; their license texts are bundled in the jars at `META-INF/license/` (`LICENSE.boringssl.txt`, `LICENSE.quiche.txt`).

The dependency versions are in `legacy/mc*/neth/build.gradle.kts`.

## Bundled Java libraries

| Component | Version | Found in | Source | License |
| :--- | :--- | :--- | :--- | :--- |
| `link.e4mc:iroh-java` (Java bindings) | 0.1.2 | Modern builds (shaded) | https://github.com/Synquox/iroh-java (branch `meower`, fork of vgskye/iroh-java) | MIT |
| `io.netty.incubator:netty-incubator-codec-classes-quic` | 0.0.74.Final.e4mc.1 | Modern builds (`io/netty/incubator/codec/quic`) | https://github.com/vgskye/netty-incubator-codec-quic, commit `adb76feb04d014ad5fd00e5727b78ac5ada9e1fb` (Apache-2.0) | Apache-2.0 |
| `folk.sisby:kaleido-config` | 0.3.3+1.3.2 (modern, nested jar); 0.3.1+1.3.1 (legacy, shaded) | Modern and legacy builds | https://github.com/sleepingdragoninn/kaleido-config | LGPL-3.0 |
| MixinExtras (`io.github.llamalad7:mixinextras-forge`) | 0.5.4 | Forge builds (nested jar `META-INF/jars/mixinextras-forge-0.5.4.jar`) | https://github.com/LlamaLad7/MixinExtras | MIT |
| Sponge Mixin (`org.spongepowered:mixin`) | 0.7.11-SNAPSHOT | Legacy 1.12.2, 1.7.10 LiteLoader, 1.6.4, 1.5.2, 1.4.7 and 1.3.2 Forge builds (shaded) | https://github.com/SpongePowered/Mixin | MIT |
| tinylog (`org.tinylog:tinylog-api`, `tinylog-impl`) | 2.7.0 | Legacy builds (shaded) | https://github.com/tinylog-org/tinylog | Apache-2.0 |
| `dev.dirs:directories` (directories-jvm) | 26 | Modern and legacy builds (relocated) | https://github.com/dirs-dev/directories-jvm | MPL-2.0 |
| `com.google.code.gson:gson` | 2.2.4 | Legacy 1.3.2, 1.4.7, 1.5.2 and 1.6.4 builds (shaded `com/google/gson`) | https://github.com/google/gson | Apache-2.0 |
| `org.apache.logging.log4j:log4j-core` and `log4j-api` | 2.3.2 | Legacy 1.6.4, 1.5.2, 1.4.7 and 1.3.2 Forge builds (shaded) | https://logging.apache.org/log4j/2.x/ | Apache-2.0 |
| NightConfig (repackaged inside kaleido-config as `nightconfig`) | bundled with kaleido-config 0.3.3+1.3.2 (modern) and 0.3.1+1.3.1 (legacy) | Modern and legacy builds (shaded) | https://github.com/TheElectronWill/night-config | LGPL-3.0 |

Fabric API, Simple Voice Chat API and Minecraft itself are compile-time or runtime dependencies and are not bundled in the e4all jars.

## External services used at runtime (not bundled)

- **Playit.gg** (`api.playit.gg`, `playit.gg/claim/...`) - optional first-choice TCP tunnel for vanilla clients. Select Tunnel Mode: Playit.gg and open the printed claim link to link a guest account (continue as a guest). e4versions uses the Playit.gg agent API and runs the official `playitd` agent with your agent key. Playit.gg is a third-party service with its own terms (https://playit.gg). The guest claim link requires a browser and was not completed automatically during the release tests.
- **Bore** (`bore.pub`, port 7835) - optional TCP tunnel for vanilla clients after Playit.gg. e4versions uses the Bore TCP protocol directly with no bundled Bore binary and no account. Modern builds can use a self-hosted server through `boreServer` and `borePort`. Bore is open source (https://github.com/ekzhang/bore, MIT); `bore.pub` is a free public server and its availability is not guaranteed.
- **Pinggy** (`free.pinggy.io`) - optional TCP tunnel for vanilla clients after Bore. e4versions starts the system OpenSSH `ssh` client with a remote port forward to Pinggy; no Pinggy binary or account is bundled, and no e4mc/e4all relay is used. The free tunnel expires after 60 minutes and e4versions reconnects automatically. Pinggy is a third-party service with its own terms (https://pinggy.io).
- **Serveo** (`serveo.net`, port 22) - optional TCP tunnel for vanilla clients after Pinggy. e4versions starts the system OpenSSH `ssh` client with a remote port forward to Serveo; no Serveo binary or account is bundled. Serveo public TCP requires a free Serveo account with your SSH public key added in the Serveo console (anonymous access is limited to HTTP tunnels). Serveo is a third-party service with its own terms (https://serveo.net).
- **Public e4all workers** (`e4all-invite-code-worker.e4all.workers.dev` and `e4all-signaling-v2.e4all.workers.dev`) - Cloudflare Workers for short invite codes and P2P signaling between e4versions and e4all users. They are used by default (except on the 1.3.2, 1.4.7, 1.5.2 and 1.6.4 builds, which have no P2P session) and never carry game traffic. Configurable or disableable through `inviteCodeServiceUrl` and `signalingServiceUrl`.

## Downloaded at runtime (not bundled)

- **ViaProxy 3.5.1** - downloaded on first use from https://github.com/ViaVersion/ViaProxy/releases/tag/v3.5.1 (GPL-3.0). The SHA-256 hash `d2e5a69bea90e3b5d9e1c8be182070f9af22b008d1ba2ddae998bd3961be660c` is pinned in `common/src/main/java/link/e4all/translate/ViaProxyProvisioner.java` and `legacy/shared/src/main/java/link/e4all/translate/ViaProxyProvisioner.java`. ViaProxy includes ViaVersion, ViaBackwards, ViaRewind, ViaLegacy, ViaBedrock, ViaAprilFools and other add-ons under their own licenses (https://github.com/ViaVersion).
- **Playit.gg `playitd` agent 2.1.1** - downloaded on first Playit.gg use from https://github.com/playit-cloud/playit-agent/releases/tag/v2.1.1. e4versions pins these SHA-256 hashes in `common/.../VanillaTunnel.java` and `legacy/shared/.../VanillaTunnel.java`: Windows x86_64 `386ac5b8a10d21fa249f7a5698b14a1770266ef820eed7d84f687f1ea7324ed3`, Windows x86 `aff80f94eade9d469a6054a797e96c438a4a211ed3b22f481cf4c30adca3be55`, Linux amd64 `b7ec3d5894257881b47b0955f67c5e23961338c934e5fdbbabfe44ad9330eb09`, Linux aarch64 `99e3ad83e8c84976be530cd16f08edf952319cb4f3a3e84d2a2117e689c6373f`, Linux armv7 `0ecfa2fb75d829ee25a1f75a488fd45bb1d4828cd7b3a99092ea1257235be843`, Linux i686 `78dd23b3b40c1367d92768a477b7a6c4f4c1bfd79bf02a7bbd009094e9ad6c7e`, macOS archive `14191c18c754abd67c5ab3cfa25215f8a1c0d847c9e6cfdb6ff65cc97d557e01` and extracted `playitd` `7ce0131713d8574be2d1ccab158db39993cae4b44807d1e105fe21243cbfae04`. The Playit.gg agent is licensed under its own repository license; see https://github.com/playit-cloud/playit-agent.
- **Geyser Standalone 2.13.0 build 1359** - downloaded on first Geyser use on Fabric 1.20.5+ and NeoForge 1.20.5+ from https://download.geysermc.org/v2/projects/geyser/versions/2.13.0/builds/1359/downloads/standalone. The SHA-256 hash `507d90811ba94cdea772153e7c107129721d535f45b850af2f23ae68607ac6ff` is pinned in `common/src/main/java/link/e4all/translate/GeyserManager.java`. GeyserMC Geyser is MIT-licensed; see https://github.com/GeyserMC/Geyser.
 SHA-256 hashes for every platform are pinned in `legacy/mc1.4.7/cloudflared/.../CloudflaredWrapper.java` and `legacy/mc1.6.4/cloudflared/.../CloudflaredWrapper.java`.

## Build-only tools

Gradle, Fabric Loom, Architectury Loom, Shadow, Ornithe/Ploceus, Legacy Loom, Forge/NeoForm and the Minecraft mappings are build-time tools only. They are not redistributed in the e4all jars.
