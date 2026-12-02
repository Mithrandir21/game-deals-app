package pm.bam.gamedeals.domain.models

import kotlinx.collections.immutable.toImmutableList

/**
 * True in the App Store build. App Store guideline 2.3.10 doesn't allow the iPhone app to mention Google Play,
 * so that build hides Android giveaways (see [withoutGooglePlayContent]) and the Android platform filter.
 */
expect val hidesGooglePlayContent: Boolean

/** The giveaway platforms people can filter by: all of them, or all but Android when [hideGooglePlay] is set. */
fun shownGiveawayPlatforms(hideGooglePlay: Boolean = hidesGooglePlayContent): List<GiveawayPlatform> =
    GiveawayPlatform.entries.filterNot { hideGooglePlay && it == GiveawayPlatform.ANDROID }

private val GooglePlayMention = Regex("""google\s*play|play\s*store|\bandroid\b""", RegexOption.IGNORE_CASE)

/**
 * The giveaways the App Store build may show: drops giveaways that are only for Android or whose text mentions
 * Android or Google Play, and removes Android from the platforms of the rest ("PC, Android, iOS" becomes "PC, iOS").
 */
fun List<Giveaway>.withoutGooglePlayContent(): List<Giveaway> = mapNotNull { giveaway ->
    val androidOnly = giveaway.platforms.isNotEmpty() && giveaway.platforms.all { it == GiveawayPlatform.ANDROID }
    val mentionsGooglePlay = listOf(giveaway.title, giveaway.description, giveaway.instructions)
        .any { GooglePlayMention.containsMatchIn(it) }
    when {
        androidOnly || mentionsGooglePlay -> null
        GiveawayPlatform.ANDROID in giveaway.platforms ->
            giveaway.copy(platforms = giveaway.platforms.filterNot { it == GiveawayPlatform.ANDROID }.toImmutableList())
        else -> giveaway
    }
}

private val GooglePlayLink = Regex("""play\.google\.com""", RegexOption.IGNORE_CASE)

/** Game links the App Store build may show: drops Android store links, which open Google Play. */
fun List<IgdbGame.IgdbWebsite>.withoutGooglePlayLinks(): List<IgdbGame.IgdbWebsite> =
    filterNot { it.category == IgdbGame.IgdbWebsite.Category.Android || GooglePlayLink.containsMatchIn(it.url) }

/** Platform names the App Store build may show on a game page: drops Android. */
fun List<String>.withoutGooglePlayPlatforms(): List<String> = filterNot { GooglePlayMention.containsMatchIn(it) }
