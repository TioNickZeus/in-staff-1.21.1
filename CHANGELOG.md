# Changelog

All notable changes to the In-Staff mod will be documented in this file.

## [Unreleased]

## [2.0.0] - 2026-11-30

### Breaking Changes
- **Network Protocol (`2.0.0`)**: `IntegrityRequestPayload` now includes `serverKey` and `ModMenus.CURIOS` registers a new menu type; `InStaffNetwork.PROTOCOL_VERSION` is bumped to `2.0.0`, so server and all connecting clients must update together (`1.1.x` clients are cleanly rejected during handshake).
- **Hybrid Client Token v2**: Replaced v1 OS/`.instaff_token` client tokens with in-memory per-server SHA-256 v2 tokens; previous `1.1.x` token bans and staff device-lock bindings do not carry over (unbound OPs auto-bind on their first verified handshake when `deviceLockEnabled = true`).

### Added
- **Optional Curios Inspection (`/iscurios`)**:
  - Wired Curios API as an optional soft dependency (`curios-neoforge:9.6.1+1.21.1:api` `compileOnly` in `build.gradle` / `gradle.properties`, `type="optional"` `versionRange="[9.0.0,)"` in `neoforge.mods.toml`) and enabled ModDevGradle `unitTest` FML harness for JUnit 5 tests.
  - Added isolated `CuriosCompat.java` (the sole class permitted to import `top.theillusivec4.curios.*`) providing a shrink-safe live `Container` adapter over functional `ICurioStacksHandler#getStacks()` slots (sorted deterministically by identifier, capped at 54 slots).
  - Implemented `CuriosMenu.java` (`ModMenus.CURIOS`) and client-side `CuriosScreen.java` (registered in `InStaffClient.java`) with dynamic 1–6 row `generic_54.png` rendering, slot-type and read-only hover tooltips, online View + Remove confiscation with a pluggable `BiPredicate<Integer, ItemStack>` `canPlaceValidator` hook, disconnect guard, and offline read-only protections.
  - Added pure-NBT `OfflinePlayerDataHelper.loadOfflineCuriosReadOnly` and `parseCuriosFromRootTag` (zero Curios imports, zero disk writes).
  - Registered `/iscurios <player>` in `InvseeCommand.java` (OP level 2, gated by `ModList.get().isLoaded("curios")`), added 10 localization keys and `/iscurios` help text in `en_us.json` and `pt_br.json`, and updated SSOT documentation (`ARCHITECTURE.md`, `ROADMAP.md`, `README.md`).
  - Expanded unit tests in `Lote4InspectionTest.java` and `Lote6CommandsTest.java` (105 total tests across all suites).
- **Hybrid Client Token Core (50% Server / 50% Client)**:
  - Implemented `ClientTokenManager.java` managing a persistent 10-character alphanumeric `serverKey` (`SecureRandom`) and per-player token records in `instaff/client_tokens.json` via atomic `.tmp` writes.
  - Added `serverKey` field and `StreamCodec` serialization to `IntegrityRequestPayload.java`; `ServerIntegrityValidator.java` sends `serverKey` on handshake and persists received player tokens.
- **OP Device Auto-Bind & `/isdevice` Enhancement**:
  - Enabled Trust-On-First-Use (TOFU) auto-bind in `DeviceLockManager.validateAndRecord()` for unbound OP accounts presenting a valid token when `deviceLockEnabled = true`.
  - Added `AccessEventHandler.onCommandEvent()` (`EventPriority.LOWEST`) and `DeviceLockManager.tryAutoBindOnOp()` to immediately bind newly promoted operators on `/op <player>` when a recorded token exists.
  - Made `<token>` optional in `/isdevice bind <player> [token]` (`DeviceLockCommand.java`) with `ClientTokenManager` and `ServerIntegrityValidator` fallback lookup, plus localized `instaff.command.devicelock.no_known_token` feedback.
- **First-Time Multiplayer Data Notice (Client-Side)**:
  - Added `InStaffClientConfig.java` (`ModConfig.Type.CLIENT`, `config/instaff-client.toml`) persisting `[privacy] multiplayerNoticeAccepted`.
  - Added `MultiplayerConsentScreen.java` (2-button Yes/No prompt) and `MultiplayerConsentHandler.java` registered in `InStaffClient.java` via `ScreenEvent.Opening`.
- **Automated Tests**:
  - Added `ClientTokenManagerTest.java`, `InStaffClientConfigTest.java`, expanded `DeviceLockManagerTest.java` (TC-11 through TC-13), and updated `MachineIdFetcherTest.java` and `Lote5NetworkTest.java` (87 total tests across 32 suites).

### Changed
- **Eliminated External OS Queries & Local Token Files (CurseForge / Modrinth Compliance)**:
  - Refactored `MachineIdFetcher.java` to remove 100% of `ProcessBuilder` calls (`reg query`, `ioreg`), `/etc/machine-id` file reads, and parsing regexes, replacing them with 100% in-memory native JVM/Minecraft signal collection (Java 21 APIs + OpenGL GPU via `GlUtil`) and SHA-256 v2 per-server UUID derivation.
  - Removed `.instaff_token` disk persistence and server-agnostic token caching from `ClientHashScanner.java`.
- **Localization & SSOT Documentation**:
  - Updated `instaff.devicelock.ban_reason` in `en_us.json` and `pt_br.json` to reference client tokens instead of hardware tokens.
  - Synchronized `ARCHITECTURE.md`, `ROADMAP.md`, `KNOWN_ISSUES.md`, and `README.md` with the hybrid token model, OP auto-bind, Multiplayer consent prompt, and aligned inspection GUIs.

### Fixed
- **Inspection GUI Alignment**: Aligned `/isinvsee` (`InvseeScreen`/`InvseeMenu`, 5-row grid) and `/isendersee` (`EnderseeScreen`/`EnderseeMenu`, 3-row grid) slot coordinates and background dimensions to exact vanilla `generic_54.png` measurements.

## [1.1.1] - 2026-09-27

### Added
- **Staff Device Lock Subsystem (`com.tio.instaff.access`)**:
  - Implemented `DeviceLockRecord.java` POJO storing `accountUUID`, `boundToken`, `boundEpoch`, and `lastSeenEpoch`.
  - Implemented `DeviceLockManager.java` state engine with atomic `.tmp` persistence (`instaff/device_locks.json`), fail-closed corruption detection (`.corrupt.<timestamp>` backups), in-memory command quarantine (`pendingDeviceLocks`), and centralized OP-level staff resolution (`isStaffAccount`).
  - Added `DeviceValidationResult.java` enum (`NOT_APPLICABLE`, `CORRUPTED`, `NO_BINDING`, `MATCH`, `MISMATCH`).
- **Pre-Verification Command Quarantine**:
  - Hooked `DeviceLockManager.onPlayerLoggedIn` into `IntegrityEventHandler.java` to place bound staff accounts into command quarantine upon world join.
  - Intercepted `CommandEvent` in `ModerationEventHandler.java` to block command execution for quarantined staff with localized feedback (`instaff.security.pending_device_verification`).
  - Implemented proactive quarantine clearance on all 5 terminal outcomes in `DeviceLockManager.validateAndRecord`.
  - Hooked `DeviceLockManager.onPlayerLoggedOut` into `IntegrityEventHandler.java` as a secondary safety net.
- **Handshake Verification & Auto-Ban**:
  - Integrated device lock validation into `ServerIntegrityValidator.handleResponse` following ban evasion checks.
  - Automatically issues a permanent ban via `PunishmentManager` and disconnects the player upon token mismatch, broadcasting an alert (`instaff.devicelock.staff_alert`) with truncated token to online staff.
- **Administrative Command Suite (`/isdevice`)**:
  - Implemented `DeviceLockCommand.java` registered in `ModCommands.java`:
    - `/isdevice bind <player> <token>`: restricted strictly to server console (`source.getEntity() == null`).
    - `/isdevice unbind <player>`: restricted strictly to server console.
    - `/isdevice info <player>`: OP level 2+ permission.
    - `/isdevice list`: OP level 2+ permission.
- **Configuration & Localization**:
  - Added `deviceLockEnabled = false` under `[security]` in `InStaffConfig.java` with defensive `isDeviceLockEnabled()` accessor guarded by `SPEC.isLoaded()`.
  - Added complete localization strings in both `en_us.json` and `pt_br.json`.
- **Automated Test Suite**:
  - Added `DeviceLockManagerTest.java` covering TC-01 through TC-10 (10/10 tests passing).

## [1.1.0] - 2026-09-25

### Added
- Implemented `CommandEvent` interception in `ModerationEventHandler.java` to prevent muted players from using chat-related commands (`/msg`, `/tell`, `/w`, `/r`, `/reply`, `/me`, `/g`, `/global`).
- Added configurable `blockedMuteCommands` string list in `InStaffConfig.java` (`moderation` section) with defensive accessor guarded by `SPEC.isLoaded()`.
- Implemented `PunishmentCheckConfigurationTask.java` and `ConfigurationTaskHandler.java` executing on NeoForge's `RegisterConfigurationTasksEvent` (network configuration phase) to disconnect banned players before world spawn and join broadcasts.
- Implemented `AccessCheckConfigurationTask.java` executing during the network configuration phase to disconnect unauthorized players before world spawn and join broadcasts when Maintenance mode or Smart Whitelist is active.
- Implemented `MachineIdFetcher.java` (`com.tio.instaff.client.integrity`) providing deterministic SHA-256 fallback installation tokens when `.instaff_token` is scrubbed, based on OS hardware identifiers (`MachineGuid` on Windows, `/etc/machine-id` on Linux, `IOPlatformUUID` on macOS).
- Added `BanEvasionMode.java` enum (`STRICT`, `IP_ONLY`, `TOKEN_ONLY`, `OFF`) granting server administrators granular control over offline ban evasion enforcement.
- Added comprehensive unit tests (`MachineIdFetcherTest.java`, `BanEvasionModeTest.java`, and `AccessCheckConfigurationTaskTest.java`) validating SHA-256 determinism, hardware isolation, OS regex parsing, privacy sanitization, and configuration task fail-safes.

### Changed
- Replaced boolean `preventOfflineBanEvasion` config setting with `banEvasionMode = "STRICT"` in `InStaffConfig.java` (`moderation` section).
- Updated `PunishmentManager.java` and `ServerIntegrityValidator.java` to evaluate IP and token ban matches according to `isIpBanEvasionEnabled()` and `isTokenBanEvasionEnabled()`.
- Enhanced `ClientHashScanner.getOrCreateInstallationToken()` to use in-memory transient tokens without writing to disk upon transient OS query errors or timeouts (1s timeout ceiling).
- Removed redundant late ban check from `ModerationEventHandler.java`'s `PlayerLoggedInEvent`.
- Removed redundant late maintenance and whitelist disconnect checks from `AccessEventHandler.java`'s `PlayerLoggedInEvent`, preserving only playtime session tracking.
- Renamed moderation ban commands from `/ban`, `/tempban`, `/unban` to `/isban`, `/istempban`, `/isunban` in `PunishCommands.java` to eliminate collisions with vanilla server commands while retaining standard syntax and permissions.
- Synchronized all command help strings and documentation in `en_us.json`, `pt_br.json`, `README.md`, and `Lote6CommandsTest.java` to reference `/isinvsee`, `/isendersee`, `/isban`, `/istempban`, and `/isunban`.

## [1.0.0] - 2026-09-24

### Initial Setup
- Initial project scaffolding for Minecraft 1.21.1 on NeoForge 21.1.250.
- Standardized package hierarchy under `com.tio.instaff`.
- Baseline configuration, governance documents, and build pipeline established.

### Architecture Pivot (Client + Server)
- Redesigned mod as dual-sided (client + server required). Vanilla clients not supported.
- Created `InStaffClient.java` client entrypoint (`@Mod(dist = Dist.CLIENT)`).
- Added `client/screen/` and `client/integrity/` package structure.
- Changed config type from `COMMON` to `SERVER` (server-authoritative moderation rules).
- Updated `ARCHITECTURE.md` with full client+server package map, side distribution table, and network handshake lifecycle (§3.5).
- Updated `AGENT.md` with client+server invariants and side separation rules.
- Added `displayURL` and `issueTrackerURL` to `neoforge.mods.toml`.

### Offline Server (`online-mode=false`) Architectural Invariants
- Formalized offline mode compatibility in `AGENT.md` and `ARCHITECTURE.md`.
- Prohibited external Mojang HTTP API calls (`api.mojang.com`) for UUID resolution to prevent identity conflicts.
- Standardized offline player lookups via `server.getProfileCache()` and `UUIDUtil.createOfflinePlayerUUID(name)`.
- Specified offline ban evasion mitigations combining IP tracking and client-side installation token binding.
- Updated `ROADMAP.md` with offline mode milestone deliverables.

### Added (Batch 1: Core Utilities, Config & Localization)
- Implemented comprehensive server-authoritative configuration specification in `InStaffConfig.java` with defensive accessors (`SPEC.isLoaded()`).
- Added `LocalizationHelper.java` supporting graceful fallback, prefixing, safe argument sanitization, and raw string translation.
- Added foundational localization keys in `en_us.json` and `pt_br.json`.
- Implemented `DurationParser.java` supporting monotonic time (`Util.getMillis()`), permanent durations, units (`s`, `m`, `h`, `d`, `w`, `mo`, `y`), composite strings, and duration formatting.
- Implemented `TextUtil.java` with color code translation (`&` to `§`), formatting stripping, epoch formatting, and safe identity formatting.
- Added comprehensive unit test suite in `Lote1CoreTest.java` (12 tests, 100% pass rate).

### Added (Batch 2: Data Persistence & State Managers)
- Implemented `FileStorageUtil.java` providing atomic `.tmp` file swaps (`Files.move(REPLACE_EXISTING)`), thread-safe JSON serialization, corrupt file backup, and zero server crash policy.
- Created `PlayerResolver.java` enforcing local deterministic UUID lookups (`UUIDUtil.createOfflinePlayerUUID`) and local `GameProfileCache` queries with zero external Mojang HTTP calls.
- Implemented `PunishmentRecord.java` POJO tracking audit metadata, expirations, and offline evasion detection fields (IP + client installation tokens).
- Built `PunishmentManager.java` thread-safe moderation engine indexing active bans, mutes, freezes, and IP/token lookups with atomic persistence to `instaff/punishments_history.json`.
- Built `MaintenanceManager.java` dynamic maintenance access controller supporting staff bypass and atomic persistence to `instaff/maintenance.json`.
- Built `WhitelistManager.java` smart whitelist manager supporting dynamic reloads and atomic persistence to `instaff/whitelist.json`.
- Built `PlaytimeTracker.java` tracking monotonic session durations (`Util.getMillis()`), historical totals, and last-seen telemetry in `instaff/playtime.json`.
- Added comprehensive unit test suite in `Lote2PersistenceTest.java` (22 total tests across Lote 1 and 2, 100% pass rate).

### Added (Batch 3: Event Handlers, Freeze & Item Protections)
- Implemented `ModerationEventHandler.java` enforcing login checks (maintenance mode, dynamic whitelist, UUID & IP ban evasion detection), chat mute interception, and player freeze mechanics (position clamping, interaction denials, periodic notification).
- Implemented `BanItemMode.java` enum defining `TOTAL`, `NO_USE`, and `NO_PLACE` restriction levels.
- Built `BanItemManager.java` with thread-safe in-memory index and atomic persistence to `instaff/banned_items.json`.
- Implemented `ProtectionEventHandler.java` intercepting `RightClickItem`, `RightClickBlock`, `EntityPlaceEvent`, `ItemEntityPickupEvent.Pre` with `TriState.FALSE`, and periodic inventory scans for total confiscation.
- Built `ChunkQuarantineHandler.java` providing zero-crash defensive shields for corrupted entities and block entities with persistent logging in `instaff/quarantine.log`.
- Added localized messages for whitelist kicks and ban-item denials in `en_us.json` and `pt_br.json`.
- Added comprehensive unit test suite in `Lote3ProtectionTest.java` (26 total tests across Lotes 1, 2, and 3, 100% pass rate).

### Added (Batch 4: Inspection Engine & Offline NBT)
- Implemented `ModMenus.java` registering `invsee` and `endersee` menu types using `IMenuTypeExtension`.
- Implemented `InvseeMenu.java` providing full 41-slot container inspection (armor, offhand, main, and hotbar) with bidirectional shift-click transfer.
- Implemented `EnderseeMenu.java` providing 27-slot Ender Chest inspection with bidirectional shift-click transfer.
- Implemented `OfflinePlayerDataHelper.java` reading and writing `world/playerdata/<UUID>.dat` NBT directly with atomic `.tmp` swaps upon menu closure.
- Implemented client screens `InvseeScreen.java` and `EnderseeScreen.java` under `com.tio.instaff.client.screen`, registered via `RegisterMenuScreensEvent` in `InStaffClient.java` with strict side separation.
- Added comprehensive unit test suite in `Lote4InspectionTest.java` (29 total tests across Lotes 1-4, 100% pass rate).

### Added (Batch 5: Network Payloads & Client Integrity)
- Implemented `IntegrityRequestPayload.java` and `IntegrityResponsePayload.java` with CustomPacketPayload and stream codecs.
- Implemented `InStaffNetwork.java` registering payloads via `RegisterPayloadHandlersEvent` on mod event bus with decoupled client delegate to preserve strict side separation.
- Built `ClientHashScanner.java` computing SHA-256 for all `.jar` files in `mods/`, collecting loaded mod IDs, and persisting unique installation tokens in `.instaff_token`.
- Built `ServerIntegrityValidator.java` enforcing required mods, blacklisted mod IDs (`xray`, `baritone`, `freecam`), blacklisted SHA-256 hashes, offline ban evasion detection via client token matching, and handshake timeout watchdogs.
- Connected integrity handshake initiation and watchdog tick into `ModerationEventHandler.java`.
- Added comprehensive unit test suite in `Lote5NetworkTest.java` (34 total tests across Lotes 1-5, 100% pass rate).

### Added (Batch 6: Commands & Final Exposure)
- Implemented `StaffCommand.java` providing `/staff` and `/instaff` administrative hubs with permission checks and help overviews.
- Implemented `PunishCommands.java` implementing all core moderation commands with full offline player support and tab-completion:
  - `/ban <player> [reason]` (permanent ban, kicks player, broadcasts punishment).
  - `/tempban <player> <duration> [reason]` (duration parsing, kicks player, broadcasts punishment).
  - `/unban <player>` (removes active ban in `PunishmentManager`).
  - `/mute <player> [reason]` (permanent chat mute, target notification).
  - `/tempmute <player> <duration> [reason]` (temporary mute with duration parsing, target notification).
  - `/unmute <player>` (removes active mute in `PunishmentManager`).
  - `/kick <player> [reason]` (online check, disconnects player, audits to history).
  - `/freeze <player>` (toggles freeze state, notifies target and staff).
- Implemented `MaintenanceCommand.java` with subcommands `on`, `off`, `status`, and `bypass add|remove <player>`.
- Implemented `WhitelistCommand.java` with subcommands `on`, `off`, `add <player>`, `remove <player>`, `list`, and `reload`.
- Implemented `InvseeCommand.java` registering `/invsee <player>` and `/endersee <player>` with live synchronization for online players and atomic `.tmp` offline playerdata NBT manipulation.
- Implemented `BanItemCommand.java` with subcommands `add <itemId> [mode]`, `remove <itemId>`, `list`, and `check [itemId]`. Added `fromString` parser to `BanItemMode.java`.
- Implemented `HistoryCommand.java` providing `/history <player>` and `/checkpunish <player>` with full audit trail formatting (date, staff, reason, active/expired/revoked state).
- Implemented `PlaytimeCommand.java` providing `/playtime` (self and player lookups) and `/seen <player>` (activity telemetry, last seen, first joined).
- Implemented `ModCommands.java` subscribing to `RegisterCommandsEvent` on `NeoForge.EVENT_BUS` to register all commands cleanly.
- Updated language dictionaries in `en_us.json` and `pt_br.json` with complete localization for all commands and status tokens.
- Added comprehensive unit test suite in `Lote6CommandsTest.java` (47 total tests across all batches, 100% pass rate).

### Fixed (Code Review: Batches 5 & 6)
- **Ban evasion token binding now works.** `PunishmentRecord.clientToken` was never populated (every construction passed `null`), so `PunishmentManager.getActiveBanByClientToken` could never match and the offline ban evasion deterrent was inert. `ServerIntegrityValidator` now retains the last installation token reported per player UUID (exposed via `getKnownClientToken`), `PunishmentManager.findLastKnownClientToken` provides a history fallback, and `/ban`, `/tempban` and `/kick` bind the token onto the record.
- **`/banitem` accepts namespaced item IDs.** The item argument used `StringArgumentType.word()`, which cannot contain `:`, so `/banitem add minecraft:bedrock` failed to parse while `BanItemManager` keys its rules on the full `namespace:path` string. Switched `add`, `remove` and `check` to `ResourceLocationArgument.id()` and added registry validation plus a `not_banned` failure path for `remove`.
- **Hardened `IntegrityResponsePayload` decoding.** The client-supplied element count was unbounded and used to pre-size collections, letting a crafted packet trigger an `OutOfMemoryError` on the server. Counts are now bounded by `MAX_ENTRIES` and by the readable bytes remaining, strings are length-capped, and an invalid count raises `DecoderException`.
- **Added missing translation keys.** `instaff.punishment.kicked` and `instaff.punishment.unmuted` were referenced by `PunishCommands` but absent from both language files, so players saw the raw key on the kick screen.
- **Inspection menus close when the inspected player disconnects.** `stillValid` had been reduced to `player.isAlive()`, so a live `/invsee` or `/endersee` session stayed open after the target logged out and further edits were applied to a discarded `ServerPlayer` inventory and silently lost.
- **Offline inspection no longer clobbers live playerdata.** Offline `/invsee` and `/endersee` sessions are now exclusive per target UUID, and the save callback aborts (notifying staff) if the player reconnected while the snapshot was open.
- **Client integrity scan moved off the render thread.** Hashing every jar in `mods/` ran synchronously inside the payload handler, freezing large-modpack clients on join and risking a handshake timeout kick. The scan now runs on a dedicated daemon thread and the response is dispatched back on the client main thread.
- **`maintenance.maxTempBanDays` is enforced.** `/tempban` previously ignored the configured cap entirely.
- **Punishment announcements are no longer delivered twice to operators.** `sendSuccess(..., true)` and `broadcastSystemMessage` both reached operators; announcements now go out exactly once per recipient, with an audit log line.
- Extended the test suite with regression coverage for the argument type, payload bounds and language file parity.

### Fixed (Code Review: Final Polish & Concurrency)
- **High Risk**: Decoupled `ModerationEventHandler` into `AccessEventHandler` (Whitelist/Maintenance) and `IntegrityEventHandler` (Client Handshake), enforcing single-responsibility and resolving tick-loop accumulation risks.
- **High Risk**: Replaced standard collections with thread-safe data structures (`ConcurrentHashMap`, `CopyOnWriteArrayList`) in `PunishmentManager` and `PlaytimeTracker`.
- **High Risk**: Implemented asynchronous disk I/O (`CompletableFuture.runAsync()`) across all data managers (`PunishmentManager`, `PlaytimeTracker`, `WhitelistManager`, `MaintenanceManager`, `BanItemManager`) to eliminate main tick thread blocking during mass player logins or bulk punishments.
- **Medium Risk**: Wrapped sensitive tick loops (`ProtectionEventHandler`, `ModerationEventHandler`, `IntegrityEventHandler`) in defensive `try/catch` blocks to protect server stability from uncaught exceptions.
- **Medium Risk**: Updated misleading Javadocs in `PunishmentRecord` and added persistence guarantees to `ChunkQuarantineHandler` logging.
- **Low Risk**: Hardcoded language strings in `InvseeCommand`, `BanItemCommand`, and `PunishCommands` have been properly externalized to localization dictionaries (`en_us.json` and `pt_br.json`), including missing menu screen titles.
