# 0026 — Main screens and settings of the app

- Status: Accepted
- Date: 2026-12-23
- Related issue: None. The maintainer asked for it and approved the design before the code.

## Context

The settings of OpenSMS were in two places. The ones of the messages were in **Settings**, and the ones of the API were two screens deeper, inside its dashboard. That screen mixed what the API did with what the user can change, and the list of its settings was long and without order. The maintainer found it untidy and not intuitive.

The app has two uses, messages and API, but the only way to the second one was through the settings of the first one.

## Options

- **Keep the screens and only sort the settings.** Fewer changes, but the API stays hidden and its settings far away.
- **A bar with the main screens.** Messages, API and settings are always one touch away. The bar uses space in the list of conversations, also for who does not use the API.
- **The same bar, with the API only if it is on.** It saves that space, but the screens change place, and nobody finds the API before turning it on.

For the shared look of the settings:

- **A module with the common components.** No repeated code, but a new module of the architecture for a few small functions.
- **Repeat them in each module.** Two copies of the group and of its row.

## Decision

- A bar with **Messages**, **API** and **Settings**, always visible in these three screens. The others have a button to go back. From the API and the settings, going back leads to the messages.
- **Settings** has everything that the user can change, in two groups: the messages and the API. Each row shows what the user chose, or what is wrong. The ones of the API open four screens: the connection, the keys and permissions, the SIMs and sending, and the notices to other systems.
- **API** only has what the API did: its address, the SIMs that stopped, the totals and the activity. The user can turn it on from there, with the same warning.
- The controls of [ADR 0006](0006-api-authentication-and-transport.md) do not change: the API is off by default, the phone warns before turning it on and before showing all the SMS, and each key is shown once.
- The app shows the 11 statuses in four groups: waiting, sent, with errors and canceled. Each message still shows its exact status, and the API still filters by it.
- Below the settings, there are links to the terms and conditions and to the privacy policy, in `opensms.app`. [ADR 0013](0013-distribution-and-signing.md) already decided the page of the second one.
- The group and its row are repeated in `:feature:messaging` and `:feature:gateway`. If a third module needs them, they move to a common one, with its own decision.

## Consequences

- To change how a group looks, two files have to change.
- The app can no longer show only the messages with one exact status, such as `UNKNOWN`. The API can.
- The settings read the state of the API, its keys, its SIMs and its webhooks each time that they are visible.
- The links do not work until the website has both pages, so the app must not be published before.

## Supersedes / Superseded by

None.
