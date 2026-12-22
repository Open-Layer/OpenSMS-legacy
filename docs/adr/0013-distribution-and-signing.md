# 0013 — Distribution, signing and release process

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#16](https://github.com/Open-Layer/OpenSMS/issues/16)

## Context

OpenSMS needs a channel for general users and an alternative that does not depend on a single company. Google Play reviews SMS permissions, the handling of user data, access to contacts and `specialUse` services. Android is also introducing developer verification for apps installed from any source ([documentation](https://support.google.com/android-developer-console/answer/16561738?hl=en)).

## Options

- **Signing:** the same key in both channels, or a different key for Google Play.
- **Builds:** CI with maintainer approval, or the computer of a maintainer.

## Decision

- **Channels:** Google Play and GitHub Releases. F-Droid is out of scope for v1.
- **Signing:** the same key in both channels, stored as a protected secret in CI, with an offline backup held by the organization.
- **Releases:** built in CI and authorized by a maintainer. They produce a bundle for Google Play, and a signed APK with checksums for GitHub.
- **Accounts:** the Google Play and Android developer accounts are registered to Grupo EFE, S.A.
- **Website:** a project website at `opensms.app` presents the app and hosts the privacy policy.
- **Early review:** the app is submitted to a Google Play test track before the gateway is complete, to learn the review outcome soon.
- **Versions:** SemVer and Keep a Changelog.

## Consequences

- Users can move between channels without reinstalling or losing their settings.
- Losing the signing key prevents updates to installed apps.
- Google Play may reject the app. Its SMS policy does not mention gateways, and the API does not encrypt traffic ([ADR 0006](0006-api-authentication-and-transport.md)). GitHub Releases would then be the only channel.
- The text of the privacy policy needs approval before the first release.

## Supersedes / Superseded by

None.
