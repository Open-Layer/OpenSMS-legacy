# 0002 — License and policy for GPL references

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#5](https://github.com/Open-Layer/OpenSMS/issues/5)

## Context

The repository was public without a license, so nobody could legally reuse it. The two functional references for the project, [Traccar SMS Gateway](https://github.com/traccar/traccar-sms-gateway) and [Fossify Messages](https://github.com/FossifyOrg/Messages), are GPL-3.0. Their code cannot be included in a project distributed under Apache-2.0.

## Options

- **Apache-2.0.** Permissive, with an explicit patent grant. Requires discipline around the GPL references.
- **GPL-3.0.** Would allow adapting code from both references. Reduces adoption in closed products.
- **MIT.** Similar to Apache-2.0, without the patent grant.

## Decision

OpenSMS is licensed under Apache-2.0. The app is an independent implementation, which means that it is not a fork.

**GPL references**

- Allowed: installing the apps, observing their behavior, reading their public documentation and listing features.
- Not allowed: copying, translating or adapting their source code, layouts, strings, icons or other resources. This includes output from AI tools that were given that code as input.
- Contributors state in the pull request when a change was informed by a GPL project.

**Dependencies**

- Accepted: Apache-2.0, MIT, BSD and ISC.
- Case by case, with maintainer approval: MPL-2.0 and LGPL.
- Rejected: GPL, AGPL, and non-commercial or source-available licenses.

Apache-2.0 source code from other projects may be adapted. Its original headers are preserved and its origin is recorded in the `NOTICE` file.

## Consequences

- Anyone can use, modify and redistribute OpenSMS, also in closed products.
- Reviewers must check the origin of adapted code and the license of new dependencies.
- This is not a formal clean-room process, because contributors may have read the reference code.

## Supersedes / Superseded by

[ADR 0027](0027-firebase-requests.md) adds one exception to the dependencies: the proprietary libraries of Google Play services that Firebase needs.
