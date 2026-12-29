package pm.bam.gamedeals.domain.models

import androidx.compose.runtime.Immutable
import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * What a store says about one copy of a game on sale: the systems it lists, and whether the copy is for Steam (a Steam
 * key, or Steam's own). From IsThereAnyDeal's offers.
 *
 * A system that isn't listed means "not known", never "won't run": many shops list only Windows on Steam keys that also
 * work on Mac and Linux, and Epic lists nothing at all. So the app only ever shows what a copy has.
 *
 * Kept as one number so it fits a single database column; [Unknown] (0) is also what rows saved before this existed read as.
 */
@Immutable
@Serializable
@JvmInline
value class CopyPlatforms(val bits: Int) {
    val mac: Boolean get() = bits and MAC != 0
    val linux: Boolean get() = bits and LINUX != 0

    /** The copy is the Steam version, so Steam's own list of systems applies to it too. */
    val steam: Boolean get() = bits and STEAM != 0

    /** What either copy has, e.g. across every store selling a game. */
    operator fun plus(other: CopyPlatforms): CopyPlatforms = CopyPlatforms(bits or other.bits)

    companion object {
        private const val MAC = 1
        private const val LINUX = 2
        private const val STEAM = 4

        val Unknown = CopyPlatforms(0)

        fun of(mac: Boolean = false, linux: Boolean = false, steam: Boolean = false): CopyPlatforms =
            CopyPlatforms((if (mac) MAC else 0) or (if (linux) LINUX else 0) or (if (steam) STEAM else 0))
    }
}
