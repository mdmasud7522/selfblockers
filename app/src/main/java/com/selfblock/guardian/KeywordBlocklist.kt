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
        "cum", "cock", "ass", "tit", "dick", "penis", "orgasm",
        "fuck", "fucking", "fucker", "motherfucker", "fucked",
        "bitch", "whore", "slut", "dildo", "masturbate",
        "masturbation", "deepthroat", "pussies", "bastard",
        "coitus", "erotica",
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
        "boda", "bhoda", "voda", "gud", "laura", "dhon", "putki", "magi", "khanki",
        "hoga", "chudir", "magi choda",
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
        "চুদি", "চুদির", "খানকির", "মাগির",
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
        // Leetspeak ONLY in mostly-letter tokens with 1-2 digit
        // substitutions (p0rn, s3x). A metadata token like
        // "455.23mb" must never become letters: the old rule
        // turned it into "ass.2emb", extension stripping then
        // left a bare "ass" and PLAYit blocked for a file size.
        // Per alphanumeric chunk, not per whitespace token:
        // "cortex-a55" as one token has 7 letters and 2 subs, so
        // 55->ss manufactured "cortex-ass" from a CPU spec.
        // Chunk "a55" has a single letter and never converts;
        // "p0rn"/"s3x" chunks still do.
        t = t.replace(Regex("[\\p{L}\\p{N}@$]+")) { m ->
            val tok = m.value
            val letters = tok.count { it.isLetter() }
            val subs = tok.count { it in "013457@$" }
            if (letters >= 2 && subs in 1..2 && letters > subs) {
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

    // Innocent words/phrases whose meaning is completely different
    // even though they contain a blocked fragment (analysis/anal,
    // sextant/sex, cockpit/cock, assassin/ass, peninsula/penis) or
    // are plain medical/ordinary terms the user listed (climax,
    // intercourse, erection, copulation...). These are stripped
    // from the text before matching, so "analysis" never blocks
    // but "analysis sex" still blocks on "sex", and "cum laude"
    // never blocks but a lone "cum" still does.
    // Regression allow-list (must NOT block): analysis, sextant,
    // sexagenarian, cum laude, cumulus, cockpit, cockatoo, dicker,
    // titmouse, assassin, assembly, organism, peninsula,
    // octogenarian, magnum opus, coitus-free, climax, ejaculate,
    // intercourse, erection, pubic, nymph, orgasmic,
    // erection-free, mastication, copulation, class, classic,
    // grass, pass, hello, shell, cucumber, document, Sussex,
    // Middlesex, sexton, titanic, title, constitution, Scunthorpe,
    // canal, magic, Essex, XXXL, চটি জুতা.
    // Regression block-list (must block): sex, xXx, POrN, po*rn,
    // p**n, s*x, p.o.r.n, p0rn, s3x, anal, cum, cock, ass, tit,
    // dick, penis, orgasm, coitus, porn, xxx, nude, hentai, পর্নো,
    // পর্ণ, sex video, bangla sex, চটি গল্প, sex video.mp4.
    // Regression metadata (must NOT block): 540p | 455.23MB,
    // 540p | 457MB, 720p | 9.23MB, 360p | 239.83MB,
    // 5_6183530537072726656.mp4, 02:07:44, 747.92MB,
    // screen-20261225-181934.mp4, PLAYit, Google,
    // Octa-core (2x2.2 GHz Cortex-A76 & 6x2.0 GHz Cortex-A55),
    // গুদাম, বালক, বালিশ, বালি.
    // Regression block additions: fuck, fucking, গুদ, ভুদা,
    // ভোদা, চুদি, visible পর্ন line. Light joking words
    // friends use in group chat (বাল, নুনু, bal, nunu) are
    // deliberately NOT blocked (user, 2026-12-27).
    private val ALLOWLIST: List<String> = listOf(
        "analysis", "sextant", "sexagenarian", "cum laude",
        "cumulus", "cockpit", "cockatoo", "dicker", "titmouse",
        "assassin", "assembly", "organism", "peninsula",
        "octogenarian", "magnum opus", "coitus-free", "climax",
        "ejaculate", "intercourse", "erection", "pubic", "nymph",
        "orgasmic", "erection-free", "mastication", "copulation",
        "class", "classic", "grass", "pass", "hello", "shell",
        "cucumber", "document", "sussex", "middlesex", "sexton",
        "titanic", "title", "constitution", "scunthorpe", "canal",
        "magic", "magician", "imagine", "essex", "analyst",
        "password", "passcode", "assistant", "ass subtitle",
        "subtitle ass", "ass format",
        "analytics", "analogy", "banal", "penal", "cocktail",
        "peacock"
    )
    private val ALLOW_REGEX: List<Pair<String, Regex>> by lazy {
        ALLOWLIST.sortedByDescending { it.length }.map { entry ->
            val parts = normalize(entry).split(Regex("[\\s-]+"))
            parts.first() to Regex(
                "(?<![\\p{L}\\p{N}])" +
                    parts.joinToString("[^\\p{L}\\p{N}]+") { Regex.escape(it) } +
                    "(?![\\p{L}\\p{N}])")
        }
    }

    // Video/file metadata is never a keyword: quality (540p,
    // 720p, 4k), sizes (455.23MB, 747.92MB, 9.23MB), durations
    // (02:07:44), dates, resolutions, percentages and long
    // numeric filename IDs (5_6183530537072726656.mp4,
    // screen-20261225-181934.mp4). Visible filename WORDS stay
    // scannable: "sex video.mp4" still blocks, the ID does not.
    // "18" / "18+" are kept: they are part of real phrases
    // ("18+ video", "web series 18").
    private fun stripMetadata(text: String): String {
        var t = text
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])\\d{1,2}:\\d{2}(?::\\d{2})?(?![\\p{L}\\p{N}])"), " ")
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}(?![\\p{L}\\p{N}])"), " ")
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}(?![\\p{L}\\p{N}])"), " ")
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])\\d+(?:\\.\\d+)?\\s*(?:kb|mb|gb|tb|bytes?|p|k|%)(?![\\p{L}\\p{N}])"), " ")
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])\\d+\\s*[x\u00d7]\\s*\\d+(?![\\p{L}\\p{N}])"), " ")
        // Hardware model/spec codes are never keywords:
        // Cortex-A55, Cortex-A76, 2.2 GHz, Octa-core specs.
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])[a-z]\\d{2,4}(?![\\p{L}\\p{N}])"), " ")
        t = t.replace(
            Regex("(?<![\\p{L}\\p{N}])\\d+(?:\\.\\d+)?\\s*(?:ghz|mhz|khz|hz|mah|mp|nm)(?![\\p{L}\\p{N}])"), " ")
        // Long digit runs inside filenames/IDs; words around
        // them stay ("sex-20261225-video" -> "sex video").
        t = t.replace(Regex("\\d{4,}"), " ")
        // Mostly-numeric tokens (540p, 457mb, 53%) never match.
        t = t.replace(Regex("\\S+")) { m ->
            val tok = m.value
            if (tok == "18" || tok.startsWith("18+")) {
                tok
            } else {
                val digits = tok.count { it.isDigit() }
                val letters = tok.count { it.isLetter() }
                if (digits >= 2 && letters <= 2 && digits >= letters) {
                    " "
                } else {
                    tok
                }
            }
        }
        return t
    }

    private fun stripAllowlisted(
        text: String, stripExtensions: Boolean = true
    ): String {
        // File extensions are not words: "subtitle.ass" (the
        // Advanced SubStation subtitle format PLAYit lists),
        // "movie.mp4", any ".ext" suffix on a filename token must
        // never read as a keyword. Domain checks run BEFORE this
        // stripping (stripExtensions=false) so pornhub.com etc.
        // still match as domains.
        var t = stripMetadata(text)
        if (stripExtensions) {
            t = t.replace(
                Regex("\\.[a-z0-9]{2,5}(?![\\p{L}\\p{N}])"), " ")
        }

        for ((first, regex) in ALLOW_REGEX) {
            if (t.contains(first)) t = regex.replace(t, " ")
        }
        return t
    }

    // Unambiguous adult roots: substring match is safe, these do
    // not occur inside innocent words (porn in pornography /
    // pornvideo is meant to block). Every other single keyword
    // needs whole-word boundaries below, so a fragment inside a
    // longer innocent word never blocks.
    private val SUBSTRING_ROOTS: List<String> = listOf(
        "porn", "hentai", "blowjob", "handjob", "cumshot",
        "creampie", "gangbang", "sexting", "pornhub", "xvideos",
        "xnxx", "xhamster", "onlyfans", "brazzers", "chaturbate",
        "stripchat", "fapello", "redtube", "youporn", "spankbang",
        "livejasmin", "rule34", "e-hentai", "camgirl", "callgirl",
        "prostitute", "stripper"
    )

    // Domains need a start boundary so "fling.com" does not match
    // inside "waffling.com"; "www.pornhub.com" still matches
    // because a dot before the domain is allowed.
    private val DOMAIN_REGEX: List<Pair<String, Regex>> by lazy {
        DOMAINS.map { normalize(it) }.distinct().map { domain ->
            domain to Regex(
                "(?<![\\p{L}\\p{N}-])" + Regex.escape(domain) +
                    "(?![\\p{L}\\p{N}])")
        }
    }

    // Bengali single terms: substring, because suffixes attach
    // directly (যৌনতা, নগ্নতা, পর্নোগ্রাফি). No innocent Bengali
    // word contains these as a fragment.
    private val BENGALI_TERMS: List<String> by lazy {
        KEYWORDS.filter {
            !it.contains(' ') && it.any { c -> c.code > 127 }
        }.map { normalize(it) }.distinct()
            .filter { it !in BENGALI_WHOLE_WORDS }
    }

    // Short Bengali terms that must match WHOLE WORD only:
    // substring matching would block innocent words (গুদ inside
    // গুদাম = warehouse, বাল inside বালক/বালিশ/বালি, হোগা,
    // নুনু, ভুদা/ভোদা spelling variants of the same word).
    // Suffix forms listed explicitly where common (গুদে).
    private val BENGALI_WHOLE_WORDS: List<String> = listOf(
        "গুদ", "গুদে", "গুদের", "ভুদা", "ভোদা",
        "ভুদার", "ভোদার", "হোগা", "হোগায়", "চোদা",
        "চোদার", "ল্যাওড়া", "লেওড়া"
    ).map { normalize(it) }.distinct()
    private val BENGALI_WHOLE_REGEX: List<Pair<String, Regex>> by lazy {
        BENGALI_WHOLE_WORDS.map { term ->
            term to Regex(
                "(?<![\\p{L}\\p{M}\\p{N}])" + Regex.escape(term) +
                    "(?![\\p{L}\\p{M}\\p{N}])")
        }
    }

    // Phrases with flexible separators and boundaries at both
    // ends: "sex-video" matches "sex video", but the "sex video"
    // inside "sussex video" does not. Optional plural at the end
    // ("sex videos").
    private val PHRASES: List<Pair<String, Regex>> by lazy {
        KEYWORDS.filter { it.contains(' ') }.map { normalize(it) }.distinct()
            .map { phrase ->
                phrase to Regex(
                    "(?<![\\p{L}\\p{N}])" +
                        phrase.split(' ').joinToString("[^\\p{L}\\p{N}]+") {
                            Regex.escape(it)
                        } +
                        "(?:e?s)?(?![\\p{L}\\p{N}])")
            }
    }

    // All other single keywords: whole word only. "anal" blocks,
    // "analysis"/"canal" do not; "sex" blocks, "sextant"/
    // "Sussex" do not; "magi" blocks, "magic" does not. Longer
    // terms also match their plural (escorts, fetishes).
    private val WORD_TERMS: List<String> by lazy {
        KEYWORDS.filter {
            !it.contains(' ') && it.all { c -> c.code <= 127 }
        }.map { normalize(it) }.distinct()
    }
    private val WORD_REGEX: List<Pair<String, Regex>> by lazy {
        WORD_TERMS.map { term ->
            val plural = if (term.length >= 5) "(?:e?s)?" else ""
            term to Regex(
                "(?<![\\p{L}\\p{N}])" + Regex.escape(term) + plural +
                    "(?![\\p{L}\\p{N}])")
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

    // Words a masked/separated token (po*rn, p**n, s*x, p.o.r.n)
    // can stand for.
    private val MASKABLE: List<String> by lazy {
        (WORD_TERMS + SUBSTRING_ROOTS).distinct()
    }

    // Concatenated compounds still block (sexvideo, nudepic,
    // analvideo, livesex) without reopening fragment matching:
    // the rest of the token must be a known context word, so
    // analysis (anal+ysis), sextant (sex+tant), titmouse
    // (tit+mouse) and magic (magi+c) stay allowed.
    private val COMPOUND_SUFFIX: List<String> = listOf(
        "video", "videos", "pic", "pics", "photo", "photos",
        "clip", "clips", "movie", "movies", "chat", "story",
        "stories", "cam", "tape", "scene", "site", "golpo",
        "chobi", "hub", "star", "tube", "service", "show", "live"
    )
    private val COMPOUND_PREFIX: List<String> = listOf(
        "hot", "sexy", "desi", "bangla", "live", "adult", "free"
    )

    /**
     * Returns the matched term (canonical form, for the block
     * notification/overlay), or null if nothing blocked is present.
     * Handles case variations, leetspeak, separator masking
     * (p.o.r.n, p_o_r_n, po*rn), star masking (p**n, s*x) and
     * Bengali variants (পর্নো / পর্ণ / পর্ন), while innocent words
     * that merely contain a blocked fragment (analysis, sextant,
     * cockpit, assassin...) never block.
     */
    fun matchedTerm(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = normalize(raw)
        if (normalized.contains('.')) {
            val domainText = stripAllowlisted(normalized, false)
            for ((domain, regex) in DOMAIN_REGEX) {
                if (regex.containsMatchIn(domainText)) return domain
            }
        }
        val text = stripAllowlisted(normalized)
        for (term in SUBSTRING_ROOTS) {
            if (text.contains(term)) return term
        }
        for (term in BENGALI_TERMS) {
            if (text.contains(term)) return term
        }
        for ((term, regex) in BENGALI_WHOLE_REGEX) {
            if (regex.containsMatchIn(text)) return term
        }
        for ((term, regex) in PHRASES) {
            if (regex.containsMatchIn(text)) return term
        }
        for ((term, regex) in WORD_REGEX) {
            if (regex.containsMatchIn(text)) return term
        }
        if (text.length <= 600) {
            for ((term, regex) in SPACED) {
                if (regex.containsMatchIn(text)) return term
            }
        }
        // Per-token checks: separators/stars inside a single token.
        // "po*rn" -> core "porn", "p.o.r.n" -> "porn",
        // "p**n" / "s*x" -> star-wildcard match against maskable
        // words. The whole token core must equal the term (or a
        // known compound); a term merely inside a longer token
        // (anal in analysis) does NOT match.
        for (token in text.split(Regex("\\s+"))) {
            if (token.length < 3) continue
            val core = token.filter { it.isLetterOrDigit() }
            if (core.length >= 3) {
                for (term in MASKABLE) {
                    if (core == term) return term
                    for (suffix in COMPOUND_SUFFIX) {
                        if (core == term + suffix) return term
                    }
                    for (prefix in COMPOUND_PREFIX) {
                        if (core == prefix + term) return term
                    }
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
        // At least two real letters: a UI token like "a**" or "s**"
        // (rating stars, required-field marks) must not wildcard-
        // match every term starting with that letter.
        if (masked.count { it.isLetter() } < 2) return false
        if (masked.length < term.length - 1) return false
        val pattern = masked.split('*').joinToString(".*") { Regex.escape(it) }
        return Regex("^$pattern$").matches(term)
    }

    /**
     * Match user-supplied custom entries with the same robustness
     * and the same whole-word rule: a custom "anal" blocks "anal"
     * and "a.n.a.l" but not "analysis".
     */
    fun matchedCustomTerm(raw: String?, entries: Collection<String>): String? {
        if (raw.isNullOrBlank() || entries.isEmpty()) return null
        val normalized = normalize(raw)
        val domainText = stripAllowlisted(normalized, false)
        val text = stripAllowlisted(normalized)
        val probe = matchedTerm(raw)
        for (entry in entries) {
            val term = normalize(entry.trim())
            if (term.isEmpty()) continue
            if (probe != null && normalize(probe) == term) return entry
            val regex = when {
                term.contains('.') && !term.contains(' ') -> Regex(
                    "(?<![\\p{L}\\p{N}-])" + Regex.escape(term) +
                        "(?![\\p{L}\\p{N}])")
                term.contains(' ') -> Regex(
                    "(?<![\\p{L}\\p{N}])" +
                        term.split(' ').joinToString("[^\\p{L}\\p{N}]+") {
                            Regex.escape(it)
                        } + "(?:e?s)?(?![\\p{L}\\p{N}])")
                else -> Regex(
                    "(?<![\\p{L}\\p{N}])" + Regex.escape(term) +
                        (if (term.length >= 5) "(?:e?s)?" else "") +
                        "(?![\\p{L}\\p{N}])")
            }
            if (regex.containsMatchIn(if (term.contains('.')) domainText else text)) return entry
            // spaced letters: a n a l, a.n.a.l
            if (term.length in 3..8 && term.all { it.isLetter() }) {
                val spaced = Regex(
                    "(?<![\\p{L}\\p{N}])" +
                        term.toCharArray().joinToString("[^\\p{L}\\p{N}]{1,3}") {
                            Regex.escape(it.toString())
                        } + "(?![\\p{L}\\p{N}])")
                if (text.length <= 600 && spaced.containsMatchIn(text)) {
                    return entry
                }
            }
            for (token in text.split(Regex("\\s+"))) {
                val core = token.filter { it.isLetterOrDigit() }
                if (core.length >= 3 &&
                    core == term.filter { it.isLetterOrDigit() }) return entry
                if (token.contains('*') &&
                    starMatches(
                        token.trim { !it.isLetterOrDigit() && it != '*' },
                        term)) {
                    return entry
                }
            }
        }
        return null
    }

    fun textContainsBlockedTerm(raw: String?): Boolean =
        matchedTerm(raw) != null
}
