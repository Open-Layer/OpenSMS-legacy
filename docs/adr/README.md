# Architecture Decision Records (ADRs)

Use ADRs to document significant architectural and technical decisions.

## Process

1. Open a decision issue describing the problem, options, trade-offs and recommendation.
2. Obtain maintainer approval before implementing the decision.
3. Record the approved decision in a numbered Markdown file, such as `0001-example-decision.md`.
4. Link the decision issue and related pull requests.
5. Preserve historical ADRs. Supersede an existing decision with a new ADR rather than rewriting its history.

## ADR template

```markdown
# NNNN — Decision title

- Status: Proposed / Accepted / Rejected / Superseded
- Date: YYYY-MM-DD
- Related issue: #N

## Context

Describe the problem, constraints and motivation.

## Options

Describe the alternatives and their trade-offs.

## Decision

Record the selected option and rationale after approval.

## Consequences

Describe benefits, risks, migration implications and limitations.

## Supersedes / Superseded by

Link related ADRs when applicable.
```

## Index

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-product-scope-v1.md) | Product scope and v1 feature set | Accepted, partly superseded by 0020 and 0024 |
| [0002](0002-license-and-reference-policy.md) | License and policy for GPL references | Accepted |
| [0003](0003-android-technology-stack.md) | Android technology stack | Accepted |
| [0004](0004-application-architecture.md) | Application architecture and module boundaries | Accepted |
| [0005](0005-connectivity-model.md) | Connectivity model | Accepted, partly superseded by 0027 |
| [0006](0006-api-authentication-and-transport.md) | API authentication and transport security | Accepted, partly superseded by 0022 |
| [0007](0007-rest-api-contract-v1.md) | REST API contract (v1) | Accepted, partly superseded by 0020 |
| [0008](0008-outbound-queue-and-delivery-status.md) | Outbound queue, retries, idempotency and delivery status | Accepted, partly superseded by 0020 |
| [0009](0009-webhooks.md) | Webhooks for delivery status and incoming messages | Accepted, partly superseded by 0023 |
| [0010](0010-persistence-and-data-protection.md) | Persistence and data protection | Accepted, partly superseded by 0020 and 0022 |
| [0011](0011-default-sms-role-and-mms.md) | Default messaging role and MMS implementation | Accepted |
| [0012](0012-abuse-prevention-and-rate-limiting.md) | Abuse prevention and rate limiting | Accepted, partly superseded by 0019 |
| [0013](0013-distribution-and-signing.md) | Distribution, signing and release process | Accepted |
| [0014](0014-testing-strategy-and-ci.md) | Testing strategy and CI | Accepted |
| [0015](0015-http-server-library.md) | HTTP server library | Accepted |
| [0016](0016-sms-to-several-people.md) | SMS to several people from the app | Accepted, partly superseded by 0019 |
| [0017](0017-destination-types.md) | Recognizing emergency, short and premium numbers | Accepted, partly superseded by 0020 |
| [0018](0018-history-of-the-api.md) | How the API shows the history | Accepted, partly superseded by 0020 |
| [0019](0019-no-sending-limits.md) | No limits of messages | Accepted |
| [0020](0020-operations-and-bulk-sending.md) | Operations and bulk sending | Accepted |
| [0021](0021-sim-selection.md) | SIM selection | Accepted |
| [0022](0022-api-keys-and-retention.md) | API keys, request limit and retention | Accepted |
| [0023](0023-webhooks-of-the-messages.md) | Webhooks of the messages | Accepted |
| [0024](0024-scheduled-sending.md) | Scheduled sending | Accepted |
| [0025](0025-website.md) | Website of the project | Accepted, partly superseded by 0028 |
| [0026](0026-navigation-and-settings.md) | Main screens and settings of the app | Accepted |
| [0027](0027-firebase-requests.md) | Requests through Firebase | Accepted |
| [0028](0028-repository-layout-and-website-hosting.md) | Layout of the repository and hosting of the website | Accepted |
