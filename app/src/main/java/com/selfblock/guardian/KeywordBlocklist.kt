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
        "অশ্লীল", "নগ্ন", "যৌন ভিডিও", "চটি", "চটি গল্প", "সেক্স ভিডিও",
        "পর্ন", "পর্নো", "নীল ছবি", "ন্যাংটা", "যৌনতা", "যৌন মিলন",
        "চুদাচুদি", "চোদা", "ভোদা", "ল্যাওড়া", "মাগি", "খানকি",
        "সেক্স চ্যাট", "সেক্স গল্প", "যৌন গল্প", "এডাল্ট ভিডিও",
        "নগ্ন ছবি", "নগ্ন ভিডিও", "লিক ভিডিও", "এমএমএস লিক"
    )

    fun textContainsBlockedTerm(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val text = raw.lowercase()
        if (DOMAINS.any { text.contains(it) }) return true
        if (KEYWORDS.any { text.contains(it.lowercase()) }) return true
        return false
    }
}
