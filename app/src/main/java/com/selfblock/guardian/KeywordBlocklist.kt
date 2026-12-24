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
        "xhamster2.com", "pornpics.com", "hentaihaven.xxx",
        "porntrex.com", "pornve.com", "porn00.com", "pornhat.com",
        "sexvid.xxx", "voyeurhit.com", "tubev.sex", "anysex.com",
        "sunporno.com", "pornky.com", "porndoe.com", "pornflip.com",
        "analdin.com", "javhd.com", "jav.guru", "missav.com",
        "jable.tv", "netflav.com", "supjav.com", "141jav.com",
        "sex.com", "adultfriendfinder.com", "ashleymadison.com",
        "fling.com", "benaughty.com", "xcams.com", "cam4.com",
        "streamate.com", "imlive.com", "skyprivate.com", "jerkmate.com",
        "dirtyroulette.com", "chatroulette.com", "omegle.com",
        "eros.com", "tryst.link", "slixa.com", "backpage.com",
        "bedpage.com", "skipgames.com", "listcrawler.eu",
        "xhamster.desi", "desiporn.com", "indianporn.com",
        "banglaporn.com", "bdporn.com", "desixxx.com", "hottywood.com",
        "ullu.app", "ullu.com", "altbalaji.com", "primeplay.app",
        "mojflix.com", "rabbitmovies.com", "feneo.com", "fliz.app",
        "hunters.app", "unext.in", "kissmanga.com", "nhentai.net",
        "hentai2read.com", "hanime.tv", "rule34video.com",
        "gelbooru.com", "danbooru.donmai.us", "sankakucomplex.com",
        "literotica.com", "sexstories.com", "asstr.org",
        "chotigolpo.com", "banglachoti.com", "chotigolpo.xyz"
    )

    val KEYWORDS: Set<String> = setOf(
        // English core (case/masking handled by normalization below)
        "porn", "pornography", "pornhub", "porn video", "porn movie",
        "porn site", "porn star", "pornstar", "xxx", "xxx video",
        "xxx movie", "xxx photo", "xxx clip", "nsfw", "hentai",
        "fapello", "nude", "nudes", "nude pic", "nude photo",
        "nude video", "naked", "naked video", "naked photo",
        "sex", "sex video", "sex tape", "sex clip", "sex cam",
        "sex chat", "sex story", "sex stories", "sex scene",
        "adult video", "adult site", "adult content", "adult film",
        "adult movie", "18+ video", "18+ movie", "blue film",
        "cam girl", "camgirl", "webcam sex", "live sex", "live porn",
        "escort", "escort service", "call girl", "callgirl",
        "prostitute", "stripper", "strip video", "strip cam",
        "fetish", "fetish video", "blowjob", "handjob", "anal",
        "anal sex", "oral sex", "milf", "milf video", "pov porn",
        "erotic", "erotic video", "erotic story", "incest",
        "incest story", "hot video leak", "leaked video",
        "mms leaked", "desi mms", "desi porn", "dirty chat",
        "sexting", "cumshot", "creampie", "gangbang", "threesome",
        "lesbian sex", "gay sex", "bdsm", "dick pic", "pussy",
        "boobs", "tits", "big boobs", "hot girl video",
        "sexy video", "sexy photo", "sexy pic", "hot photo",
        "bikini video", "item song hot", "bold web series",
        "web series 18", "ullu web series",
        // Banglish (romanized Bengali)
        "choti golpo", "choti story", "choti video", "choti chobi",
        "bangla choti", "bangla sex", "bangla porn", "desi sex",
        "nengta", "nangta", "lengta", "ulongo", "ulanga",
        "choda", "chudi", "chudachudi", "chudachudir",
        "boda", "laura", "dhon", "putki", "magi", "khanki",
        "jouno", "jounota", "oshil", "oshlil", "nil chobi",
        "jouno video", "jouno golpo", "sex golpo", "adult golpo",
        "hot golpo", "leak video", "mms leak", "viral mms",
        // Bengali script. NOTE: bare "চটি" is NOT listed (sandals);
        // only adult-context compounds. Bare medical/news words
        // (লিঙ্গ, যোনি, স্তন, ধর্ষণ) are only in explicit phrases.
        "অশ্লীল", "নগ্ন", "উলঙ্গ", "ন্যাংটা", "লেংটা",
        "পর্ন", "পর্নো", "পর্ণ", "পর্ণো", "সেক্স", "যৌন",
        "যৌনতা", "যৌন ভিডিও", "যৌন মিলন", "যৌন গল্প",
        "চটি গল্প", "চটি ভিডিও", "চটি ছবি", "বাংলা চটি",
        "সেক্স ভিডিও", "সেক্স চ্যাট", "সেক্স গল্প", "সেক্স ছবি",
        "নীল ছবি", "এডাল্ট ভিডিও", "এডাল্ট ছবি",
        "নগ্ন ছবি", "নগ্ন ভিডিও", "লিক ভিডিও", "এমএমএস লিক",
        "চুদাচুদি", "চোদা", "চুদা", "ভোদা", "ল্যাওড়া",
        "ধোন", "পুটকি", "মাগি", "খানকি", "বেশ্যা", "পতিতা",
        "ধর্ষণের ভিডিও", "রেপ ভিডিও", "হট ভিডিও", "হট ছবি",
        "স্তনের ছবি", "স্তনের ভিডিও", "যোনির ছবি", "লিঙ্গের ছবি"
    )

    /**
     * Normalize for matching:
     * - lowercase (xxx / Xxx / xXx / pOrN all become the same)
     * - strip zero-width chars
     * - Bengali folding: ণ->ন (পর্ণ = পর্ন), ড়->ড, ঢ়->ঢ, য়->য,
     *   long vowels ী->ি, ূ->ু
     * - leetspeak inside tokens that contain a letter:
     *   p0rn->porn, s3x->sex, h3ntai->hentai, @->a, $->s
     */
    fun normalize(raw: String): String {
        var t = raw.lowercase()
        t = t.replace("\u200b", "").replace("\u200c", "").replace("\u200d", "")
            .replace("\ufeff", "")
        t = t.replace('ণ', 'ন')
            .replace("ড়", "ড").replace("ঢ়", "ঢ")
            .replace("য়", "য")
            .replace('ী', 'ি').replace('ূ', 'ু')
        t = t.replace(Regex("[^\\s]+")) { m ->
            val tok = m.value
            if (tok.any { it.isLetter() }) {
                tok.map { c ->
                    when (c) {
                        '0' -> 'o'; '1' -> 'i'; '3' -> 'e'; '4' -> 'a'
                        '5' -> 's'; '7' -> 't'; '@' -> 'a'; '$' -> 's'
                        else -> c
                    }
                }.joinToString("")
            } else tok
        }
        return t
    }

    // Strong terms: substring match is safe (rarely inside innocent
    // words). Short ambiguous ones (sex, xxx, anal, milf...) are NOT
    // here: they need word boundaries so Essex / XXXL do not block.
    private val STRONG: List<String> by lazy {
        (DOMAINS + KEYWORDS.filter {
            it.contains(' ') || it.length >= 5 || it.any { c -> c.code > 127 }
        } + listOf("porn", "pornhub", "xvideos", "xnxx", "xhamster",
            "onlyfans", "brazzers", "chaturbate", "stripchat", "hentai",
            "blowjob", "handjob", "camgirl", "pornography", "sexting",
            "fapello", "redtube", "youporn", "spankbang", "livejasmin",
            "motherless", "rule34", "e-hentai", "naked", "erotic",
            "incest", "fetish", "escort", "cumshot", "creampie",
            "gangbang", "threesome", "stripper", "prostitute"))
            .map { normalize(it) }.distinct()
    }

    // Short/ambiguous terms: word boundaries required.
    private val BOUNDARY_TERMS: List<String> by lazy {
        KEYWORDS.filter {
            !it.contains(' ') && it.length < 5 && it.all { c -> c.code <= 127 }
        }.map { normalize(it) }.distinct()
    }
    private val BOUNDARY: List<Pair<String, Regex>> by lazy {
        BOUNDARY_TERMS.map { term ->
            term to Regex(
                "(?<![\\p{L}\\p{N}])" + Regex.escape(term) + "(?![\\p{L}\\p{N}])")
        }
    }

    // Phrases with flexible separators: "sex-video", "sex_video",
    // "sex.video", "choti  golpo" all match "sex video" etc.
    private val PHRASES: List<Pair<String, Regex>> by lazy {
        KEYWORDS.filter { it.contains(' ') }.map { normalize(it) }.distinct()
            .map { phrase ->
                phrase to Regex(
                    phrase.split(' ').joinToString("[^\\p{L}\\p{N}]+") {
                        Regex.escape(it)
                    })
            }
    }

    // Spaced/separated single letters: p o r n, p.o.r.n, s e x, x x x.
    // A separator is REQUIRED between letters and word boundaries are
    // required at both ends, so ordinary sentences cannot match.
    private val SPACED: List<Pair<String, Regex>> by lazy {
        listOf("porn", "sex", "nude", "xxx", "hentai", "naked", "nsfw")
            .map { w ->
                w to Regex(
                    "(?<![\\p{L}\\p{N}])" +
                        w.toCharArray().joinToString("[^\\p{L}\\p{N}]{1,3}") {
                            Regex.escape(it.toString())
                        } +
                        "(?![\\p{L}\\p{N}])")
            }
    }

    // Words a masked token (po*rn, p**n, s*x, se**) can stand for.
    private val MASKABLE: List<String> by lazy {
        (STRONG.filter { !it.contains(' ') && !it.contains('.') } +
            BOUNDARY_TERMS).distinct()
    }

    /**
     * Returns the matched term (canonical form, for the block
     * notification/overlay), or null if nothing blocked is present.
     * Handles case variations, leetspeak, separator masking
     * (p.o.r.n, p_o_r_n, po*rn), star masking (p**n, s*x) and
     * Bengali variants (পর্নো / পর্ণ / পর্ন).
     */
    fun matchedTerm(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val text = normalize(raw)

        for (term in STRONG) {
            if (text.contains(term)) return term
        }
        for ((term, regex) in PHRASES) {
            if (regex.containsMatchIn(text)) return term
        }
        for ((term, regex) in BOUNDARY) {
            if (regex.containsMatchIn(text)) return term
        }
        if (text.length <= 600) {
            for ((term, regex) in SPACED) {
                if (regex.containsMatchIn(text)) return term
            }
        }
        // Per-token checks: separators/stars inside a single token.
        // "po*rn" -> core "porn", "p.o.r.n" -> "porn",
        // "p**n" / "s*x" -> star-wildcard match against maskable words.
        for (token in text.split(Regex("\\s+"))) {
            if (token.length < 3) continue
            val core = token.filter { it.isLetterOrDigit() }
            if (core.length >= 3) {
                for (term in MASKABLE) {
                    if (core == term) return term
                    if (term.length >= 4 && core.contains(term)) return term
                }
            }
            if (token.contains('*')) {
                val masked = token.trim { !it.isLetterOrDigit() && it != '*' }
                if (masked.length >= 3 && masked.any { it.isLetter() }) {
                    for (term in MASKABLE) {
                        if (starMatches(masked, term)) return term
                    }
                }
            }
        }
        return null
    }

    /** "p**n" matches "porn", "s*x" matches "sex", "se**" matches "sex". */
    private fun starMatches(masked: String, term: String): Boolean {
        if (masked.length < term.length - 1) return false
        val pattern = masked.split('*').joinToString(".*") { Regex.escape(it) }
        return Regex("^$pattern$").matches(term)
    }

    /** Match user-supplied custom entries with the same robustness. */
    fun matchedCustomTerm(raw: String?, entries: Collection<String>): String? {
        if (raw.isNullOrBlank() || entries.isEmpty()) return null
        val text = normalize(raw)
        for (entry in entries) {
            val term = normalize(entry.trim())
            if (term.isEmpty()) continue
            if (text.contains(term)) return entry
            // separator-flexible phrase / spaced / masked forms
            val probe = matchedTerm(raw)
            if (probe != null && normalize(probe) == term) return entry
            for (token in text.split(Regex("\\s+"))) {
                val core = token.filter { it.isLetterOrDigit() }
                if (core == term.filter { it.isLetterOrDigit() } &&
                    core.length >= 3) return entry
                if (token.contains('*') &&
                    starMatches(token.trim { !it.isLetterOrDigit() && it != '*' }, term)) {
                    return entry
                }
            }
        }
        return null
    }

    fun textContainsBlockedTerm(raw: String?): Boolean =
        matchedTerm(raw) != null
}
