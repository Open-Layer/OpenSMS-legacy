# 0001 — Product scope and v1 feature set

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#4](https://github.com/Open-Layer/OpenSMS/issues/4)

## Context

OpenSMS started with a proposed scope and no approved product definition. Every other decision depends on what v1 is, who it is for and what it leaves out.

## Options

- **Messaging app and gateway together.** One product. The default messaging role gives the gateway reliable access to SMS. It is the largest v1.
- **Gateway first, messaging later.** Faster, but Google Play mostly reserves SMS permissions for default handlers, so it would be hard to publish there.
- **Messaging first, gateway later.** Delivers a usable app early, but delays what makes OpenSMS different.

## Decision

OpenSMS is an Android app that replaces the default messaging app and also works as an SMS and MMS gateway for the local network. Its primary audience is the general user, and the gateway is an optional feature.

v1 includes:

- **Messaging:** SMS and MMS conversations, groups, contacts, notifications with quick reply, SIM selection per message, search, number blocking and dark theme.
- **Gateway:** sending SMS and MMS through a REST API, delivery status, webhooks, message history (disabled by default), authentication and rate limiting.
- **Languages:** English (base language) and Spanish.

v1 does not include a relay or cloud server, multiple phones, bulk sending, scheduled messages, backup and restore, or F-Droid.

The visible name is OpenSMS. The `applicationId` is `app.opensms`. It cannot change after the first Google Play release.

Work follows three internal milestones: SMS messaging, then the gateway, then MMS. The v1.0 release waits for all three.

## Consequences

- The messaging part must be good enough to replace the app people already use.
- There is no RCS, because Android has no public API that lets third-party messaging apps offer it. The app must say so before asking for the default role.
- Another open source project, [daslearning-org/OpenSMS](https://github.com/daslearning-org/OpenSMS), uses the same name for an SMS gateway for Android. The maintainer kept the name knowing this. The documentation and the store listing must make clear that the projects are not related. A trademark search is pending.

## Supersedes / Superseded by

[ADR 0020](0020-operations-and-bulk-sending.md) adds the bulk sending, and [ADR 0024](0024-scheduled-sending.md) the scheduled messages.
