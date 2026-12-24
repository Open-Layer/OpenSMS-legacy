# 0028 — Layout of the repository and hosting of the website

- Status: Accepted
- Date: 2026-12-23
- Related issue: [#48](https://github.com/Open-Layer/OpenSMS/issues/48). The maintainer chose the layout and GitHub Pages.

## Context

The project of Android was in the root of the repository, and the website of [ADR 0025](0025-website.md) in a folder next to its modules. There was no place for the logo or for the page of Google Play. [ADR 0025](0025-website.md) also left the hosting of the website without a decision.

## Decision

| Folder | Content |
|---|---|
| `apps/mobile/` | The Android app. It is a complete Gradle project, with its own `gradlew`. |
| `apps/website/` | The website. |
| `docs/` | The documentation, the contract of the API and the ADRs. |
| `docs/brand/` | The logo and its colors. |
| `docs/play-store/` | The texts and images for Google Play. |

- The root only has the files that GitHub, the editors and the agents look for there, such as the license and `AGENTS.md`.
- `docs/openapi.yaml` stays in the same place, because it is the contract of the project and not only of the app. The published app and the website also have links to `docs/`.
- GitHub Pages publishes the website at `opensms.app`. A workflow does it when `apps/website/` changes in `main`. The DNS of the domain is in Cloudflare.

## Consequences

- The commands of Gradle run in `apps/mobile/`, and the ones of npm in `apps/website/`.
- The paths of the previous ADRs, such as `website/`, are the old ones.
- The open branches need a rebase. Git recognizes the moved files.
- GitHub receives the IP address of each visitor and [keeps it for security](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages), so the privacy policy has to say it.
- The website only works at the root of a domain. The address `open-layer.github.io/OpenSMS` only redirects to it.
- The website is static, so it can move to another server without changes.

## Supersedes / Superseded by

Completes [ADR 0025](0025-website.md), and replaces the folder that it chose.
