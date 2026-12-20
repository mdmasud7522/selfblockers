package com.selfblock.guardian

object KeywordBlocklist {

    val DOMAINS: Set<String> = setOf(
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com",
        "redtube.com", "youporn.com", "tube8.com", "spankbang.com",
        "brazzers.com", "onlyfans.com", "chaturbate.com", "livejasmin.com",
        "stripchat.com", "motherless.com", "rule34.xxx", "e-hentai.org",
        "fapello.com", "thothub.com", "fuq.com", "eporner.com",
        "porntube.com", "youjizz.com", "tnaflix.com", "xxxbunker.com",
        "4tube.com", "beeg.com", "txxx.com", "hqporner.com", "pornone.com",
        "porndig.com", "camsoda.com", "bongacams.com", "myfreecams.com",
        "xhamster2.com", "pornpics.com", "hentaihaven.xxx"
    )

    val KEYWORDS: Set<String> = setOf(
        "porn", "pornography", "pornhub", "xxx video", "xxx movie", "nsfw",
        "hentai", "fapello", "nude", "nudes", "naked video", "naked photo",
        "sex video", "sex tape", "sex clip", "sex cam", "adult video",
        "adult site", "adult content", "18+ video", "18+ movie",
        "cam girl", "camgirl", "webcam sex", "live sex", "live porn",
        "escort service", "fetish video", "blowjob", "handjob", "anal sex",
        "milf video", "pov porn", "xxx photo", "nude pic", "nude photo",
        "strip video", "strip cam", "erotic video", "erotic story",
        "incest story", "hot video leak", "leaked video", "mms leaked",
        "desi mms", "desi porn", "sex chat", "dirty chat", "sexting",
        // NOTE: bare "চটি" / "choti" is NOT listed: it is the everyday
        // word for sandals, so it blocked sandal shopping searches.
        // Only adult-context phrases below block; every other adult
        // term is unchanged, so detection is not weakened elsewhere.
        "অশ্লীল", "নগ্ন", "যৌন ভিডিও", "চটি গল্প", "চটি ভিডিও", "চটি ছবি",
        "choti golpo", "choti story", "choti video", "সেক্স ভিডিও",
        "পর্ন", "পর্নো", "নীল ছবি", "ন্যাংটা", "যৌনতা", "যৌন মিলন",
        "চুদাচুদি", "চোদা", "ভোদা", "ল্যাওড়া", "মাগি", "খানকি",
        "সেক্স চ্যাট", "সেক্স গল্প", "যৌন গল্প", "এডাল্ট ভিডিও",
        "নগ্ন ছবি", "নগ্ন ভিডিও", "লিক ভিডিও", "এমএমএস লিক"
    )

    /** Normalize for matching: lowercase, strip zero-width chars, fold common leetspeak. */
    fun normalize(raw: String): String {
        var t = raw.lowercase()
        t = t.replace("\u200b", "").replace("\u200c", "").replace("\u200d", "")
            .replace("\ufeff", "")
        // leetspeak folds only inside words containing letters
        t = t.replace("p0rn", "porn").replace("s3x", "sex").replace("xxx", "xxx")
            .replace("nudez", "nudes").replace("h3ntai", "hentai")
        return t
    }

    // Strong terms: substring match is safe (they rarely occur inside innocent words).
    private val STRONG: List<String> by lazy {
        (DOMAINS + KEYWORDS.filter { it.contains(' ') || it.length >= 6 || it.any { c -> c.code > 127 } } +
            listOf("pornhub", "xvideos", "xnxx", "xhamster", "onlyfans", "brazzers",
                "chaturbate", "stripchat", "hentai", "blowjob", "handjob", "camgirl",
                "pornography", "sexting", "fapello", "redtube", "youporn", "spankbang",
                "livejasmin", "motherless", "rule34", "e-hentai", "blue film",
                "adult film", "porn video", "porn site", "xxx")).map { normalize(it) }
    }
    // Short/ambiguous terms: require word boundaries to avoid false positives
    // (e.g. "nude" in a makeup shade name still blocks, but "denuded" does not).
    private val BOUNDARY: List<Regex> by lazy {
        KEYWORDS.filter { !it.contains(' ') && it.length < 6 && it.all { c -> c.code <= 127 } }
            .map { Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(normalize(it)) + "(?![\\p{L}\\p{N}])") }
    }
    // Separator-obfuscated strong words: p.o.r.n, p o r n, p-o-r-n, s e x
    private val OBFUSCATED = listOf("porn", "sex", "nude", "xxx", "hentai").map { w ->
        Regex(w.toCharArray().joinToString("[^\\p{L}\\p{N}]{1,2}") { Regex.escape(it.toString()) })
    }

    fun textContainsBlockedTerm(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val text = normalize(raw)
        if (STRONG.any { text.contains(it) }) return true
        if (BOUNDARY.any { it.containsMatchIn(text) }) return true
        // Only run obfuscation check on reasonably short text (titles/URLs/searches)
        if (text.length <= 400 && OBFUSCATED.any { it.containsMatchIn(text) }) return true
        return false
    }
}
