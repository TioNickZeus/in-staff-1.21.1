# ARCHITECTURE.md — In-Staff Mod

> **Single Source of Truth (SSOT)** for the mod's technical architecture and design decisions.
> Every AI agent, contributor, or maintainer must read this document before modifying code.
> **Last updated**: November 2026 — version 2.0.0

---

## 1. Overview and Scope

| Field | Value |
|:---|:---|
| **Mod ID** | `instaff` |
| **Name** | In-Staff |
| **Minecraft** | 1.21.1 |
| **Mod Loader** | NeoForge 21.1.x (FML) |
| **Config Type** | `SERVER` (`instaff-server.toml`, authoritative moderation rules) + `CLIENT` (`instaff-client.toml`, local UI/privacy notice acknowledgement) |
| **License** | CC-BY-NC-4.0 |
| **Execution** | **Client + Server** — mod must be installed on both sides |
| **Authentication** | Supports both **Online** (`online-mode=true`) and **Offline** (`online-mode=false`) servers |

### Purpose

In-Staff provides a comprehensive **administration, moderation, and security suite** for modded Minecraft 1.21.1 servers running NeoForge:

1. **Moderation Engine** — Unified UUID-based punishment system supporting bans, temp-bans, mutes, temp-mutes, timeouts, player freezing, and audit history.
2. **Dynamic Maintenance** — Instant maintenance mode locking general logins with customizable MOTD and staff-only bypass.
3. **Smart Whitelist** — In-game dynamic whitelist supporting reload-on-the-fly and localized custom kick messages.
4. **Activity & Playtime Tracker** — Accurate session tracking, total accumulated playtime, and last-seen telemetry.
5. **Live & Offline Invsee** — Interactive live synchronization for online inventory, Ender Chest, and Curios accessories, plus offline `playerdata/<UUID>.dat` manipulation.
6. **Ban-Item System** — Item-level restriction engine offering total confiscation, use-only denial, and block-placement denial.
7. **Safe-Unload & Chunk Quarantine** — Ticking block entity / entity crash interception, preventing corrupted objects from crashing the entire world.
8. **Client Integrity & Anti-Cheat** — Network handshake verifying client mod and resource pack hashes during login, with server-configurable whitelist/blacklist.

### Why Client + Server?

In-Staff is designed exclusively for **modded NeoForge servers** where all players already run NeoForge. Vanilla servers have mature plugin ecosystems (EssentialsX, LuckPerms, etc.) that cover moderation without needing mods. In-Staff exists to fill the gap for modded servers where plugins are unavailable.

Requiring the mod on both sides enables:
- **Client Integrity Verification**: Scanning the client's local `mods/` folder and computing file hashes — impossible without client-side code.
- **Robust Player Freeze**: Client-side movement clamping prevents rendering jitter and client prediction desync.
- **Custom GUI Screens**: Rich inspection menus (Invsee, Endersee, Curios) with proper client rendering.
- **Visual Feedback**: Graying out banned items in the player's own inventory, maintenance screen overlays, etc.

A vanilla client connecting without In-Staff installed will be rejected during the NeoForge mod negotiation handshake.

---

## 2. Package Map and Responsibilities

```
com.tio.instaff/
├── InStaff.java                     ← Common entrypoint (@Mod), lifecycle bootstrapping
├── InStaffClient.java               ← Client entrypoint (@Mod, dist=CLIENT)
├── client/                          ← Client-only code (never imported by server code)
│   ├── config/                      ← Client-only configuration (ModConfig.Type.CLIENT)
│   │   └── InStaffClientConfig.java ← Persists one-time Multiplayer data notice acceptance
│   ├── screen/                      ← Custom GUI screens
│   │   ├── InvseeScreen.java        ← Client-rendered /isinvsee GUI
│   │   ├── EnderseeScreen.java      ← Client-rendered /isendersee GUI
│   │   ├── CuriosScreen.java        ← Client-rendered /iscurios dynamic 1-6 row GUI with slot-type & read-only tooltips
│   │   ├── MultiplayerConsentScreen.java  ← One-time Yes/No Multiplayer data notice screen
│   │   └── MultiplayerConsentHandler.java ← Intercepts JoinMultiplayerScreen until accepted
│   └── integrity/                   ← Client-side integrity scanner & hybrid token generator
│       ├── ClientHashScanner.java   ← Scans local mods/, computes SHA-256, derives per-server token
│       └── MachineIdFetcher.java    ← 100% in-memory native JVM/Minecraft fingerprint & SHA-256 v2 derivation
├── commands/                        ← Brigadier commands (server-side)
│   ├── StaffCommand.java            ← /staff, /instaff (central administrative hub)
│   ├── PunishCommands.java          ← /isban, /istempban, /isunban, /mute, /tempmute, /unmute, /kick, /freeze
│   ├── MaintenanceCommand.java      ← /maintenance [on|off|status|bypass]
│   ├── WhitelistCommand.java        ← /swhitelist [add|remove|list|reload|on|off]
│   ├── InvseeCommand.java           ← /isinvsee, /isendersee, /iscurios [player]
│   ├── BanItemCommand.java          ← /banitem [add|remove|list|check]
│   ├── HistoryCommand.java          ← /history, /checkpunish [player]
│   ├── PlaytimeCommand.java         ← /playtime, /seen [player]
│   └── DeviceLockCommand.java       ← /isdevice [bind|unbind|info|list] (console-gated client token binding with optional [token])
├── config/
│   └── InStaffConfig.java           ← TOML server configuration specifications (ModConfig.Type.SERVER)
├── moderation/                      ← Punishment subsystem (server-side)
│   ├── PunishmentManager.java       ← In-memory index, JSON store, query engine
│   ├── PunishmentType.java          ← Enum: BAN, TEMP_BAN, MUTE, TEMP_MUTE, FREEZE, KICK
│   └── PunishmentRecord.java        ← POJO record: id, targetUUID, staffUUID, reason, expiry, created
├── access/                          ← Session & access controls (server-side)
│   ├── ClientTokenManager.java      ← Persistent 10-char serverKey & player token ledger (instaff/client_tokens.json)
│   ├── MaintenanceManager.java      ← Maintenance state, ping MOTD listener, kick handler
│   ├── WhitelistManager.java        ← Dynamic whitelist store and login validator
│   ├── PlaytimeTracker.java         ← Session timer, total playtime persistence, /seen lookup
│   ├── DeviceLockManager.java       ← Client token lock coordinator, OP auto-bind (TOFU + /op), fail-closed state, command quarantine
│   ├── DeviceLockRecord.java        ← POJO record: accountUUID, boundToken, boundEpoch, lastSeenEpoch
│   └── DeviceValidationResult.java  ← Enum: NOT_APPLICABLE, CORRUPTED, NO_BINDING, MATCH, MISMATCH
├── inspection/                      ← Inventory & container inspection (shared menus)
│   ├── InvseeMenu.java              ← Custom AbstractContainerMenu synced with target player
│   ├── EnderseeMenu.java            ← Custom menu synced with target EnderChest
│   ├── CuriosMenu.java              ← Dynamic 1-6 row menu for online View+Remove & offline Read-Only Curios inspection
│   ├── OfflinePlayerDataHelper.java ← Safe NBT loading/writing for offline playerdata/*.dat
│   └── compat/
│       └── CuriosCompat.java        ← Isolated optional Curios API bridge (sole top.theillusivec4.curios.* importer)
├── protection/                      ← Item restrictions and world health (server-side)
│   ├── BanItemManager.java          ← Restricted item store and action validator
│   ├── BanItemMode.java             ← Enum: TOTAL, NO_USE, NO_PLACE
│   └── ChunkQuarantineHandler.java  ← Exception handler catching ticking entity/block errors
├── network/                         ← Network payloads (client <-> server)
│   ├── InStaffNetwork.java          ← Payload registrar for NeoForge networking
│   ├── IntegrityRequestPayload.java ← Server → Client: sends serverKey + required/blacklisted mod IDs/hashes
│   └── IntegrityResponsePayload.java← Client → Server: "here are my hashes + derived clientToken"
└── util/
    ├── DurationParser.java          ← Parses human duration strings ("1d12h", "30m", "7d")
    ├── LocalizationHelper.java      ← Server-side translations with en_us fallback
    └── TextUtil.java                ← Formatting helpers, timestamps, chat prefixes

src/main/resources/assets/instaff/lang/
├── en_us.json                       ← English translations (mandatory fallback)
└── pt_br.json                       ← Brazilian Portuguese translations
```

### Side Distribution Rules

| Package | Side | Rule |
|:---|:---|:---|
| `client/` (incl. `client/config/`) | CLIENT only | Loaded via `InStaffClient.java` (`@Mod(dist=CLIENT)`); uses `ModConfig.Type.CLIENT`. Server code must **never** import from `client/`. |
| `commands/` | SERVER only | Brigadier commands are server-authoritative. |
| `moderation/`, `access/`, `protection/` | SERVER only | All moderation logic runs on the server. |
| `inspection/` | BOTH | `*Menu.java` classes are shared (server creates the menu, client renders it). |
| `network/` | BOTH | Payload definitions are shared; handlers are side-specific. |
| `config/` | SERVER | `ModConfig.Type.SERVER` — only the server controls moderation rules. |
| `util/` | BOTH | Pure utility classes with no side dependency. |

> **Curios Soft-Dependency Isolation Rule**: `top.theillusivec4.curios.*` may **only** be imported inside `com.tio.instaff.inspection.compat.CuriosCompat` (which must remain side-neutral and free of `com.tio.instaff.client.*` imports). All calls into `CuriosCompat` must be gated behind `ModList.get().isLoaded("curios")`. Curios is wired as `compileOnly` in `build.gradle` and `type="optional"` in `neoforge.mods.toml`.

---

## 3. Subsystem Architecture

### 3.1 Moderation Engine (`moderation/`)

- **Identifier & Resolution**: Always UUID-based. Lookups from names are resolved via `ServerPlayer` or the server's `GameProfileCache`.
  - **Online Servers (`online-mode=true`)**: Standard Mojang v4 UUIDs.
  - **Offline Servers (`online-mode=false`)**: Deterministic v3 UUIDs generated via `UUIDUtil.createOfflinePlayerUUID(playerName)` (`nameUUIDFromBytes("OfflinePlayer:" + name)`).
  - **Strict Invariant — Zero External Mojang HTTP Requests**: Never query `api.mojang.com` or external web APIs. On offline servers, external APIs return Mojang account UUIDs that do NOT match the server's local deterministic UUIDs, causing bans and data to target the wrong identity.
  - **Offline Ban Evasion Mitigation**: Because offline mode players can alter their launcher nickname to spawn with a fresh UUID, the moderation engine supports combining UUID bans with IP bans and hybrid per-server client tokens (`serverKey` + in-memory native JVM/Minecraft fingerprint, persisted in `instaff/client_tokens.json`) exchanged during the `IntegrityResponsePayload` handshake.
- **Data Location & Storage Limits**: 
  - All JSON data (like `punishments_history.json` and `playtime.json`) is stored in the **server root directory** (`<server_root>/instaff/`), NOT inside the `world/` folder. Backups must include this root folder.
  - The JSON stores are completely rewritten to disk (`.tmp` atomic swap) on every save. There is currently no size limit, rotation, archival, or schema versioning (missing fields use Gson defaults).
- **Concurrency Model**: The engine uses a thread-safe `CopyOnWriteArrayList` for history and `ConcurrentHashMap` for active index maps and frozen players. Async disk writes are guarded by an `ioLock`.
- **Punishment Lifecycle**:
  - **Bans**: Enforced in real-time when `/ban` or `/tempban` is executed (immediately kicking online players), and intercepted during `PlayerEvent.PlayerLoggedInEvent`.
  - **Mutes**: Intercepted in `ServerChatEvent` and private message commands (`/tell`, `/msg`, `/w`). *Known bypasses:* currently does not block text in books, signs, or anvil renames.
  - **Freezes**: Server-side: clamps movement in `PlayerTickEvent`, and strictly cancels all interactions (breaking/placing blocks, attacking, item interactions) via `PlayerInteractEvent` and `BlockEvent`. Client-side: suppresses camera rotation and movement input to prevent jitter.
- **Audit History**: Every sanction (active or expired) remains recorded in `instaff/punishments_history.json` for staff auditing via `/history <player>`.

### 3.2 Access & Maintenance (`access/`)

- **Maintenance Mode**:
  - Toggled via `/maintenance on|off`.
  - When active:
    - Server List Ping (`ServerStatusPacketListenerImpl` / `ServerStatus`) reflects the maintenance MOTD.
    - Incoming logins from players without staff bypass (OP level 2+) are rejected with `instaff.maintenance.kick_message`.
- **Dynamic Whitelist**:
  - Operates alongside or replaces the vanilla whitelist with instant reload capabilities and customized kick messages.
- **Playtime Tracker**:
  - Captures `loginTime` on `PlayerEvent.PlayerLoggedInEvent`.
  - Accumulates session elapsed time on `PlayerEvent.PlayerLoggedOutEvent` into `instaff/playtime.json`.
  - *Note:* There is no `ServerStoppingEvent` hook or autosave. If the server crashes or stops forcefully, any in-progress playtime for currently online players is lost.

### 3.3 Inspection & Invsee (`inspection/`)

- **Live Synchronization**:
  - Online targets share their `Inventory` and `EnderChest` directly through customized container menus (`InvseeMenu` / `EnderseeMenu`).
  - Menus are registered as shared code (server creates the container, client renders `InvseeScreen`).
  - Edits made by staff are immediately reflected in the target player's inventory in real time.
- **Offline Inspection**:
  - Reads `world/playerdata/<UUID>.dat` via `NbtIo.readCompressed`.
  - Loads inventory tags into a virtual container.
  - Upon menu closure, modifications are written back to the `.dat` file atomically (`.tmp` swap).
- **Curios Compatibility (Optional Soft Dependency)**:
  - Exposed via dedicated `/iscurios <player>` command, `CuriosMenu` (`ModMenus.CURIOS`), and `CuriosScreen`, rendering a dynamic 1–6 row `generic_54.png` grid capped at 54 functional slots (`ICurioStacksHandler#getStacks()`, deterministically sorted by slot identifier; cosmetic slots are deferred).
  - **Strict JVM Classloading Isolation**: `CuriosCompat` is the sole class permitted to import `top.theillusivec4.curios.*`, and every call into it is gated behind `ModList.get().isLoaded("curios")` so servers and clients without Curios never hit `NoClassDefFoundError`.
  - **Online View + Remove Mode**: `CuriosCompat` provides a shrink-safe live `Container` adapter writing directly via `IDynamicStackHandler#setStackInSlot(...)` (triggering Curios tick diffing/attribute cleanup). Insertion is blocked by default via a pluggable `BiPredicate<Integer, ItemStack>` `canPlaceValidator` hook, `quickMoveStack` checks per-slot `mayPlace(...)` to avoid stackable merge bypasses, and `stillValid` closes automatically if the target disconnects.
  - **Offline Read-Only Mode**: `OfflinePlayerDataHelper.loadOfflineCuriosReadOnly` parses `neoforge:attachments` -> `curios:inventory` -> `Curios` using pure Minecraft NBT (zero Curios imports) into a `readOnly = true` `CuriosMenu` that blocks pickup, placement, drag, pick-all, and Shift-click and never writes back to `<UUID>.dat`.

### 3.4 Protection & Chunk Quarantine (`protection/`)

- **Ban-Item**:
  - Server-side: Intercepts `PlayerInteractEvent.RightClickItem` (`NO_USE`), `PlayerInteractEvent.RightClickBlock` and `BlockEvent.EntityPlaceEvent` (`NO_PLACE`), and `EntityItemPickupEvent` plus inventory ticks (`TOTAL`).
  - Client-side: Optionally renders banned items as grayed-out or with a red overlay in the player's inventory.
- **Chunk Quarantine**:
  - Wraps risky block entity ticks or handles unhandled tick exceptions.
  - Corrupted entities or block entities that would cause server crash are stripped, logged to `instaff/quarantine.log` with exact world XYZ coordinates, and cleanly removed.

### 3.5 Client Integrity & Anti-Cheat (`network/`)

The client integrity system verifies that connecting clients are running an approved set of mods and derives a server-scoped hybrid client installation token.

#### Handshake Flow

```
┌──────────┐                              ┌──────────┐
│  SERVER   │                              │  CLIENT   │
└─────┬────┘                              └─────┬────┘
      │  1. Player joins (post-login)           │
      │────── IntegrityRequestPayload ─────────>│
      │       (server sends serverKey +         │
      │        required/blacklisted mod lists)  │
      │                                         │
      │                          2. Client scans│
      │                          local mods/ for│
      │                          SHA-256 hashes,│
      │                          collects JVM/MC│
      │                          signals in RAM,│
      │                          derives SHA-256│
      │                          clientToken    │
      │                                         │
      │<───── IntegrityResponsePayload ─────────│
      │       (client sends back manifest:      │
      │        filename → SHA-256 hash, plus    │
      │        per-server clientToken)          │
      │                                         │
      │  3. Server persists token record to     │
      │     instaff/client_tokens.json and      │
      │     validates:                          │
      │     - Ban Evasion (IP OR Token)         │
      │     - Staff Device Lock (OP Auto-Bind)  │
      │     - Required / blacklisted mods       │
      │                                         │
      │  4a. PASS → allow play                  │
      │  4b. FAIL → disconnect with reason      │
      └─────────────────────────────────────────┘
```

#### Configuration

| Config Key | Type | Default | Description |
|:---|:---|:---|:---|
| `integrity.enabled` | bool | `true` | Enable/disable the integrity handshake |
| `integrity.timeoutSeconds` | int | `60` | Seconds to wait for client response before kicking |
| `integrity.requiredMods` | list | `[]` | Mod IDs that must be present on the client |
| `integrity.blacklistedHashes` | list | `[]` | SHA-256 hashes of known cheat mods/packs |
| `integrity.blacklistedModIds` | list | `["xray", "freecam", "baritone"]` | Mod IDs that are forbidden |

#### Security Notes

- **Payload Bounds & Negotiation:** The integrity response payload is strictly bounded (`MAX_ENTRIES = 4096`, `MAX_STRING_LENGTH = 512`) to prevent memory exhaustion by malicious clients. `IntegrityRequestPayload` bounds `serverKey` to 64 chars. There is no payload version negotiation; mismatched versions will fail unpredictably.
- **Hybrid Client Token (50% Server / 50% Client):** On boot, `ClientTokenManager` loads or generates a random 10-character alphanumeric `serverKey` (`SecureRandom`) in `instaff/client_tokens.json`. On the client, `MachineIdFetcher` collects native JVM/Minecraft signals strictly in memory (CPU/arch/cores, physical RAM, disk capacity, OS/user, OpenGL GPU via `GlUtil`) — with zero external OS processes (`ProcessBuilder`), zero `/etc/machine-id` reads, and zero `.instaff_token` files written to disk — and derives `SHA-256("instaff-token-v2:" + serverKey + "|" + nativeFingerprint)` as a 36-char UUID. Distinct `serverKey`s isolate tokens across servers, and raw signals are never logged or transmitted.
- **One-Time Multiplayer Consent Prompt:** Before opening `JoinMultiplayerScreen`, `MultiplayerConsentHandler` intercepts `ScreenEvent.Opening` and presents `MultiplayerConsentScreen` (Yes / No) explaining that mod IDs, SHA-256 file hashes, and the per-server hashed token are sent strictly to the connected server. Acceptance is stored in `config/instaff-client.toml` (`[privacy] multiplayerNoticeAccepted`).
- The hash scan runs on the **client JVM** (`InStaff-Integrity-Scanner` daemon thread) and the server trusts the response. A determined cheater could patch the mod to lie. This is a **deterrent**, not a cryptographic proof. It raises the bar significantly beyond "just install X-Ray".
- For higher security, combine with server-side detection (ore mining pattern analysis, movement anomaly detection).

### 3.6 Staff Device Lock Subsystem (`access/`)

The Staff Device Lock binds high-value accounts (OP level >= 2) to a specific client installation token.

#### Core Flow, OP Auto-Bind, and Command Quarantine

1. **Pre-Verification Quarantine (`pendingDeviceLocks`)**:
   - On `PlayerLoggedInEvent`, if `deviceLockEnabled` is true, the player has OP level >= 2, and an active binding exists, the player's UUID is placed into `pendingDeviceLocks`.
   - While quarantined, all commands from the player are cancelled in `ModerationEventHandler.onCommandEvent` with `instaff.security.pending_device_verification`.
   - Non-staff, unbound accounts, and logins when `deviceLockEnabled = false` are never quarantined.
2. **Handshake Verification & OP Auto-Bind (TOFU)**:
   - Evaluated in `ServerIntegrityValidator.handleResponse()` immediately after the ban evasion check.
   - Clears `pendingDeviceLocks` inline on **all 5 terminal outcomes** (`NOT_APPLICABLE`, `CORRUPTED`, `NO_BINDING`, `MATCH`, `MISMATCH`).
   - **Auto-Bind on First Handshake (TOFU)**: when an OP account (`isStaff == true`, `deviceLockEnabled == true`, `!isCorruptedState`) has no existing binding (`record == null`) and presents a non-blank token, `DeviceLockManager.validateAndRecord()` automatically binds the account via `bindDirect(...)` and returns `MATCH`.
   - **Immediate Auto-Bind on `/op <player>`**: `AccessEventHandler.onCommandEvent` (`EventPriority.LOWEST`) intercepts valid `/op` commands (from console or permission level 3+ OPs) and calls `DeviceLockManager.tryAutoBindOnOp(...)`, immediately binding any unbound target whose token is already recorded in `ClientTokenManager` (or `ServerIntegrityValidator.getKnownClientToken`).
   - `MATCH`: updates `lastSeenEpoch` and allows normal connection.
   - `MISMATCH`: automatically issues permanent ban via `PunishmentManager`, kicks the player, and broadcasts an alert (`instaff.devicelock.staff_alert`) with truncated token to online staff.
   - `CORRUPTED`: fail-closed state rejecting OP logins with an error message and backup creation.
3. **Console-Only Administrative Interface & Recovery**:
   - `/isdevice bind <player> [token]`: restricted strictly to console (`source.getEntity() == null`). When `[token]` is omitted, looks up the player's latest token in `ClientTokenManager` (falling back to `ServerIntegrityValidator`), failing with `instaff.command.devicelock.no_known_token` if none is recorded.
   - `/isdevice unbind <player>`: console-only. Used with `/isunban <player>` for staff PC-change recovery so the next login auto-binds the new token via TOFU.
   - `/isdevice info <player>` and `/isdevice list`: accessible to staff (OP level >= 2).

---

## 4. Invariants and Golden Rules

1. **Server Thread Stability**: No exception from any module is allowed to bubble up and crash the server tick thread.
2. **Client + Server Required**: In-Staff requires NeoForge on both client and server. Vanilla clients are not supported and will be rejected during mod negotiation.
3. **Server-Authoritative Configuration**: All moderation config uses `ModConfig.Type.SERVER`. The client cannot override server rules.
4. **Monotonic Timings**: Never use `System.currentTimeMillis()` for elapsed-time logic; always use `Util.getMillis()`.
5. **Atomic File Writes**: Any disk write must use a `.tmp` file swap via `Files.move(..., StandardCopyOption.REPLACE_EXISTING)`.
6. **Complete Internationalization**: Every player-facing message must use `LocalizationHelper` and be defined in both `en_us.json` and `pt_br.json`.
7. **Side Separation**: Server code must never import from `com.tio.instaff.client.*`. Client code accesses shared types from `network/`, `inspection/`, and `util/` only.
8. **Offline-Mode (`online-mode=false`) Integrity**: All UUID resolution must remain strictly local and deterministic (`server.getProfileCache()` or `UUIDUtil.createOfflinePlayerUUID`). External HTTP requests to Mojang APIs are strictly forbidden. Moderation and access systems must implement IP and client-token associations to mitigate offline ban evasion.

---

## 5. Testing Strategy

- **Automated Tests**: Command registration/permissions, persistence, network codec bounds, and inspection mechanics (including `CuriosMenu` View+Remove / Read-Only guards and `OfflinePlayerDataHelper` Curios NBT parsing) are verified via JUnit 5 suites under ModDevGradle's `unitTest` FML harness (e.g., `Lote4InspectionTest.java`, `Lote6CommandsTest.java`).
- **Manual QA**: Due to the nature of client/server syncing, GUI screens, and packet interception, manual validation with connected clients is currently heavily relied upon for feature verification.