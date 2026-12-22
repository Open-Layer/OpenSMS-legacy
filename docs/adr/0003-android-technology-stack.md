# 0003 — Android technology stack

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#6](https://github.com/Open-Layer/OpenSMS/issues/6)

## Context

The app needs a stack that supports a messaging interface, long-running services and an embedded server. Google Play requires new apps to target Android 16 (API 36) since 2026-08-31 ([requirement](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en)).

## Options

- **Interface:** Jetpack Compose, or classic XML views.
- **Minimum version:** Android 7, 8 or 10.
- **Target version:** API 36, or API 37 with the local network permission from the first version.
- **Dependency injection:** Hilt, Koin or manual wiring.

## Decision

- Kotlin, with coroutines and Flow.
- Jetpack Compose with Material 3.
- `minSdk` 29 (Android 10) and an initial `targetSdk` of 36.
- Hilt for dependency injection.
- The Jetpack navigation library for Compose that is stable when the project skeleton is created.
- Gradle Kotlin DSL with a version catalog. Exact versions are set in the catalog when the skeleton is created.

## Consequences

- `RoleManager` exists since API 29, so there is only one way to request the default messaging role.
- Phones with Android 9 or earlier are not supported.
- Moving to `targetSdk` 37 requires requesting the local network permission ([ADR 0005](0005-connectivity-model.md)). The code must be ready for it.
- Hilt reports wiring errors at compile time, at the cost of code generation and build time.
- Compose performance in long conversations must be measured on low-end devices.

## Supersedes / Superseded by

None.
