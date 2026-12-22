# 0011 — Default messaging role and MMS implementation

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#14](https://github.com/Open-Layer/OpenSMS/issues/14)

## Context

To replace the messaging app, OpenSMS must hold the `ROLE_SMS` role and handle incoming SMS and MMS, compose links and quick replies to calls.

Android can transport MMS, but the app must build and interpret the MMS format itself.

## Options

- **Write the MMS format from scratch.** Full control, at the highest cost.
- **Adapt the code of the Android Open Source Project (AOSP).** Used by Android for years, and published under Apache-2.0.
- **Use a third-party library.** Fastest, if a maintained one with an accepted license exists.

## Decision

- v1 supports MMS completely: sending, receiving and groups.
- The MMS format is based on the AOSP code in [`com/google/android/mms`](https://github.com/aosp-mirror/platform_frameworks_base/tree/main/telephony/common/com/google/android/mms), with attribution. The 25 Java files checked there and in its `pdu` folder carry the Apache-2.0 header. Any other file must be checked before use.
- Code from Fossify Messages and Traccar SMS Gateway cannot be used ([ADR 0002](0002-license-and-reference-policy.md)).
- If the user removes the default role, OpenSMS stops the API, cancels the queued messages, stops the webhooks and shows how to restore the role.
- MMS is the last v1 milestone, including sending MMS through the API.

## Consequences

- The AOSP code uses internal Android classes, so it needs changes to compile inside an app.
- MMS depends on the carrier: size limits, image formats, group behavior and mobile data settings. An emulator cannot validate it.
- The devices and carriers for validation are still to be defined in the related issue.
- Google Play requires the app to stop using SMS permissions when it is no longer the default handler ([policy](https://support.google.com/googleplay/android-developer/answer/10208820?hl=en)).
- From 2027-01-27, Google Play restricts broad access to contacts ([policy preview](https://support.google.com/googleplay/android-developer/answer/16909972)). Showing names in the conversation list needs that access.

## Supersedes / Superseded by

None.
