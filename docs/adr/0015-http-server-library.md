# 0015 — HTTP server library

- Status: Proposed
- Date: 2026-12-22
- Related issue: [#8](https://github.com/Open-Layer/OpenSMS/issues/8)

## Context

The API runs inside the app ([ADR 0005](0005-connectivity-model.md)) and needs an HTTP server that works reliably on Android 10 and later.

## Options

- **Ktor server.** Kotlin and coroutines, with routing and authentication included. Its documentation lists the supported platforms of each engine and does not name Android explicitly.
- **A small embedded Java server.** Lighter, but with more manual work for routing, validation and errors.
- **A hand-written server.** No dependency, but unsuitable for code that is exposed to the network.

## Decision

The maintainer chose Ktor server, subject to a short technical test. This ADR stays as proposed until the test confirms the following on Android 10 and Android 16:

- The server starts, answers requests and stops correctly inside the foreground service.
- It keeps working with the screen off.
- Memory use is acceptable on a low-end device.
- It works in a release build with code shrinking enabled.

The result and the chosen engine are recorded here, and the status changes to accepted. If the test fails, a new option is proposed in the related issue.

## Consequences

- Nothing that depends on a specific server library may be merged until this ADR is accepted.
- TLS support is not a selection criterion, because the API uses HTTP ([ADR 0006](0006-api-authentication-and-transport.md)).

## Supersedes / Superseded by

None.
