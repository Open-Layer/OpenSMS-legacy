package app.opensms.feature.gateway

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class TestClock(
    @Volatile var now: Instant = Instant.parse("2026-01-01T00:00:00Z"),
) : Clock() {
    override fun instant() = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId) = this
}
