# In-Staff (Minecraft 1.21.1 / NeoForge)

**In-Staff** is a production-ready, dual-sided administration, moderation, telemetry, and security suite built natively for **Minecraft 1.21.1** on **NeoForge** (21.1.250+).

Designed specifically for modded servers where both the server and players run NeoForge, In-Staff gives server administrators and staff teams full authoritative control without relying on external Bukkit/Spigot/Paper hybrid bridges.

> **Important Dual-Sided Requirement**: Both the server and all connecting clients must have In-Staff installed. Vanilla clients will be rejected during the NeoForge network handshake. Client integrity and anti-cheat modules run active verification against unauthorized mods and resource packs.

---

## Key Highlights & Architectural Invariants

- **Dual-Sided Client Integrity**: Enforces a cryptographic handshake during login (`IntegrityRequestPayload` / `IntegrityResponsePayload`). Scans client-side `mods/` directory with SHA-256 hashes, detects blacklisted mod IDs (`xray`, `baritone`, `freecam`), and verifies required mod configurations.
- **Offline Server (`online-mode=false`) Compatibility**:
  - Deterministic UUID resolution via `UUIDUtil.createOfflinePlayerUUID(username)`.
  - Zero external Mojang HTTP API calls (`api.mojang.com`), preventing identity collisions and rate limiting.
  - Mitigates offline ban evasion by binding server-scoped client installation tokens (`instaff/client_tokens.json`) and IP addresses to punishment records.
- **Atomic File Persistence**: All data is written with temporary `.tmp` file swaps (`Files.move(REPLACE_EXISTING, ATOMIC_MOVE)`), preventing corrupt or half-written JSON files during abrupt shutdowns.
- **Zero Server Crash Policy (Chunk Quarantine)**: Isolates and logs corrupted ticking entities and block entities directly into `instaff/quarantine.log` instead of crashing the server.
- **Bidirectional Live & Offline Inspection**: Inspect player inventories (41 slots) and Ender Chests (27 slots) in real-time or modify offline playerdata (`world/playerdata/<UUID>.dat`) directly with atomic safety, plus optional Curios accessory inspection (`/iscurios`: live View + Remove & offline Read-Only when Curios is installed).
- **Native Bilingual Localization**: Built-in support for English (`en_us`) and Brazilian Portuguese (`pt_br`).

---

## Commands Reference

All administrative commands require **OP level 2** permissions, except `/playtime` without arguments which is accessible to all players.

### Summary Table

| Command | Arguments | Permission | Description |
| :--- | :--- | :--- | :--- |
| `/staff` (or `/instaff`) | None | OP Level 2 | Displays an overview and help guide for all staff commands. |
| `/isban` | `<player> [reason]` | OP Level 2 | Permanently bans a player (online or offline), kicks target, and logs to audit history. |
| `/istempban` | `<player> <duration> [reason]` | OP Level 2 | Temporarily bans a player for a specific duration. |
| `/isunban` | `<player>` | OP Level 2 | Revokes an active ban and updates audit records. |
| `/mute` | `<player> [reason]` | OP Level 2 | Permanently mutes a player's server chat messages. |
| `/tempmute` | `<player> <duration> [reason]` | OP Level 2 | Temporarily mutes a player's server chat messages. |
| `/unmute` | `<player>` | OP Level 2 | Revokes an active mute on a player. |
| `/kick` | `<player> [reason]` | OP Level 2 | Disconnects an online player from the server with audit logging. |
| `/freeze` | `<player>` | OP Level 2 | Toggles freeze state (clamps movement, blocks placement/interaction). |
| `/maintenance` | `on` \| `off` \| `status` | OP Level 2 | Toggles server maintenance mode and displays active status. |
| `/maintenance bypass` | `add <player>` \| `remove <player>` | OP Level 2 | Manages player exemptions from maintenance kick checks. |
| `/swhitelist` | `on` \| `off` \| `list` \| `reload` | OP Level 2 | Manages the standalone Smart Whitelist. |
| `/swhitelist` | `add <player>` \| `remove <player>` | OP Level 2 | Adds or removes players from the Smart Whitelist. |
| `/isinvsee` | `<player>` | OP Level 2 | Opens full 41-slot inventory (armor, offhand, main, hotbar) for online/offline players. |
| `/isendersee` | `<player>` | OP Level 2 | Opens 27-slot Ender Chest container for online or offline players. |
| `/iscurios` | `<player>` | OP Level 2 | Opens dynamic 1–6 row Curios inspection GUI (online View + Remove, offline Read-Only; requires optional Curios mod). |
| `/banitem add` | `<item> [mode]` | OP Level 2 | Restricts an item with a specific restriction mode (`TOTAL`, `NO_USE`, `NO_PLACE`). |
| `/banitem remove` | `<item>` | OP Level 2 | Removes restrictions from an item. |
| `/banitem list` | None | OP Level 2 | Lists all currently restricted items and their respective modes. |
| `/banitem check` | `[item]` | OP Level 2 | Checks restriction mode of held item or specified item identifier. |
| `/history` (or `/checkpunish`) | `<player>` | OP Level 2 | Displays complete punishment history audit trail for target player. |
| `/playtime` | None | Everyone | Shows the sender's total accumulated server playtime. |
| `/playtime` | `<player>` | OP Level 2 | Shows accumulated playtime and current online status of target player. |
| `/seen` | `<player>` | OP Level 2 | Shows telemetry info: status, last seen date/time, first join, and total playtime. |
| `/isdevice bind` | `<player> [token]` | Console Only | Binds a staff member's account to an authorized client installation token (auto-lookup if omitted). |
| `/isdevice unbind` | `<player>` | Console Only | Removes an existing device binding for a staff account. |
| `/isdevice info` | `<player>` | OP Level 2 | Displays device binding info (truncated token, bound date, last seen). |
| `/isdevice list` | None | OP Level 2 | Lists all currently bound staff accounts and their last seen telemetry. |

---

## Detailed Command Usage

### Moderation & Sanctions

#### 1. Ban & Temporary Ban (`/isban`, `/istempban`)
```text
/isban <player> [reason...]
/istempban <player> <duration> [reason...]
/isunban <player>
```
- **Duration syntax**: Supports composite strings such as `30m`, `2h`, `1d12h`, `7d`, `1w`, `1mo`, `1y`.
- **Offline support**: Works seamlessly on offline players by resolving local deterministic UUIDs.
- **Offline Ban Evasion**: Records player IP and server-scoped client installation token (`instaff/client_tokens.json`) to prevent players from bypassing bans by simply changing their nickname in offline launchers.
- **Broadcast**: Automatically broadcasts disciplinary actions to online players when `broadcastPunishments = true`.

#### 2. Chat Mute & Temporary Mute
```text
/mute <player> [reason...]
/tempmute <player> <duration> [reason...]
/unmute <player>
```
- Intercepts incoming `ServerChatEvent`. When a muted player attempts to send chat messages, the message is cancelled, and the player is reminded of their remaining mute duration and reason.

#### 3. Kick & Freeze
```text
/kick <player> [reason...]
/freeze <player>
```
- `/kick` immediately disconnects the player and logs the disciplinary event into the persistent audit trail.
- `/freeze` clamps player coordinates, zeroes delta movement, cancels block breaking, block placing, item clicking, and entity interactions. A reminder notification is displayed every 5 seconds.

---

### Access Control

#### 1. Maintenance Mode
```text
/maintenance on
/maintenance off
/maintenance status
/maintenance bypass add <player>
/maintenance bypass remove <player>
```
- When active, unauthorized players attempting to connect are disconnected with a customizable localized kick message (`instaff.maintenance.kick_message`).
- Staff members (OP level 2+) and players added to `/maintenance bypass add` can connect freely.
- Displays a custom MOTD in the multiplayer server list.

#### 2. Smart Whitelist
```text
/swhitelist on
/swhitelist off
/swhitelist add <player>
/swhitelist remove <player>
/swhitelist list
/swhitelist reload
```
- Operates independently from the vanilla whitelist system.
- Supports on-the-fly disk reloads and deterministic UUID storage in `instaff/whitelist.json`.

#### 3. Staff Device Lock (`/isdevice`)
```text
# Console only:
/isdevice bind <player> [token]
/isdevice unbind <player>

# OP level 2+:
/isdevice info <player>
/isdevice list
```
- Hardens OP-level accounts against nickname impersonation and credential theft on offline servers (`online-mode=false`).
- **OP Auto-Bind (TOFU & `/op`)**: When `deviceLockEnabled = true`, unbound OP accounts are automatically bound on their first verified handshake (TOFU), or immediately upon `/op <player>` if a recorded token already exists in `instaff/client_tokens.json`.
- **Console-Gated Manual Binding & Recovery**: Only the server console can run `/isdevice bind <player> [token]` (omitting `[token]` looks up the player's latest recorded token) or `/isdevice unbind <player>`. If staff change PCs, run `/isunban <player>` and `/isdevice unbind <player>` from console so the next login auto-binds the new token.
- **Pre-Verification Command Quarantine**: When enabled (`deviceLockEnabled = true`), bound staff accounts have their commands quarantined upon join until the client installation token is verified via the Play-phase integrity handshake.
- **Automatic Ban on Impersonation**: Attempted logins presenting mismatched tokens are auto-banned permanently and online staff receive immediate broadcast alerts.

---

### Inspection Engine

#### 1. Inventory Inspection (`/isinvsee`)
```text
/isinvsee <player>
```
- Opens an administrative container displaying:
  - **Armor Slots**: Head, Chestplate, Leggings, Boots.
  - **Offhand Slot**: Dedicated offhand weapon/shield slot.
  - **Main Inventory & Hotbar**: All 36 standard inventory slots.
  - **Staff Inventory**: Bottom area allows seamless bidirectional shift-clicking and item transfers.
- **Online Players**: Bidirectional real-time synchronization directly with the player's active inventory.
- **Offline Players**: Reads and writes `world/playerdata/<UUID>.dat` NBT atomically with `.tmp` swaps upon container closure. Self-inspection is blocked.

#### 2. Ender Chest Inspection (`/isendersee`)
```text
/isendersee <player>
```
- Opens a 27-slot Ender Chest interface with live bidirectional synchronization (for online players) or atomic NBT persistence (for offline players).

#### 3. Curios Accessory Inspection (`/iscurios`)
```text
/iscurios <player>
```
- **Optional Soft Dependency**: Works seamlessly when **Curios API (`9.0.0+`)** is installed; if Curios is absent, In-Staff runs normally and returns a localized message (`instaff.command.curios.not_installed`) without crashing. Self-inspection is blocked.
- **Online Players (View + Remove)**: Opens a dynamic 1–6 row GUI showing up to 54 functional Curios slots sorted by slot identifier, with hover tooltips displaying each slot's type. Staff can drag or Shift-click items out to confiscate them immediately (insertion into target Curio slots is blocked by default), and the menu closes automatically if the target disconnects.
- **Offline Players (Read-Only)**: Parses `world/playerdata/<UUID>.dat` directly in read-only mode (displays offline title and read-only tooltip hint). Taking, inserting, dragging, or Shift-clicking items is blocked and `<UUID>.dat` is never modified on disk.

---

### Protection & Restricted Items (`/banitem`)

```text
/banitem add <item_id> [mode]
/banitem remove <item_id>
/banitem list
/banitem check [item_id]
```

#### Restriction Modes:
- `TOTAL` (or `ALL`): Complete restriction. Item cannot be held in inventory, used, placed, or picked up. If detected in inventory, it is confiscated and removed automatically.
- `NO_USE` (or `INTERACT`): Prevents right-clicking, consuming, or activating the item.
- `NO_PLACE`: Prevents placing the item as a block in the world.

*Staff bypass*: Players with OP level 2 bypass ban-item restrictions.

---

### Telemetry & Auditing

#### 1. Playtime & Last Seen
```text
/playtime
/playtime <player>
/seen <player>
```
- Accurately measures monotonic session durations via `net.minecraft.Util.getMillis()` and persists accumulated totals to `instaff/playtime.json`.
- `/seen` displays whether the player is currently online, their last disconnect timestamp, their first recorded join timestamp, and total lifetime playtime.

#### 2. History Audit Trail
```text
/history <player>
/checkpunish <player>
```
- Displays all historical sanctions (Bans, TempBans, Mutes, TempMutes, Kicks, Freezes) targeting the player with timestamp, staff issuer, reason, and status:
  - `[ACTIVE]` (Ongoing punishment)
  - `[EXPIRED]` (Elapsed temporary punishment)
  - `[REVOKED]` (Forgiven/unbanned/unmuted by staff)

---

## Configuration (`config/instaff-server.toml`)

The server configuration file is located at `world/serverconfig/instaff-server.toml` (or `defaultconfigs/instaff-server.toml`):

```toml
[moderation]
    # Broadcast punishments (bans, mutes, kicks) to all players
    broadcastPunishments = true
    # Offline ban evasion mode: STRICT, IP_ONLY, TOKEN_ONLY, OFF
    banEvasionMode = "STRICT"
    # Default duration when omitted in mutes
    defaultMuteDuration = "1h"
    # Maximum allowed temporary ban duration in days
    maxTempBanDays = 365

[maintenance]
    # Enable maintenance mode
    enabled = false
    # Server list MOTD during maintenance
    motd = "§cServer under Maintenance §8- §eStaff Only"
    # Kick message translation key or raw text
    kickMessage = "instaff.maintenance.kick_message"

[protection]
    # Isolate corrupted ticking entities/tiles instead of crashing server
    quarantineCorruptedEntities = true
    # Log quarantine events to instaff/quarantine.log
    logQuarantineEvents = true

[integrity]
    # Enable client mod/hash integrity verification handshake
    enabled = true
    # Timeout in seconds before kicking unresponsive clients
    timeoutSeconds = 60
    # Mod IDs required on connecting clients
    requiredMods = []
    # Blacklisted SHA-256 hashes of forbidden jars
    blacklistedHashes = []
    # Blacklisted mod IDs (e.g. cheat mods)
    blacklistedModIds = ["xray", "freecam", "baritone"]

[security]
    # Bind OP level 2+ accounts to a specific client installation token
    deviceLockEnabled = false
```

Client preferences are stored in `config/instaff-client.toml` (`[privacy] multiplayerNoticeAccepted = false`), tracking whether the player has acknowledged the one-time Multiplayer data notice.

---

## Data Storage (`instaff/`)

All persistent data is stored in JSON format inside the server root's `instaff/` directory:

- `instaff/punishments_history.json` - Complete audit trail of all issued sanctions and revocations.
- `instaff/client_tokens.json` - Persistent 10-character `serverKey` and per-player client token records.
- `instaff/device_locks.json` - Staff account-to-client-token security bindings.
- `instaff/maintenance.json` - Maintenance status and staff bypass UUID list.
- `instaff/whitelist.json` - Smart Whitelist configuration and whitelisted UUID/name pairs.
- `instaff/banned_items.json` - Restricted item IDs and their active restriction modes.
- `instaff/playtime.json` - Lifetime playtime and connection telemetry for all players.
- `instaff/quarantine.log` - Audit log recording isolated corrupt entities and block entities.

---

## Data Collection & Privacy

In-Staff is self-hosted, decentralized software: it does not send any data to the 
mod's developer, to any third party, or to any external service. All data described 
below is collected, stored, and controlled entirely by the individual server owner 
and their hosting provider — not by the mod's author.

On the first attempt to enter Multiplayer, In-Staff displays a one-time notice (`Yes, Continue` / `No, Back to Menu`, saved in `config/instaff-client.toml`) informing the player of the data sent strictly to the connected server:

- **Mod integrity**: loaded mod IDs and SHA-256 hashes of `.jar` files in your `mods/` 
  folder (not the files themselves), compared against server-defined whitelists/blacklists.
- **Hybrid client token**: an anonymous UUID-formatted identifier used to deter offline 
  ban evasion and protect staff accounts. Derived in memory on the client by hashing 
  the server's random 10-character `serverKey` together with native JVM/Minecraft signals 
  using SHA-256. No external OS commands or `/etc/machine-id` reads are performed, no local 
  token file is written on the client, raw signals never leave memory or get logged, and 
  different servers receive different tokens.
- **IP address**: standard for any Minecraft server connection, additionally logged 
  alongside punishment records to deter ban evasion.

**Who controls this data**: Once collected, this data is stored in plain JSON files 
(`instaff/` folder) on the server you connect to. The server owner and their hosting 
provider control how long it is retained (typically for as long as the server operates) 
and who can access it — in-game, this data is visible only to staff with OP level 2+ 
via commands like `/history` and `/seen`. If you have questions about data retention 
or deletion, contact the specific server's staff/owner, not the mod's developer.

---

## Installation & Requirements

- **Java**: JDK 21
- **NeoForge**: `21.1.250` or higher
- **Minecraft**: `1.21.1`
- **Optional Compatibility**: Curios API (`9.0.0+`) for `/iscurios` accessory inspection (not required to run In-Staff).

### Server Installation
1. Place `instaff-<version>.jar` into your server's `mods/` folder.
2. Start the server once to generate initial configuration files.

### Client Installation
1. Place `instaff-<version>.jar` into your client launcher's `mods/` folder.
2. Launch Minecraft using the NeoForge 1.21.1 profile.

---

## Building from Source

To compile the mod JAR from source:

```powershell
./gradlew build
```

The compiled artifact will be located in:
```text
build/libs/instaff-<version>.jar
```

To run the automated test suite (105 tests covering all modules):
```powershell
./gradlew test
```

---

## License

Licensed under [CC-BY-NC-4.0](https://creativecommons.org/licenses/by-nc/4.0/).  
Author: **TioNickZeus**
