# 0004 — Application architecture and module boundaries

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#7](https://github.com/Open-Layer/OpenSMS/issues/7)

## Context

The messaging app and the gateway share the same SMS hardware. The architecture must guarantee that:

1. The interface and the API send messages through the same code path.
2. Automated tests can never send a real message.
3. The gateway can be disabled without affecting messaging.

## Options

- **Single module.** Simplest build. Only code review prevents the API from calling the SMS functions directly.
- **A few modules by responsibility.** The build enforces the boundaries, with a moderate setup cost.
- **One module per feature and layer.** Too much structure for the current size of the project.

## Decision

A few modules by responsibility:

| Module | Responsibility | May depend on |
|---|---|---|
| `:app` | Entry point, dependency wiring, navigation | All |
| `:core:model` | Domain types, no Android dependencies | None |
| `:core:telephony` | SMS and MMS transport | `:core:model` |
| `:core:data` | System message provider, local database, repositories | `:core:model` |
| `:core:messaging` | Send queue, status tracking, limits | `:core:model`, `:core:telephony`, `:core:data` |
| `:feature:messaging` | Conversation interface | `:core:messaging`, `:core:data` |
| `:feature:gateway` | HTTP server, authentication, webhooks, gateway settings | `:core:messaging`, `:core:data` |

Only `:core:telephony` may call the Android SMS and MMS APIs. It exposes an interface with two implementations: a real one, and a fake one that records messages instead of sending them.

## Consequences

- Limits, SIM selection and status tracking cannot be bypassed by a new entry point.
- CI must fail if another module calls the SMS or MMS APIs ([ADR 0014](0014-testing-strategy-and-ci.md)).
- If a boundary turns out to be too fine, modules can be merged later at low cost.

## Supersedes / Superseded by

None.
