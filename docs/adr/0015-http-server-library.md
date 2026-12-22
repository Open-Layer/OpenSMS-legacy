# 0015 — HTTP server library

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#8](https://github.com/Open-Layer/OpenSMS/issues/8)

## Context

The API runs inside the app ([ADR 0005](0005-connectivity-model.md)) and needs an HTTP server that works reliably on Android 10 and later.

## Options

- **Ktor server.** Kotlin and coroutines, with routing and authentication included. Its documentation lists the supported platforms of each engine and does not name Android explicitly.
- **A small embedded Java server.** Lighter, but with more manual work for routing, validation and errors.
- **A hand-written server.** No dependency, but unsuitable for code that is exposed to the network.

## Decision

The API uses Ktor server with the CIO engine.

The maintainer chose Ktor subject to a technical test, which ran on 2026-12-22 with Ktor 3.6.3. It used a temporary app, outside this repository, with a `specialUse` foreground service, bearer authentication, JSON and a body size limit. All the results come from a release build with code shrinking enabled.

| Check | Android 10 emulator | Android 16 emulator | Xiaomi M2103K19G, 4 GB, Android 13 |
|---|---|---|---|
| First start | 218 ms | 225 ms | 265 ms |
| Load, 10 clients at once | 3,000 requests, no errors | 1,500 requests, no errors | 1,000 requests, no errors |
| Memory (PSS) added by the server, before the load | 19 MB | 19 MB | 26 MB |
| Repeated start and stop, port in use | Correct | Correct | Correct |
| 5 minutes with the screen off | 150 requests, no errors, 39 MB in total | 149 requests, no errors, 26 MB in total | 150 requests, no errors, 51 MB in total |

The emulators were limited to 2 CPU cores, with 2 GB of memory on Android 10 and 2.5 GB on Android 16. The screen-off test ran in forced idle mode on the emulators. The phone was connected by USB and charging, so it did not enter idle mode.

## Consequences

- Release builds need the rule `-dontwarn java.lang.management.**`, because Ktor refers to classes that Android does not include.
- Code shrinking renames classes, so API errors must use fixed codes and never class names.
- When the port is in use, the start fails with `BindException`, so the app can report it as [ADR 0005](0005-connectivity-model.md) requires.
- The CIO engine supports neither HTTP/2 nor HTTPS. Adding HTTPS later would require another engine, with a new test.
- The test did not cover a real Wi-Fi network, long periods or the battery restrictions of each manufacturer. They must be checked on real devices before the first release.
- TLS support is not a selection criterion, because the API uses HTTP ([ADR 0006](0006-api-authentication-and-transport.md)).

## Supersedes / Superseded by

None.
