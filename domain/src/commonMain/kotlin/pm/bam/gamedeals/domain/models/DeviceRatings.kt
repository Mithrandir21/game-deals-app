package pm.bam.gamedeals.domain.models

import androidx.compose.runtime.Immutable

/**
 * Valve's devices the app shows compatibility ratings for (the Steam Deck and Linux feature). [pickable] devices can go
 * in the user's "My devices" and drive chips and the Deals filter; the Steam Frame is shown on the game page only for
 * now, since Valve hasn't tested most games on it yet.
 */
enum class ValveDevice(val key: String, val pickable: Boolean) {
    SteamDeck("deck", pickable = true),

    /** Other handhelds and PCs running SteamOS, and Linux PCs, which run Windows games the same way (Proton). */
    SteamOsLinux("steamos", pickable = true),
    SteamMachine("machine", pickable = true),
    SteamFrame("frame", pickable = false);

    companion object {
        val pickable: List<ValveDevice> = entries.filter { it.pickable }

        fun fromKey(key: String): ValveDevice? = entries.firstOrNull { it.key == key }
    }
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
) {
    fun ratingFor(device: ValveDevice): DeviceRating = when (device) {
        ValveDevice.SteamDeck -> deck
        ValveDevice.SteamOsLinux -> steamOs
        ValveDevice.SteamMachine -> machine
        ValveDevice.SteamFrame -> frame
    }

    /** Valve rated the game Unsupported on every one of [devices]; false for no devices. */
    fun unsupportedOnAll(devices: Collection<ValveDevice>): Boolean =
        devices.isNotEmpty() && devices.all { ratingFor(it) == DeviceRating.Unsupported }

    /** The [devices] the game works on, in [ValveDevice] order. */
    fun worksOn(devices: Collection<ValveDevice>): List<ValveDevice> =
        ValveDevice.entries.filter { it in devices && ratingFor(it).works }

    /** A compact form for the phone's cache: one digit per device in [ValveDevice] order, then L and B flags. */
    fun encode(): String = buildString {
        ValveDevice.entries.forEach { append(ratingFor(it).ordinal) }
        append(if (nativeLinux) 'L' else '-')
        append(if (fromBaseGame) 'B' else '-')
    }

    companion object {
        /** Reads [encode]'s form; null for anything else. */
        fun decode(encoded: String): DeviceRatings? {
            if (encoded.length != ValveDevice.entries.size + 2) return null
            val ratings = encoded.take(ValveDevice.entries.size).map { digit ->
                DeviceRating.entries.getOrNull(digit - '0') ?: return null
            }
            val linux = encoded[ValveDevice.entries.size]
            val base = encoded[ValveDevice.entries.size + 1]
            if (linux !in "L-" || base !in "B-") return null
            return DeviceRatings(ratings[0], ratings[1], ratings[2], ratings[3], nativeLinux = linux == 'L', fromBaseGame = base == 'B')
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
