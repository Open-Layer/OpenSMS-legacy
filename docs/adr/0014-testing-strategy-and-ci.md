# 0014 — Testing strategy and CI

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#17](https://github.com/Open-Layer/OpenSMS/issues/17)

## Context

`AGENTS.md` forbids sending real SMS messages during automated tests. Before this decision, CI only ran the governance and secret scanning workflows of the organization.

## Options

- **Emulator in CI.** Closest to a real device, but slower and sometimes unstable.
- **Simulated Android on the JVM.** Fast and stable, but less faithful.

## Decision

**Safeguards against real sends**

1. Only `:core:telephony` can call the SMS and MMS APIs, and a CI check enforces it ([ADR 0004](0004-application-architecture.md)).
2. Tests use a fake transport that records messages instead of sending them.
3. Debug builds use the fake transport by default. Selecting the real one is a visible, deliberate action.
4. Test data uses only fictitious numbers.

**Checks on every pull request**

- Formatting, static analysis and Android Lint.
- Debug and release builds.
- Unit, API contract and security tests on the JVM. The contract tests run the real server with the fake transport and compare it with the OpenAPI document.
- The existing governance and secret scanning workflows.

A small set of tests runs on an emulator, on every pull request or nightly depending on its duration. Third-party actions are pinned by commit.

**Before each release,** a documented manual checklist on real devices covers SMS, MMS, dual SIM and background execution. It uses only numbers owned by the testers.

## Consequences

- CI cannot cover the differences between manufacturers and carriers, so the manual checklist is part of the release process.
- The checks are added to `.github/workflows/ci.yml` together with the project skeleton.

## Supersedes / Superseded by

None.
