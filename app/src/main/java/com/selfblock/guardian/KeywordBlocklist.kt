package com.selfblock.guardian

object KeywordBlocklist {

    val DOMAINS: Set<String> = setOf(
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com",
        "redtube.com", "youporn.com", "tube8.com", "spankbang.com",
        "brazzers.com", "onlyfans.com", "chaturbate.com", "livejasmin.com",
        "stripchat.com", "motherless.com", "rule34.xxx", "e-hentai.org",
        "fapello.com", "thothub.com"
    )

    val KEYWORDS: Set<String> = setOf(
        "porn", "pornography", "xxx", "nsfw", "hentai", "fapello",
        "nude", "nudes", "naked video", "sex video", "sex tape",
        "adult video", "adult site", "18+ video", "cam girl", "webcam sex",
        "escort service", "fetish video",
        "অশ্লীল", "নগ্ন", "যৌন ভিডিও", "চটি", "সেক্স ভিডিও", "পর্ন"
    )

    fun textContainsBlockedTerm(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val text = raw.lowercase()
        if (DOMAINS.any { text.contains(it) }) return true
        if (KEYWORDS.any { text.lowercase().contains(it.lowercase()) }) return true
        return false
    }
}