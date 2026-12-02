# Project context for AI coding agents — NeroEconomy

> Modrinth is temporarily being removed from the upload and is no longer being referenced. Avoid making references to modrinth.

> This file and `CLAUDE.md` are byte-identical; always update both together.

## Status and scope

NeroEconomy is in alpha: the 0.3 feature set, hardened by an audit-remediation pass. The version
is `mod_version` in `gradle.properties` and the Core pin is `nerolandcore_version` in the same file;
point at those keys instead of repeating the numbers. It provides the persistent credits provider
for Neroland Core, privacy-aware ledger, bank and trading terminals, owned offline shops, escrowed
market offers, contracts, deliveries, bounties, auctions, credit chips, public pricing APIs, and a
Core Link module. Faction wallets remain deferred.

Mod id: `neroeconomy`. Package: `za.co.neroland.neroeconomy`. Mojang mappings, Minecraft
1.21.1, 1.21.4, 1.21.5, 1.21.8, 1.21.10, 1.21.11 (Java 21) and 26.1.2, 26.2, 26.3 (Java 25) on Fabric,
Forge, and NeoForge. Source is written for 26.x; older lines are handled by `//?` blocks and the
`legacyRenames` list in `stonecutter.gradle.kts`.

## Non-negotiable rules

- Never commit or push. Save and stage work for the owner.
- Keep `AGENTS.md` and `CLAUDE.md` byte-identical.
- Keep gameplay server-authoritative and packet intents idempotent. Escrow goods or credits before
  publishing obligations; settle atomically and refund on expiry.
- Store the minimum player data. Transaction records are pseudonymous and bounded; support logging
  opt-out, export, and Core-wide erasure. Telemetry contains no personal data and is opt-out.
- Never run commands against production databases or live server data.
- Keep machine-specific absolute paths out of tracked files.
- Core is the only hard dependency. Detect Nero siblings at runtime behind string-keyed interfaces.
- Keep loader imports out of `common/`; use the ServiceLoader platform trio.

## Rules the code relies on

- **Economy clock.** Every deadline, expiry and stored timestamp uses
  `NeroEconomyCommon.CURRENCY_PROVIDER.now()` (`economy/EconomyClock`), never
  `System.currentTimeMillis()`. Convert with `toWallMillis` before a time leaves the server. The wall
  clock is only for rate limiters and file modification times.
- **One request ledger.** Every value-moving intent (payload, menu button, Link action) carries a
  request id recorded through `MarketSavedData.rememberRequest`. Do not add a second idempotency store.
- **`IntentGuard` on every serverbound payload.** Declare payloads only through
  `NeroEconomyNetwork.intent(...)` and guard menu buttons with `IntentGuard.button`, so the rate
  limit, open-menu, alive, not-spectator and reach checks run before any store is touched.
- **Demo rows.** Gallery listings, buy offers and shops are flagged `demo`: no escrow, never bought
  or filled, hidden from search and Link, removed without a claim. New market surfaces must honour
  the flag.
- **Stores.** Load every store through Core's `SavedDataRecovery.get`, and call `backupNow` in every
  eraser after the purge.
- **New stored data.** Any new stored datum goes into `data/PlayerDataExport`, the store's eraser and
  `PRIVACY.md` in the same change.
- **Fixed text off-server.** Alerts and Link payloads carry catalogue sentences and base item names
  only: no player names, UUIDs, pseudonyms, locations or custom item names.
- **Public API.** `za.co.neroland.neroeconomy.api` is source-compatible: add, never rename or remove.

## Build layout and verification

- **Version-specific code in `common/`.** Non-active nodes run `common/` through Stonecutter (`stonecutterProcessCommon`), so shared code uses the same `//? if >=26.3 {` blocks as the loader `src/` trees. Keep the files in the vcsVersion state, and never put a `*/` inside a disabled block. Datapack files whose format differs by version go in `common/src/main/resources-<mc>/`, which is merged over `common/src/main/resources` for every node at or above `<mc>` (`mergeCommonResources`).

- **Shared build conventions.** The scripts apply the `za.co.neroland.*` convention plugins from
  [neroland-gradle](https://github.com/Neroland/neroland-gradle) (`settings`, `controller`, `neoforge`, `forge`,
  `fabric`) and hold only what this mod does differently, through the `neroland { }` extension. Change shared build
  behaviour in neroland-gradle, not here; plugin and loader-tool versions are pinned there.

Stonecutter's real root script is `stonecutter.gradle.kts`; every build script is Kotlin DSL
(`settings.gradle.kts` and each loader's `build.gradle.kts`; the root `build.gradle.kts` is a comment-only file kept for Dependabot). Shared code/resources live under `common/`;
loader nodes are `:<loader>:<mc>`. Resources are hand-authored; there is no datagen.

Before handoff run:

`./gradlew :neoforge:26.1.2:build :neoforge:26.2:build :neoforge:26.3:build :forge:26.1.2:build :forge:26.2:build :forge:26.3:build :fabric:26.1.2:build :fabric:26.2:build :fabric:26.3:build :neoforge:26.2:ecjCheck :neoforge:26.3:ecjCheck test`

and, for the 1.21.x lines, `:<loader>:<mc>:compileJava` for every loader and `<mc>` in 1.21.1, 1.21.4,
1.21.5, 1.21.8, 1.21.10 and 1.21.11 (plus `:neoforge:1.21.1:build :fabric:1.21.1:build`).

Update the player/contributor documentation in `wiki/` with every feature change; `wiki/` is public
and must not reference planning, audit or test documents. Runtime smoke testing is owned by the
developer and follows `SMOKE-TEST.md`.

## Translation workflow

English is the source language for new and changed text. Community translations are intended to be contributed through Weblate; other-language translations are not required when implementing a feature. Preserve existing translations. This supersedes older instructions that require translating every change.
