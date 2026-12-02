package pm.bam.gamedeals.common.favicon

class FaviconResolverImpl : FaviconResolver {

    override fun resolve(siteUrl: String): FaviconRef {
        val host = hostOf(siteUrl)
        val brandKey = host?.let { brandKeyOf(it) }
        val url = brandFaviconUrls[brandKey] ?: host?.let { "https://$it/favicon.ico" }
        return FaviconRef(url = url, cacheKey = brandKey)
    }

    private fun hostOf(url: String): String? = url
        .substringAfter("://", missingDelimiterValue = "")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .takeIf { it.isNotBlank() }

    // Brand keys dedup the Coil cache across subdomain variants of the same brand. IGDB stores
    // publisher-supplied URLs verbatim, so different games hit different hosts (epicgames.com,
    // store.epicgames.com, www.epicgames.com, …) — without a brand-shared key each variant is
    // fetched and cached independently, producing the "Epic icon shows for some games but not
    // others" UX visible before this normalisation.
    private fun brandKeyOf(host: String): String? {
        val h = host.lowercase().substringBefore(':')
        // The domain itself or a subdomain of it: a plain "contains" gave roblox.com and netflix.com the X icon.
        fun on(vararg domains: String) = domains.any { h == it || h.endsWith(".$it") }
        return when {
            on("epicgames.com") -> "brand:epicgames"
            on("steampowered.com", "steamcommunity.com") -> "brand:steam"
            on("xbox.com") -> "brand:xbox"
            on("playstation.com") -> "brand:playstation"
            on("nintendo.com") -> "brand:nintendo"
            on("gog.com") -> "brand:gog"
            on("youtube.com") -> "brand:youtube"
            on("twitch.tv") -> "brand:twitch"
            on("x.com", "twitter.com") -> "brand:x"
            on("facebook.com") -> "brand:facebook"
            on("instagram.com") -> "brand:instagram"
            on("reddit.com") -> "brand:reddit"
            on("wikipedia.org") -> "brand:wikipedia"
            on("itch.io") -> "brand:itch"
            on("bsky.app") -> "brand:bluesky"
            else -> null
        }
    }

    // Canonical favicon URLs for brands whose IGDB-stored URLs vary across games. Empirically
    // discovered via the FaviconProbe diagnostic — e.g. `epicgames.com/favicon.ico` returns a
    // real 48x48 image while `store.epicgames.com/favicon.ico` returns bytes that won't decode.
    // Most entries are the brand's `/favicon.ico`; a few point at a static-asset path where the
    // brand serves no root favicon (Bluesky's `bsky.app/favicon.ico` 404s, but its bundled
    // `apple-touch-icon.png` is a real 180x180 image).
    //
    // Brands left to the label-only fallback: Discord (every favicon variant fails to decode) and
    // Wikia/Fandom (its favicon is Cloudflare bot-blocked — a programmatic client gets a 403 HTML
    // body, never an image). A bundled drawable (à la StoreLogos) is the only way to show Fandom's
    // mark; until such an asset ships, its links render label-only.
    private companion object {
        private val brandFaviconUrls: Map<String, String> = mapOf(
            "brand:epicgames" to "https://epicgames.com/favicon.ico",
            "brand:steam" to "https://store.steampowered.com/favicon.ico",
            "brand:xbox" to "https://www.xbox.com/favicon.ico",
            "brand:playstation" to "https://store.playstation.com/favicon.ico",
            "brand:nintendo" to "https://www.nintendo.com/favicon.ico",
            "brand:gog" to "https://www.gog.com/favicon.ico",
            "brand:youtube" to "https://www.youtube.com/favicon.ico",
            "brand:twitch" to "https://www.twitch.tv/favicon.ico",
            "brand:x" to "https://x.com/favicon.ico",
            "brand:facebook" to "https://www.facebook.com/favicon.ico",
            "brand:instagram" to "https://www.instagram.com/favicon.ico",
            "brand:reddit" to "https://www.reddit.com/favicon.ico",
            "brand:wikipedia" to "https://en.wikipedia.org/favicon.ico",
            "brand:itch" to "https://itch.io/favicon.ico",
            "brand:bluesky" to "https://bsky.app/static/apple-touch-icon.png",
        )
    }
}
