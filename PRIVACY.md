# Privacy policy

Last updated: December 27, 2026

This covers the e4versions Minecraft mod (a fork of e4all) and `e4all-natives`, the bundled native library that handles direct peer-to-peer connections via `iroh`.

e4versions does not collect telemetry, analytics, crash reports, or advertising data. Modern builds send Minecraft gameplay traffic and optional Simple Voice Chat audio directly between the host and joining players. No e4mc/e4all relay servers are used. Native libraries are bundled inside the mod jar, checked against a SHA-256 manifest, and extracted locally instead of being downloaded at runtime.

## What gets shared when you host or join

To connect players directly, the mod and native library have to exchange IP addresses (LAN, IPv6, and/or public IPv4), UDP ports, and connection tickets or candidates. Those details are shared with the peers you connect to, or packed into a long connection code (`v1_...`) that you choose to give out.

To figure out your public address behind NAT, e4versions sends standard STUN binding requests. By default it uses Google (`stun.l.google.com:19302`) and Cloudflare (`stun.cloudflare.com:3478`), which see your public IP and source port under their own privacy policies. You can change or clear `stunServers` in the config if you prefer.

If direct P2P port mapping is enabled, e4versions also talks to your router using UPnP, NAT-PMP, or PCP. That traffic stays on your local network.

## Vanilla join tunnel

To let vanilla Minecraft clients join without a mod, e4versions publishes a local TCP port:

- **Direct router port mapping:** e4versions asks your router (UPnP IGD, NAT-PMP or PCP) to map a TCP port, and prints your public IPv4 address and port in chat. Traffic goes directly to your machine; no third-party service is involved. The mapping is removed when hosting stops, with a 24-hour lease.
- **Bore tunnel:** If no direct mapping works (for example behind CGNAT), e4versions opens a Bore TCP tunnel through `bore.pub` (port 7835). Guest connections then pass through that Bore server under the server operator's terms. No Bore binary is bundled. Modern builds let you change the server with `boreServer` and `borePort` in the config, including to a self-hosted Bore server; legacy builds use `bore.pub:7835`.
- **Pinggy fallback:** If Bore fails too, e4versions runs the system OpenSSH `ssh` client to open a reverse TCP tunnel through Pinggy (`free.pinggy.io`). Guest connections then pass through Pinggy's servers under Pinggy's terms (https://pinggy.io). No Pinggy binary is bundled. The free tunnel expires after 60 minutes and e4versions reconnects with a new address.

You can disable or choose these modes with `vanillaJoinEnabled` and `vanillaTunnelMode` (`auto`, `direct`, `bore`, `pinggy`, `off`).

## P2P invite-code and signaling workers (enabled by default for e4all compatibility)

To let e4versions users and e4all users join each other's worlds with short invite codes (`XXXX-XXXX`) and P2P signaling, e4versions uses the public e4all Cloudflare Workers by default: `https://e4all-invite-code-worker.e4all.workers.dev` and `https://e4all-signaling-v2.e4all.workers.dev`. Game traffic never goes through these workers; game connections stay peer-to-peer. Long connection codes (`v1_...`) work without any backend, and the legacy 1.4.7 and 1.6.4 builds have no P2P sessions and do not contact these workers.

If you configure your own worker URLs, the invite-code worker is used only when you create or resolve short invite codes (`XXXX-XXXX`). It temporarily stores the invite code, connection code or candidates, optional server metadata, a delete token, and an expiry time. Your own signaling worker handles temporary session IDs, peer IDs, and connection candidates while peers set up a direct connection. Set `inviteCodeServiceUrl` or `signalingServiceUrl` to empty to disable that backend.

## Optional UUID fixer

In offline mode, if the UUID fixer is turned on, e4versions queries Mojang's official API to look up real UUIDs for player usernames and caches the results locally for a while.

## Local files

Everything e4versions stores locally lives in your Minecraft instance config folder:

- mod configuration
- extracted native binaries under `config/e4all/natives/<version>/<platform>/`
- optional saved invite codes, host settings (like MOTD or password profiles), and the UUID cache
- ViaProxy jar and runtime files under `config/e4all/viaproxy/`

You can delete any of that at any time by removing `config/e4all` and the mod config files.

## Third-party policies

- Bore (optional vanilla join tunnel, public server `bore.pub`): https://github.com/ekzhang/bore
- Pinggy (optional vanilla join tunnel fallback): https://pinggy.io
- Cloudflare (default STUN; public e4all invite-code/signaling workers; optional self-hosted workers): https://www.cloudflare.com/privacypolicy/
- Google (default STUN): https://policies.google.com/privacy
- Microsoft / Mojang (optional UUID lookups): https://privacy.microsoft.com/

## Code signing

Windows DLLs in `e4all-natives` are built from public source code on GitHub Actions and may be Authenticode-signed (for example through SignPath Foundation) so Windows Smart App Control can verify who built them.

## Turning things off

In the e4versions config you can:

- disable hosting with `hostEnabled` or `dialtoneHostEnabled`
- turn off the vanilla join tunnel with `vanillaJoinEnabled=false` (or `vanillaTunnelMode="off"`)
- set `inviteCodeServiceUrl` and `signalingServiceUrl` to empty to disable backend code/signaling workers
- clear `stunServers` to disable STUN requests
- turn off `enablePcp`, `enableNatPmp`, and `enableUpnp` to skip local router port mapping
- turn off `uuidFixer` to stop Mojang UUID lookups in offline mode

## Contact and updates

Updates to this policy are posted in the repositories. If you have questions or spot something wrong, open an issue on GitHub:

- https://github.com/Nozen19/e4versions
- https://github.com/Synquox/e4all-natives
