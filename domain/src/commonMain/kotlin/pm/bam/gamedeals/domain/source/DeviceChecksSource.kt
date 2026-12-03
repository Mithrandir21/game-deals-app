package pm.bam.gamedeals.domain.source

import pm.bam.gamedeals.domain.models.DeviceChecks

/** The Game Deals Worker's per-game Deck checks (`GET /api/device-checks/v1`). */
interface DeviceChecksSource {
    /** Valve's Deck checks for the ITAD game [gameId]; null when the Worker hasn't checked it. Throws on a failed call. */
    suspend fun fetch(gameId: String): DeviceChecks?
}
