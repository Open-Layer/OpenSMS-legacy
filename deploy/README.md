# Deployment and Operations

OpenSMS is an Android app without a server component. It will be distributed through Google Play and GitHub Releases, as described in [ADR 0013](../docs/adr/0013-distribution-and-signing.md). No release is available yet.

Before publishing deployment instructions, document and verify:

- Supported environments, prerequisites and resource requirements.
- Installation and configuration from a clean environment.
- Environment variables and secret management.
- Network exposure, authentication and service health checks.
- Persistent storage, backups and tested restoration.
- Upgrade, migration and rollback procedures.
- Troubleshooting and operational limitations.

Use documented, reproducible procedures. Do not commit real secrets, access production without authorization, or execute destructive operations without explicit approval.

Do not claim that a deployment method is supported until it has been implemented and verified.

## Website

The [website](../website/README.md) is static. `npm ci` and `npm run build`, in `website/`, create the files to publish in `website/dist`. It is not online yet, so no hosting is verified.
