package pm.bam.gamedeals.domain.models

/**
 * What the user can answer to "Where do you play?", in the order the picker lists them.
 *
 * [valve] is the device whose Valve rating answers "does it work there?"; null for the computers, which Valve doesn't rate.
 * Windows PC is only an answer: every game the app lists runs there, so it adds no label and is left out of the filter and
 * the alert notes ([counted]). Mac and Linux PC go by the systems a copy lists ([CopyPlatforms]), and Linux PC also by
 * Valve's SteamOS rating, since both run Windows games through Proton.
 *
 * [key] is saved on the phone: never rename one.
 */
enum class PlayDevice(val key: String, val valve: ValveDevice?) {
    WindowsPc("windows", null),
    Mac("mac", null),
    LinuxPc("linux", null),
    SteamDeck("deck", ValveDevice.SteamDeck),
    SteamMachine("machine", ValveDevice.SteamMachine),
    SteamOs("steamos", ValveDevice.SteamOsLinux);

    /** A computer, offered only while the platform labels are on. */
    val isComputer: Boolean get() = valve == null

    companion object {
        /**
         * The devices offered while the platform labels are off, in the order they have had since 1.8.0: Valve's only, with
         * SteamOS standing for Linux PCs too.
         */
        val valveOnly: List<PlayDevice> = listOf(SteamDeck, SteamOs, SteamMachine)

        fun fromKey(key: String): PlayDevice? = entries.firstOrNull { it.key == key }
    }
}

/** The devices that decide anything: Windows PC doesn't, or a Windows and Steam Deck player would never see a game hidden. */
fun Collection<PlayDevice>.counted(): Set<PlayDevice> = filter { it != PlayDevice.WindowsPc }.toSet()

/** Only Mac counts, so "Works on my devices" can ask IsThereAnyDeal for Mac deals instead of sorting them out here. */
fun Collection<PlayDevice>.isMacOnly(): Boolean = counted() == setOf(PlayDevice.Mac)

/** This copy has a Mac version: the store lists it, or it is the Steam version and Steam lists it. */
fun CopyPlatforms.hasMacVersion(ratings: DeviceRatings?): Boolean = mac || (steam && ratings?.mac == true)

/** This copy has a native Linux version: the store lists it, or it is the Steam version and Steam lists it. */
fun CopyPlatforms.hasLinuxVersion(ratings: DeviceRatings?): Boolean = linux || (steam && ratings?.nativeLinux == true)

/**
 * The game is known not to run on any of [devices], which is what hides it from the Deals tab and marks its alerts.
 *
 * Valve's Unsupported rating is the only "no" there is. A native Linux version overrules it on a Linux PC, and a Mac version
 * keeps the game for a Mac player; a game without one isn't kept for their sake, as nothing says it runs there.
 * False with only Windows PC or Mac picked, and without ratings.
 */
fun DeviceRatings.runsOnNoneOf(devices: Collection<PlayDevice>, copy: CopyPlatforms = CopyPlatforms.Unknown): Boolean {
    val counted = devices.counted()
    if (counted.all { it == PlayDevice.Mac }) return false
    return counted.all { device ->
        when (device) {
            PlayDevice.Mac -> !copy.mac && !mac
            PlayDevice.LinuxPc -> steamOs == DeviceRating.Unsupported && !nativeLinux && !copy.linux
            else -> device.valve?.let { ratingFor(it) == DeviceRating.Unsupported } ?: false
        }
    }
}
