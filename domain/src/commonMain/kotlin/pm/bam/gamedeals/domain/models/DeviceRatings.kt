package pm.bam.gamedeals.domain.models

import androidx.compose.runtime.Immutable

/**
 * Valve's devices the app shows compatibility ratings for (the Steam Deck and Linux feature). The user picks from
 * [PlayDevice], which leaves out the Steam Frame: it is shown on the game page only for now, since Valve hasn't tested most
 * games on it yet.
 */
enum class ValveDevice {
    SteamDeck,

    /** Other handhelds and PCs running SteamOS, and Linux PCs, which run Windows games the same way (Proton). */
    SteamOsLinux,
    SteamMachine,
    SteamFrame,
}

/**
 * Valve's rating of a game on one device. On SteamOS / Linux Valve's top tier is called "Compatible"; it arrives as
 * [Playable], since Valve never rates SteamOS games "Verified".
 */
enum class DeviceRating {
    /** Valve hasn't tested the game on this device, or the game isn't on Steam. */
    NotTested,
    Unsupported,
    Playable,
    Verified;

    /** Verified or Playable: the game runs on the device, by Valve's word. */
    val works: Boolean get() = this == Playable || this == Verified

    companion object {
        /** Valve's code as the Worker serves it: 1 Unsupported, 2 Playable (Compatible), 3 Verified, else not tested. */
        fun fromCode(code: Int): DeviceRating = when (code) {
            1 -> Unsupported
            2 -> Playable
            3 -> Verified
            else -> NotTested
        }
    }
}

/**
 * One game's ratings on every [ValveDevice], from the Game Deals Worker's copy of Valve's data
 * (`store/site/device-ratings.mjs`).
 */
@Immutable
data class DeviceRatings(
    val deck: DeviceRating,
    val steamOs: DeviceRating,
    val machine: DeviceRating,
    val frame: DeviceRating,
    /** The game has a native Linux build. A plain fact: it doesn't mean it works (Valve may still rate it Unsupported). */
    val nativeLinux: Boolean = false,
    /** A DLC, rated by the game it belongs to (Valve doesn't rate DLC). */
    val fromBaseGame: Boolean = false,
    /** Steam lists a Mac version. False also means "not known yet": the Worker's older ratings don't carry it. */
    val mac: Boolean = false,
) {
    fun ratingFor(device: ValveDevice): DeviceRating = when (device) {
        ValveDevice.SteamDeck -> deck
        ValveDevice.SteamOsLinux -> steamOs
        ValveDevice.SteamMachine -> machine
        ValveDevice.SteamFrame -> frame
    }

    /** A compact form for the phone's cache: one digit per device in [ValveDevice] order, then L, B and M flags. */
    fun encode(): String = buildString {
        ValveDevice.entries.forEach { append(ratingFor(it).ordinal) }
        append(if (nativeLinux) 'L' else '-')
        append(if (fromBaseGame) 'B' else '-')
        append(if (mac) 'M' else '-')
    }

    companion object {
        /** Reads [encode]'s form, also as saved before the M flag was added; null for anything else. */
        fun decode(encoded: String): DeviceRatings? {
            if (encoded.length !in ValveDevice.entries.size + 2..ValveDevice.entries.size + 3) return null
            val ratings = encoded.take(ValveDevice.entries.size).map { digit ->
                DeviceRating.entries.getOrNull(digit - '0') ?: return null
            }
            val linux = encoded[ValveDevice.entries.size]
            val base = encoded[ValveDevice.entries.size + 1]
            val mac = encoded.getOrElse(ValveDevice.entries.size + 2) { '-' }
            if (linux !in "L-" || base !in "B-" || mac !in "M-") return null
            return DeviceRatings(ratings[0], ratings[1], ratings[2], ratings[3], nativeLinux = linux == 'L', fromBaseGame = base == 'B', mac = mac == 'M')
        }
    }
}

/** One of Valve's checks behind a game's Steam Deck rating, as shown on Steam's store page. */
@Immutable
data class DeviceCheck(
    /** Steam's name for the check, without its prefix, e.g. "DefaultConfigurationIsPerformant". */
    val token: String,
    /** Steam's display type. As seen: 4 passed, 3 a note, 2 failed, 1 information. */
    val type: Int,
) {
    val failed: Boolean get() = type == 2
    val passed: Boolean get() = type == 4
}

/** Valve's checks behind a game's Steam Deck rating; [fromBaseGame] for a DLC checked through its game. */
@Immutable
data class DeviceChecks(val items: List<DeviceCheck>, val fromBaseGame: Boolean = false)
