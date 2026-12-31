# Threat model

First version, phase 0. Mitigations are requirements for later phases unless marked as done.

## Assets

1. Stream keys, OAuth tokens and passwords (OBS, remote control, Moblink, camera Wi-Fi).
2. Live camera, microphone and location. A leak can put a streamer in physical danger.
3. Control of the stream: start, stop, scene changes, chat messages.
4. Integrity of the app, its repository and its builds.

## Who might attack

- Chat users, who can send any text, link or emote.
- People on the same network: venue Wi-Fi, a hotspot, Moblink peers.
- Whoever sends the streamer a `moblin://` link, a QR code or a settings file.
- Other apps on the phone, and someone holding the unlocked phone.
- The supply chain: dependencies, GitHub Actions, malicious pull requests.

## Threats

| # | Threat | Observed in Moblin | Our mitigation | Phase |
|---|---|---|---|---|
| T1 | A `moblin://` link redirects the stream or points remote control at an attacker | Asks for confirmation; refuses while live or recording | Same, plus list hosts and highlight remote control and password changes. Never apply silently. Done for streams: shows the host, rejects user names and non-ASCII characters in addresses, limits size and nesting, fuzzed | 1 |
| T2 | Secrets read from storage, backup or export | Settings classes hold many secrets as plain fields, such as `twitchAccessToken`, `obsWebSocketPassword` | Keystore-encrypted store (done, the whole settings file), backups and device transfer disabled (done), export without secrets by default | 1 |
| T3 | Secrets in logs or crash reports | Not audited | A `Secret` type whose `toString` is redacted; tests on log output; stream URLs always redacted. Done for RTMP and SRT URLs and for server errors | 1 |
| T4 | Malformed packets or messages crash the app or exhaust memory | Hand-written parsers for RTMP, SRT, MPEG-TS, RTSP | Length limits, no recursion without a depth cap, fuzzing of every parser in CI. Done for the SRT sender, which also ignores packets without its random socket id. Done for the RTMP client, with a cap on message size and chunk streams | 1+ |
| T5 | RTMP without TLS exposes the stream key | Allows `rtmp://` | Allow it for compatibility, with a visible warning (done); prefer `rtmps://`. SRT without a passphrase shows the same warning. With one it uses AES in counter mode, which hides the content but does not detect changed packets. The client verifies the certificate and its host name, which `SSLSocket` does not do by default | 1 |
| T6 | Offline guessing of the remote control password from a captured handshake | Unsalted `SHA256(password)` is the AES-GCM key, and the handshake is a fast hash | The protocol is fixed by compatibility: generate long random passwords and recommend `wss://` | 5 |
| T7 | Weak Moblink password | The default password is `1234` | Generate a random one; warn when a short one is entered | 5 |
| T8 | Open local servers (RTMP, SRT, remote control) reached by strangers | Listens on the local network | Off by default, authenticated, visible indicator while listening | 5-6 |
| T9 | Chat content attacks: hostile links, huge images, text-to-speech abuse | Confirms links before opening | Same, plus size limits and rate limits | 3 |
| T10 | Browser widget reads files or calls app code | Not audited | `WebView` without file access or JavaScript bridge; separate profile | 4 |
| T11 | Location shown or sent by mistake | Offers location widgets and RealtimeIRL | Off by default, precise location opt-in, privacy zones | 4, 7 |
| T12 | Camera or microphone active without the user noticing | Not applicable | Permanent notification with a stop action | 1 |
| T13 | Compromised dependency or action | Not applicable | Actions pinned by SHA, read-only token, Dependabot, CodeQL, secret scanning, Gradle checksum (configured) | 0 |
| T14 | Fake builds of the app | Not applicable | Signing key outside the repository. Done for previews: the key is only available to `main`, and the job that has it cannot publish. Later, published checksums and build provenance | Before the first release |

## Out of scope

Rooted or compromised phones, security of the streaming platforms, and denial of service by radio jamming.
