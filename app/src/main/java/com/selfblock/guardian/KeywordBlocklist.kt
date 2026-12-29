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
        "xxx movie", "xxx photo", "xxx clip", "hentai",
        "fapello", "nudes", "nude pic", "nude photo",
        "nude video", "naked", "naked video", "naked photo",
        "sex", "sex video", "sex tape", "sex clip", "sex cam",
        "sex chat", "sex story", "sex stories", "sex scene",
        "adult video", "adult site", "adult film",
        "adult movie", "18+ video", "18+ movie", "blue film",
        "cam girl", "camgirl", "webcam sex", "live sex", "live porn",
        "escort", "escort service", "call girl", "callgirl",
        "prostitute", "stripper", "strip video", "strip cam",
        "fetish", "fetish video", "blowjob", "handjob",
        "anal sex", "oral sex", "milf", "milf video", "pov porn",
        "erotic", "erotic video", "erotic story", "incest",
        "incest story", "hot video leak", "leaked video",
        "mms leaked", "desi mms", "desi porn", "dirty chat",
        "sexting", "cumshot", "creampie", "gangbang",
        "cum", "cock", "ass", "tit", "dick", "orgasm",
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
        "choda", "chuda", "chudi", "chudachudi", "chudachudir",
        "boda", "bhoda", "voda", "vuda", "gud", "laura", "dhon", "putki", "magi", "khanki",
        "hoga", "chudir", "magi choda",
        "nil chobi",
        "jouno video", "jouno golpo", "sex golpo", "adult golpo",
        "hot golpo", "leak video", "mms leak", "viral mms",
        // Bengali script. NOTE: bare "চটি" is NOT listed (sandals);
        // only adult-context compounds. Bare medical/news words
        // (লিঙ্গ, যোনি, স্তন, ধর্ষণ) are only in explicit phrases.
        "উলঙ্গ", "ন্যাংটা", "লেংটা",
        "পর্ন", "পর্নো", "পর্ণ", "পর্ণো", "সেক্স",
        "যৌন ভিডিও", "যৌন মিলন", "যৌন গল্প",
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
    // p**n, s*x, p.o.r.n, p0rn, s3x, cum, cock, ass, tit,
    // dick, orgasm, coitus, porn, xxx, hentai, পর্নো,
    // পর্ণ, sex video, bangla sex, চটি গল্প, sex video.mp4.
    // Regression metadata (must NOT block): 540p | 455.23MB,
    // 540p | 457MB, 720p | 9.23MB, 360p | 239.83MB,
    // 5_6183530537072726656.mp4, 02:07:44, 747.92MB,
    // screen-20261225-181934.mp4, PLAYit, Google,
    // Octa-core (2x2.2 GHz Cortex-A76 & 6x2.0 GHz Cortex-A55),
    // গুদাম, বালক, বালিশ, বালি.
    // Regression block additions: fuck, fucking, গুদ, ভুদা,
    // ভোদা, চুদি, চুদা, চুদাচুদি, ধন, chuda, vuda, dhon,
    // visible পর্ন line. Allow: ধন্যবাদ, ধনী, ধনুক,
    // পার্সনালি (personally; checked 4.7, does not contain
    // পর্ন -- the Telegram block the user saw was a real পর্ন
    // later in that long message, and the old snippet only
    // showed the first 80 chars, which misled). Light joking words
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
        // ধন (4.7, user-named): whole word ONLY, never a
        // substring -- ধন্যবাদ (thank you), ধনী (rich) and
        // ধনুক (bow) all start with it and must not block.
        // The boundary regex counts combining marks as word
        // characters, so the virama/vowel sign after ধন in
        // those words stops the match.
        "ধন",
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

    // All other single keywords: whole word only. "sex" blocks, "sextant"/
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
        listOf("porn", "sex", "xxx", "hentai", "naked")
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

    // Moral/discussion tier (v4.6): words that appear in religious,
    // moral, news and educational writing about obscenity itself
    // (e.g. "অপ্রয়োজনীয় অশ্লীলতা দূর করার মাধ্যমে ঘরে বরকত
    // ফিরিয়ে আনা" in an Islamic article blocked the whole page).
    // These do NOT block alone in page text. They block only when
    // typed into search/input, or when the same sentence carries
    // adult-seeking context ("অশ্লীল ভিডিও দেখুন"). This is a
    // context rule, not meaning understanding: the app is offline
    // and cannot read a sentence like an AI.
    // Regression allow: অশ্লীলতা দূর করা..., ব্যভিচার হারাম,
    // জিনা থেকে বাঁচুন, যৌন শিক্ষা, পর্ন দেখা হারাম ছেড়ে দাও.
    // Regression block: typed অশ্লীল, অশ্লীল ভিডিও দেখুন,
    // পর্ন ভিডিও ডাউনলোড, fuck, গুদ. Allow: গুদাম.
    private val MORAL_TERMS: List<String> = listOf(
        "অশ্লীলতা", "অশ্লীলতার", "অশ্লীলতায়",
        "যৌনতা", "যৌনতার",
        "oshlil", "oshil", "jouno", "jounota",
        "beybichar",
        "obscenity", "vulgarity", "adultery", "fornication",
        "immorality", "lewdness", "indecency"
    ).map { normalize(it) }.distinct()
    private val MORAL_REGEX: List<Pair<String, Regex>> by lazy {
        MORAL_TERMS.sortedByDescending { it.length }.map { term ->
            term to Regex(
                "(?<![\\p{L}\\p{M}\\p{N}])" + Regex.escape(term) +
                    "(?![\\p{L}\\p{M}\\p{N}])")
        }
    }

    // Adult-seeking context in the same sentence turns a moral
    // word into a block, and overrides any anti/negation wording.
    private val ADULT_CONTEXT_BN: List<String> = listOf(
        "ভিডিও", "ছবি", "ফটো", "দেখুন", "দেখো", "ডাউনলোড",
        "লিংক", "লিঙ্ক", "ওয়েবসাইট", "সাইট", "গল্প", "ক্লিপ",
        "মুভি", "চ্যাট", "লাইভ"
    ).map { normalize(it) }
    private val ADULT_CONTEXT_EN: Regex = Regex(
        "(?<![\\p{L}\\p{N}])(?:video|videos|photo|photos|pic|pics|" +
            "download|watch|link|site|website|online|clip|movie|" +
            "film|golpo|chobi|live|free|hd)(?![\\p{L}\\p{N}])")

    private fun hasAdultContext(sentence: String): Boolean =
        ADULT_CONTEXT_EN.containsMatchIn(sentence) ||
            ADULT_CONTEXT_BN.any { sentence.contains(it) }

    // Anti/negation wording: the sentence speaks AGAINST the thing
    // (হারাম, দূর করা, বর্জন, ছেড়ে দাও, quit, avoid...).
    private val ANTI_BN: List<String> = listOf(
        "হারাম", "দূর", "বর্জন", "ত্যাগ", "ছেড়ে", "ছাড়",
        "নিষেধ", "নিষিদ্ধ", "বাঁচ", "বিরত", "পরিহার", "গুনাহ",
        // 6.0: user's Saved Messages sentences ("পর্ন দেখা ভালো
        // না") blocked -- negation wording was missing here.
        "ভালো না", "ভালো নয়", "উচিত না", "উচিত নয়",
        "বাঁচার উপায়", "ছাড়ার উপায়", "মুক্তির উপায়", "দূরে থাক"
    ).map { normalize(it) }
    private val ANTI_EN: Regex = Regex(
        "(?<![\\p{L}\\p{N}])(?:quit|avoid|stop|prevent|haram|" +
            "forbidden|sin)(?![\\p{L}\\p{N}])")

    private fun hasAntiContext(sentence: String): Boolean =
        ANTI_EN.containsMatchIn(sentence) ||
            ANTI_BN.any { sentence.contains(it) }

    private fun sentenceAround(text: String, start: Int, end: Int): String {
        var from = start
        while (from > 0 && text[from - 1] !in "।.!?\n") from--
        var to = end
        while (to < text.length && text[to] !in "।.!?\n") to++
        return text.substring(from, to)
    }

    /**
     * Suppress পর্ন/porn occurrences inside a clearly anti sentence
     * with no adult-seeking context ("পর্ন দেখা হারাম, ছেড়ে দাও"
     * is moral advice, not seeking). Only the porn word itself is
     * removed; any other explicit word in the sentence still
     * blocks, and domains were already checked before this.
     * "পর্ন ভিডিও ডাউনলোড" has adult context, so it still blocks.
     */
    private fun stripAntiContextPorn(text: String): String {
        if (!text.contains("পর্ন") && !text.contains("porn")) return text
        return text.split(Regex("(?<=[।.!?\\n])")).joinToString("") { part ->
            if (hasAntiContext(part) && !hasAdultContext(part)) {
                // Spelling variant পর্নগ্রাফি (no ো) included (6.0).
                part.replace("পর্নোগ্রাফি", " ").replace("পর্নগ্রাফি", " ")
                    .replace("পর্নো", " ").replace("পর্ন", " ")
                    .replace(Regex("porn\\w*"), " ")
            } else part
        }
    }


    // Positive context (v5.3, user list): exact positive phrases
    // never block, even typed in search ("পর্ন দেখা ভালো নয়",
    // "how to quit porn", "porn charar upay",
    // "অশ্লীল ভিডিও দেখা হারাম"). Only the phrase itself is
    // stripped; any other explicit word beside it still blocks,
    // and forbidden domains are checked before this and always
    // block. Safe context words (হারাম, ছাড়ার উপায়, recovery...)
    // beside a positive subject in the same sentence also pass,
    // UNLESS the sentence carries seeking context (video /
    // ভিডিও / download / ছবি...), which blocks again unless an
    // exact positive phrase covers it.

    private val POSITIVE_PHRASES: List<String> = listOf(
        "পর্ন দেখা ভালো নয়", "পর্ন দেখা উচিত না", "পর্ন দেখা হারাম",
        "পর্ন দেখা গুনাহ", "পর্ন দেখা বন্ধ করুন", "পর্ন দেখব না",
        "পর্ন আমাদের জীবনে ক্ষতি করে", "পর্ন থেকে দূরে থাকুন", "পর্ন থেকে বাঁচার উপায়",
        "পর্নের ক্ষতিকর দিক", "পর্নের কুফল", "পর্নের আসক্তি থেকে মুক্তির উপায়",
        "পর্নো দেখা ভালো নয়", "পর্নো দেখা উচিত না", "পর্নো দেখা হারাম",
        "পর্নো দেখা গুনাহ", "পর্নো দেখা বন্ধ করুন", "পর্নো দেখব না",
        "পর্নো আমাদের জীবনে ক্ষতি করে", "পর্নো থেকে দূরে থাকুন", "পর্নো থেকে বাঁচার উপায়",
        "পর্নোর ক্ষতিকর দিক", "পর্নোর কুফল", "পর্নোর আসক্তি থেকে মুক্তির উপায়",
        "পর্নোগ্রাফি দেখা ভালো নয়", "পর্নোগ্রাফি দেখা উচিত না", "পর্নোগ্রাফি দেখা হারাম",
        "পর্নোগ্রাফি দেখা গুনাহ", "পর্নোগ্রাফি দেখা বন্ধ করুন", "পর্নোগ্রাফি দেখব না",
        "পর্নোগ্রাফি আমাদের জীবনে ক্ষতি করে", "পর্নোগ্রাফি থেকে দূরে থাকুন", "পর্নোগ্রাফি থেকে বাঁচার উপায়",
        "পর্নোগ্রাফির ক্ষতিকর দিক", "পর্নোগ্রাফির কুফল", "পর্নোগ্রাফির আসক্তি থেকে মুক্তির উপায়",
        "নীল ছবি দেখা ভালো নয়", "নীল ছবি দেখা উচিত না", "নীল ছবি দেখা হারাম",
        "নীল ছবি দেখা গুনাহ", "নীল ছবি দেখা বন্ধ করুন", "নীল ছবি দেখব না",
        "নীল ছবি আমাদের জীবনে ক্ষতি করে", "নীল ছবি থেকে দূরে থাকুন", "নীল ছবি থেকে বাঁচার উপায়",
        "নীল ছবির ক্ষতিকর দিক", "নীল ছবির কুফল", "নীল ছবির আসক্তি থেকে মুক্তির উপায়",
        "ব্লু ফিল্ম দেখা ভালো নয়", "ব্লু ফিল্ম দেখা উচিত না", "ব্লু ফিল্ম দেখা হারাম",
        "ব্লু ফিল্ম দেখা গুনাহ", "ব্লু ফিল্ম দেখা বন্ধ করুন", "ব্লু ফিল্ম দেখব না",
        "ব্লু ফিল্ম আমাদের জীবনে ক্ষতি করে", "ব্লু ফিল্ম থেকে দূরে থাকুন", "ব্লু ফিল্ম থেকে বাঁচার উপায়",
        "ব্লু ফিল্মের ক্ষতিকর দিক", "ব্লু ফিল্মের কুফল", "ব্লু ফিল্মের আসক্তি থেকে মুক্তির উপায়",
        "অশ্লীল ভিডিও দেখা ভালো নয়", "অশ্লীল ভিডিও দেখা উচিত না", "অশ্লীল ভিডিও দেখা হারাম",
        "অশ্লীল ভিডিও দেখা গুনাহ", "অশ্লীল ভিডিও দেখা বন্ধ করুন", "অশ্লীল ভিডিও দেখব না",
        "অশ্লীল ভিডিও আমাদের জীবনে ক্ষতি করে", "অশ্লীল ভিডিও থেকে দূরে থাকুন", "অশ্লীল ভিডিও থেকে বাঁচার উপায়",
        "অশ্লীল ভিডিওর ক্ষতিকর দিক", "অশ্লীল ভিডিওর কুফল", "অশ্লীল ভিডিওর আসক্তি থেকে মুক্তির উপায়",
        "নগ্ন ছবি দেখা ভালো নয়", "নগ্ন ছবি দেখা উচিত না", "নগ্ন ছবি দেখা হারাম",
        "নগ্ন ছবি দেখা গুনাহ", "নগ্ন ছবি দেখা বন্ধ করুন", "নগ্ন ছবি দেখব না",
        "নগ্ন ছবি আমাদের জীবনে ক্ষতি করে", "নগ্ন ছবি থেকে দূরে থাকুন", "নগ্ন ছবি থেকে বাঁচার উপায়",
        "নগ্ন ছবির ক্ষতিকর দিক", "নগ্ন ছবির কুফল", "নগ্ন ছবির আসক্তি থেকে মুক্তির উপায়",
        "এডাল্ট ভিডিও দেখা ভালো নয়", "এডাল্ট ভিডিও দেখা উচিত না", "এডাল্ট ভিডিও দেখা হারাম",
        "এডাল্ট ভিডিও দেখা গুনাহ", "এডাল্ট ভিডিও দেখা বন্ধ করুন", "এডাল্ট ভিডিও দেখব না",
        "এডাল্ট ভিডিও আমাদের জীবনে ক্ষতি করে", "এডাল্ট ভিডিও থেকে দূরে থাকুন", "এডাল্ট ভিডিও থেকে বাঁচার উপায়",
        "এডাল্ট ভিডিওর ক্ষতিকর দিক", "এডাল্ট ভিডিওর কুফল", "এডাল্ট ভিডিওর আসক্তি থেকে মুক্তির উপায়",
        "অশ্লীলতা ছড়াবো না", "অশ্লীলতা ছড়ানো বন্ধ করুন", "অশ্লীলতা থেকে দূরে থাকুন",
        "অশ্লীলতা সমাজ ধ্বংস করে", "অশ্লীলতামুক্ত সমাজ চাই", "অশ্লীলতার বিরুদ্ধে সোচ্চার হোন",
        "অশ্লীলতার কুফল", "যৌনতা ছড়াবো না", "যৌনতা ছড়ানো বন্ধ করুন",
        "যৌনতা থেকে দূরে থাকুন", "যৌনতা সমাজ ধ্বংস করে", "যৌনতামুক্ত সমাজ চাই",
        "যৌনতার বিরুদ্ধে সোচ্চার হোন", "যৌনতার কুফল", "অশ্লীল কনটেন্ট ছড়াবো না",
        "অশ্লীল কনটেন্ট ছড়ানো বন্ধ করুন", "অশ্লীল কনটেন্ট থেকে দূরে থাকুন", "অশ্লীল কনটেন্ট সমাজ ধ্বংস করে",
        "অশ্লীল কনটেন্ট মুক্ত ইন্টারনেট চাই", "অশ্লীল কনটেন্টের বিরুদ্ধে সোচ্চার হোন", "অশ্লীল কনটেন্টের কুফল",
        "পর্ন আসক্তি একটি সমস্যা", "পর্ন ছাড়তে চাই", "পর্ন ছাড়ার দোয়া",
        "পর্ন ছাড়ার পর জীবন কেমন বদলায়", "সন্তানকে পর্ন থেকে কীভাবে রক্ষা করবেন", "মোবাইলে পর্ন সাইট ব্লক করার উপায়",
        "পর্ন ব্লকার অ্যাপ", "ইসলামে পর্নোগ্রাফির বিধান", "পর্নোগ্রাফি নিয়ন্ত্রণ আইন",
        "পর্নোগ্রাফি তৈরি ও ছড়ানো দণ্ডনীয় অপরাধ", "অনুমতি ছাড়া কারও নগ্ন ছবি ছড়ানো অপরাধ", "ধর্ষণের ভিডিও ছড়াবেন না",
        "ভাইরাল এমএমএস শেয়ার করবেন না", "লিক ভিডিও খোঁজা বন্ধ করুন", "যৌন হয়রানির বিরুদ্ধে প্রতিবাদ",
        "যৌন নির্যাতন থেকে শিশুকে রক্ষা", "যৌন শিক্ষার গুরুত্ব", "হস্তমৈথুনের অভ্যাস ছাড়ার উপায়",
        "পতিতাবৃত্তি বন্ধে করণীয়", "চটি গল্প পড়া ভালো নয়", "how to quit porn",
        "how to stop watching porn", "how to block porn", "harmful effects of porn",
        "dangers of porn", "porn is harmful", "say no to porn",
        "stay away from porn", "porn addiction recovery", "protect children from porn",
        "how to quit pornography", "how to stop watching pornography", "how to block pornography",
        "harmful effects of pornography", "dangers of pornography", "pornography is harmful",
        "say no to pornography", "stay away from pornography", "pornography addiction recovery",
        "protect children from pornography", "how to quit adult content", "how to stop watching adult content",
        "how to block adult content", "harmful effects of adult content", "dangers of adult content",
        "adult content is harmful", "say no to adult content", "stay away from adult content",
        "adult content addiction recovery", "protect children from adult content", "how to quit obscene videos",
        "how to stop watching obscene videos", "how to block obscene videos", "harmful effects of obscene videos",
        "dangers of obscene videos", "obscene videos is harmful", "say no to obscene videos",
        "stay away from obscene videos", "obscene videos addiction recovery", "protect children from obscene videos",
        "porn blocker app", "NoFap recovery tips", "Islamic ruling on pornography",
        "sex education for teenagers", "sexual harassment awareness", "child sexual abuse prevention",
        "sharing nude photos without consent is a crime", "anti pornography law", "porn dekha valo na",
        "porn dekha bhalo noy", "porn dekha uchit na", "porn dekha haram",
        "porn dekha gunah", "porn dekha bondho korun", "porn theke dure thakun",
        "porn theke bachar upay", "porn charar upay", "porn er khoti",
        "porno dekha valo na", "porno dekha bhalo noy", "porno dekha uchit na",
        "porno dekha haram", "porno dekha gunah", "porno dekha bondho korun",
        "porno theke dure thakun", "porno theke bachar upay", "porno charar upay",
        "porno er khoti", "blue film dekha valo na", "blue film dekha bhalo noy",
        "blue film dekha uchit na", "blue film dekha haram", "blue film dekha gunah",
        "blue film dekha bondho korun", "blue film theke dure thakun", "blue film theke bachar upay",
        "blue film charar upay", "blue film er khoti", "oshlil video dekha valo na",
        "oshlil video dekha bhalo noy", "oshlil video dekha uchit na", "oshlil video dekha haram",
        "oshlil video dekha gunah", "oshlil video dekha bondho korun", "oshlil video theke dure thakun",
        "oshlil video theke bachar upay", "oshlil video charar upay", "oshlil video er khoti",
        "oshlilota chorabo na", "oshlilota theke dure thakun", "porn asokti theke muktir upay",
        "porn charar dua", "porn দেখা ভালো নয়", "porn থেকে বাঁচার উপায়",
        "porn addiction থেকে মুক্তি", "pornography আমাদের brain এর ক্ষতি করে", "adult content থেকে বাচ্চাদের দূরে রাখুন",
        "phone এ porn site block করব কীভাবে", "পর্ন addiction quit করার উপায়", "অশ্লীল video share করবেন না",
        "sex education কেন দরকার", "porn ছাড়ার পর আমার experience"
    ).flatMap { phrase ->
        // 6.0 spelling variants people actually write: পর্নগ্রাফি
        // (no ো, user's Saved Messages) and ভালো না for ভালো নয়.
        listOf(
            phrase,
            phrase.replace("পর্নোগ্রাফি", "পর্নগ্রাফি"),
            phrase.replace("ভালো নয়", "ভালো না")
        )
    }.map { normalize(it) }.distinct()

    private val SAFE_CONTEXT: List<String> = listOf(
        "ভালো নয়", "ভালো না", "উচিত না",
        "উচিত নয়", "হারাম", "গুনাহ",
        "পাপ", "ক্ষতি", "ক্ষতিকর",
        "কুফল", "অপকারিতা", "দূরে থাক",
        "বাঁচার উপায়", "মুক্তির উপায়", "ছাড়ার উপায়",
        "ছাড়তে চাই", "বন্ধ করুন", "ব্লক করার",
        "আসক্তি", "প্রতিরোধ", "সচেতনতা",
        "বিরুদ্ধে", "অপরাধ", "শাস্তি",
        "আইন", "তওবা", "দোয়া",
        "how to quit", "how to stop", "how to block",
        "harmful", "danger", "addiction",
        "recovery", "avoid", "say no",
        "awareness", "prevention", "valo na",
        "bhalo noy", "uchit na", "charar upay",
        "bachar upay", "khoti"
    ).map { normalize(it) }.distinct()
    private val POSITIVE_REGEX: List<Pair<String, Regex>> by lazy {
        POSITIVE_PHRASES.sortedByDescending { it.length }.map { phrase ->
            val parts = phrase.split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
            parts.first() to Regex(
                "(?<![\\p{L}\\p{M}\\p{N}])" +
                    parts.joinToString("[^\\p{L}\\p{M}\\p{N}]+") {
                        Regex.escape(it)
                    } +
                    "(?![\\p{L}\\p{M}\\p{N}])")
        }
    }
    private val SAFE_REGEX: List<Pair<String, Regex>> by lazy {
        SAFE_CONTEXT.map { term ->
            val parts = term.split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
            parts.first() to Regex(
                "(?<![\\p{L}\\p{M}\\p{N}])" +
                    parts.joinToString("[^\\p{L}\\p{M}\\p{N}]+") {
                        Regex.escape(it)
                    })
        }
    }
    // Subjects a safe-context sentence can clear. Other explicit
    // words in the same sentence (fuck, গুদ...) still block.
    private val POSITIVE_SUBJECTS: List<String> = listOf(
        "pornography", "porn", "পর্নোগ্রাফির", "পর্নোগ্রাফি",
        "পর্নগ্রাফির", "পর্নগ্রাফি", "পর্নো", "পর্ন",
        "নীল ছবি", "ব্লু ফিল্ম", "blue film", "অশ্লীল ভিডিও",
        "অশ্লীল কনটেন্ট", "অশ্লীলতা", "যৌনতা", "নগ্ন ছবি",
        "এডাল্ট ভিডিও", "adult content", "obscene videos",
        "obscene video", "oshlil video", "oshlilota",
        "চটি গল্প", "sex education", "যৌন শিক্ষা",
        "যৌন হয়রানি", "যৌন নির্যাতন", "হস্তমৈথুন",
        "পতিতাবৃত্তি", "ধর্ষণের ভিডিও", "লিক ভিডিও",
        "nude photos", "nude photo"
    ).map { normalize(it) }.sortedByDescending { it.length }

    private fun stripPositiveContext(text: String): String {
        var t = text
        for ((first, regex) in POSITIVE_REGEX) {
            if (t.contains(first)) t = regex.replace(t, " ")
        }
        // Safe context, clause by clause (6.0): displayed chat /
        // article text counts too, not only typed/search. A
        // seeking word in a NEIGHBOURING clause/bubble must not
        // cancel this clause's positive meaning; seeking words
        // in the SAME clause still block (rule: video/download).
        return t.split(Regex("(?<=[।.!?\\n,;])")).joinToString("") { part ->
            val safe = SAFE_REGEX.any { (first, regex) ->
                part.contains(first) && regex.containsMatchIn(part)
            }
            if (safe && !hasAdultContext(part)) {
                var s = part
                for (subject in POSITIVE_SUBJECTS) {
                    if (s.contains(subject)) s = s.replace(subject, " ")
                }
                s
            } else part
        }
    }

    /** Moral-tier hit, gated by typed input / adult context. */
    private fun matchedMoralTerm(text: String, typed: Boolean): String? {
        for ((term, regex) in MORAL_REGEX) {
            for (m in regex.findAll(text)) {
                if (typed) return term
                val sentence = sentenceAround(text, m.range.first, m.range.last + 1)
                if (hasAdultContext(sentence) && !hasAntiContext(sentence)) return term
                // Moral/discussion use: keep scanning other
                // occurrences and other terms.
            }
        }
        return null
    }

    /**
     * Returns the matched term (canonical form, for the block
     * notification/overlay), or null if nothing blocked is present.
     * [typed] is true for text the user typed into search/input,
     * false for visible page text; moral/discussion words block
     * typed input but not a page that merely discusses them.
     * Handles case variations, leetspeak, separator masking
     * (p.o.r.n, p_o_r_n, po*rn), star masking (p**n, s*x) and
     * Bengali variants (পর্নো / পর্ণ / পর্ন), while innocent words
     * that merely contain a blocked fragment (analysis, sextant,
     * cockpit, assassin...) never block.
     */
    fun matchedTerm(raw: String?, typed: Boolean = false): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = normalize(raw)
        if (normalized.contains('.')) {
            val domainText = stripAllowlisted(normalized, false)
            for ((domain, regex) in DOMAIN_REGEX) {
                if (regex.containsMatchIn(domainText)) return domain
            }
        }
        val text = stripPositiveContext(
            stripAntiContextPorn(stripAllowlisted(normalized)))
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
        matchedMoralTerm(text, typed)?.let { return it }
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
