# 0005 — Connectivity model

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#8](https://github.com/Open-Layer/OpenSMS/issues/8)

## Context

Other systems need to reach the gateway. Android restricts long-running services, and starting with Android 17 it also restricts access to the local network:

- For apps that target API 37 or higher, accepting an incoming connection from the local network requires `ACCESS_LOCAL_NETWORK`, a permission that the user can deny or revoke ([documentation](https://developer.android.com/privacy-and-security/local-network-permission)).
- A server that listens continuously needs a foreground service with a declared type. None of the documented types describes a local HTTP server ([service types](https://developer.android.com/develop/background-work/services/fgs/service-types)).
- The `dataSync` type is limited to 6 hours in any 24-hour period on Android 15 and later, and cannot start after a reboot ([timeouts](https://developer.android.com/develop/background-work/services/fgs/timeout)).

## Options

- **API embedded in the phone, local network only.** No infrastructure. Clients outside the network need their own VPN.
- **Self-hosted relay server.** Works from anywhere, but adds a second product to build, secure and operate.
- **Both modes.** Most flexible, with almost twice the work and the attack surface.

## Decision

The REST API runs inside the app and is reachable only from the local network. There is no relay server and no cloud mode.

- **Service:** a foreground service of type `specialUse`, started by the user, with a permanent notification that includes a stop action.
- **Networks:** Wi-Fi and Ethernet. VPN interfaces are an option that is disabled by default. The server never listens on the mobile data interface, and rejects addresses outside the allowed ranges.
- **Port:** 8080 by default, configurable. If it is in use, the app reports it instead of choosing another one silently.
- **Reboot:** automatic start is an option that is disabled by default. The app suggests it to users who set up a dedicated gateway phone.

The HTTP server library is a separate decision, [ADR 0015](0015-http-server-library.md).

## Consequences

- Messages do not pass through any server of the project.
- Google Play reviews the justification for `specialUse`. If it is rejected, the gateway cannot run continuously in that channel.
- Some manufacturers stop background apps aggressively. The app needs a status screen and guidance per device.
- The address of the phone can change, so users need a DHCP reservation or a discovery mechanism.

## Supersedes / Superseded by

[ADR 0027](0027-firebase-requests.md) also accepts requests from the internet, through a project of the user in Firebase. What this document says about the API in the local network still applies.
