# 0025 — Website of the project

- Status: Accepted, partly superseded by [ADR 0028](0028-repository-layout-and-website-hosting.md)
- Date: 2026-12-23
- Related issue: [#48](https://github.com/Open-Layer/OpenSMS/issues/48)

## Context

[ADR 0013](0013-distribution-and-signing.md) decided that a website at `opensms.app` presents the app and has the privacy policy. It did not decide where its code is, or how to build it. The website must be in English and Spanish, and cannot have analytics or trackers of other companies.

## Options

- **Place:** a folder of this repository, or a separate one. In the same one, a change of the app and of what the website says about it can go together.
- **Tool:** plain HTML, or [Astro](https://astro.build). With plain HTML, the two languages repeat the whole page. Astro uses one page with the texts of each language, and the result is also plain HTML.

## Decision

- The website is in `website/`, built with Astro. The result is static files that any web server can publish.
- It has no JavaScript, cookies, forms or files from other servers. Each page has a Content Security Policy that blocks them, also if a proxy adds them. Cloudflare, which has the domain, can add its analytics by default.
- The font of the titles is Roboto Slab, because its license is Apache-2.0. Most of the free fonts use the OFL license, which [ADR 0002](0002-license-and-reference-policy.md) does not include.
- The home page has the official badge of Google Play. It is a brand of Google and not a part of the project, so the license of the project does not cover it.
- The website also has the terms and conditions, because the settings of the app open them, and a page of support, for the address that Google Play shows.
- The published website only has the privacy policy and the terms that a maintainer approved. The first ones are from December 23, 2026.

## Consequences

- The project has a second set of tools, Node.js and npm, with its own check in CI and its own updates.
- Astro installs `sharp`, with a library under LGPL-3.0, and `lightningcss`, under MPL-2.0. They only work during the build. The website does not include them.
- The screenshots must be taken again when the app changes.
- The hosting is not part of this decision.

## Supersedes / Superseded by

Completes [ADR 0013](0013-distribution-and-signing.md). [ADR 0028](0028-repository-layout-and-website-hosting.md) moves the website to `apps/website/` and chooses its hosting.
