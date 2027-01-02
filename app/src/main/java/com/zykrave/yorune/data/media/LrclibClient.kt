package com.zykrave.yorune.data.media

import android.util.Log
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.data.local.AudioTrackEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@JsonClass(generateAdapter = true)
data class LrclibRecordDto(
    val id: Long = 0L,
    val name: String? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

interface LrclibApi {
    @GET("api/get")
    suspend fun getLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String,
        @Query("duration") durationSeconds: Int
    ): Response<LrclibRecordDto>

    @GET("api/search")
    suspend fun searchLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String? = null,
        @Query("album_name") albumName: String? = null
    ): Response<List<LrclibRecordDto>>

    @GET("api/search")
    suspend fun searchByQuery(
        @Query("q") query: String
    ): Response<List<LrclibRecordDto>>
}

enum class LrclibErrorKind {
    NETWORK,
    TIMEOUT,
    RATE_LIMIT,
    SERVER,
    UNKNOWN
}

sealed class LrclibResult {
    data class Found(
        val rawLyrics: String,
        val isSynced: Boolean,
        val recordId: Long,
        val trackName: String,
        val artistName: String,
        val albumName: String,
        val durationSeconds: Double?
    ) : LrclibResult()

    data class Instrumental(
        val recordId: Long,
        val trackName: String,
        val artistName: String,
        val albumName: String,
        val durationSeconds: Double?
    ) : LrclibResult()

    data object NotFound : LrclibResult()

    data class Error(
        val kind: LrclibErrorKind,
        val message: String,
        val httpCode: Int? = null
    ) : LrclibResult()
}

data class LrclibSearchEntry(
    val id: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Double?,
    val rawLyrics: String,
    val isSynced: Boolean
)

sealed class LrclibManualSearchResult {
    data class Results(val entries: List<LrclibSearchEntry>) : LrclibManualSearchResult()
    data object Empty : LrclibManualSearchResult()
    data class Error(val kind: LrclibErrorKind, val message: String) : LrclibManualSearchResult()
}

class LrclibClient(
    private val apiProvider: (() -> LrclibApi)? = null,
    private val debugLogger: ((String) -> Unit)? = null
) {

    private fun logDebug(message: String) {
        if (!BuildConfig.DEBUG) return
        val custom = debugLogger
        if (custom != null) {
            custom(message)
        } else {
            runCatching { Log.d(TAG, message) }
        }
    }

    private val api: LrclibApi by lazy {
        apiProvider?.invoke() ?: run {
            val userAgent = buildUserAgent()
            val headerInterceptor = Interceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/json")
                    .build()
                logDebug("request -> ${request.method} ${request.url}")
                chain.proceed(request)
            }
            val client = OkHttpClient.Builder()
                .addInterceptor(headerInterceptor)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            val moshi = Moshi.Builder().build()
            Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(LrclibApi::class.java)
        }
    }

    suspend fun fetchLyrics(track: AudioTrackEntity): LrclibResult = fetchLyrics(
        title = track.title,
        artist = track.artist,
        album = track.album,
        durationMs = track.durationMs,
        displayName = track.displayName
    )

    /**
     * Manual search returning all matching versions (including live and remix) that contain
     * synced or plain lyrics, sorted by closest duration to [referenceDurationMs] first.
     * Timestamps are always preserved verbatim.
     */
    suspend fun searchAllVersions(
        trackName: String,
        artistName: String?,
        referenceDurationMs: Long
    ): LrclibManualSearchResult = withContext(Dispatchers.IO) {
        val cleanTitle = trackName.trim()
        val cleanArtist = artistName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle.isEmpty() && cleanArtist == null) {
            return@withContext LrclibManualSearchResult.Empty
        }

        try {
            val response = if (cleanTitle.isNotEmpty()) {
                api.searchLyrics(trackName = cleanTitle, artistName = cleanArtist, albumName = null)
            } else {
                api.searchByQuery(query = cleanArtist.orEmpty())
            }
            if (response.code() == 404) {
                return@withContext LrclibManualSearchResult.Empty
            }
            if (!response.isSuccessful) {
                val err = httpError(response.code())
                return@withContext LrclibManualSearchResult.Error(err.kind, err.message)
            }
            val refSec = if (referenceDurationMs > 0L) referenceDurationMs / 1000.0 else null
            val entries = response.body().orEmpty().mapNotNull { record ->
                val synced = record.syncedLyrics?.trim()?.takeIf { it.isNotEmpty() }
                val plain = record.plainLyrics?.trim()?.takeIf { it.isNotEmpty() }
                val raw = synced ?: plain ?: return@mapNotNull null
                LrclibSearchEntry(
                    id = record.id,
                    trackName = (record.trackName ?: record.name).orEmpty().ifBlank { "Untitled" },
                    artistName = record.artistName.orEmpty().ifBlank { "Unknown Artist" },
                    albumName = record.albumName.orEmpty(),
                    durationSeconds = record.duration,
                    rawLyrics = raw,
                    isSynced = synced != null
                )
            }.sortedWith(
                compareBy<LrclibSearchEntry> { entry ->
                    if (refSec != null && entry.durationSeconds != null && entry.durationSeconds > 0.0) {
                        abs(entry.durationSeconds - refSec)
                    } else {
                        Double.MAX_VALUE
                    }
                }.thenBy { if (it.isSynced) 0 else 1 }
            )
            if (entries.isEmpty()) LrclibManualSearchResult.Empty else LrclibManualSearchResult.Results(entries)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val err = exceptionToError(e)
            LrclibManualSearchResult.Error(err.kind, err.message)
        }
    }

    suspend fun fetchLyrics(
        title: String,
        artist: String?,
        album: String?,
        durationMs: Long,
        displayName: String? = null
    ): LrclibResult = withContext(Dispatchers.IO) {
        val rawQuery = resolveSearchQuery(
            title = title,
            artist = artist,
            album = album,
            displayName = displayName
        )
        val knownDurationSec = if (durationMs > 0L) (durationMs / 1000.0).roundToInt().takeIf { it > 0 } else null

        logDebug(
            "fetchLyrics input title='$title' artist='$artist' album='$album' durationMs=$durationMs displayName='$displayName' " +
                "-> searchTitle='${rawQuery.searchTitle}' searchArtist='${rawQuery.searchArtist}' " +
                "album='${rawQuery.knownAlbum}' durationSec=$knownDurationSec splitPrefix=${rawQuery.didSplitArtistPrefix}"
        )

        if (rawQuery.searchTitle.isBlank()) {
            logDebug("result -> NotFound (empty search title)")
            return@withContext LrclibResult.NotFound
        }

        var requestCount = 0
        var bestResult: LrclibResult? = null
        var bestTier = Int.MAX_VALUE
        var bestDiff = Double.MAX_VALUE
        val seenKeys = LinkedHashSet<String>()
        val rejectionCounts = LinkedHashMap<String, Int>()
        var totalCandidates = 0

        fun recordRejection(candidate: LrclibRecordDto, reason: String) {
            val bucket = when {
                reason.startsWith("title mismatch") -> "title_mismatch"
                reason.startsWith("duration diff") -> "duration_out_of_range"
                reason.startsWith("missing/invalid duration") -> "missing_duration"
                reason.startsWith("artist mismatch") -> "artist_mismatch"
                reason.startsWith("no lyrics") -> "empty_lyrics"
                else -> "other"
            }
            rejectionCounts[bucket] = (rejectionCounts[bucket] ?: 0) + 1
            logDebug(
                "rejected candidate id=${candidate.id} title='${candidate.trackName ?: candidate.name}' " +
                    "artist='${candidate.artistName}' duration=${candidate.duration} reason=$reason"
            )
        }

        fun tierForResult(result: LrclibResult, durationMsLocal: Long): Pair<Int, Double> {
            val targetSec = if (durationMsLocal > 0L) durationMsLocal / 1000.0 else -1.0
            val candSec = when (result) {
                is LrclibResult.Found -> result.durationSeconds
                is LrclibResult.Instrumental -> result.durationSeconds
                else -> null
            }
            val diff = if (targetSec > 0.0 && candSec != null && candSec > 0.0) abs(candSec - targetSec) else Double.MAX_VALUE
            val tier = when (result) {
                is LrclibResult.Found -> when {
                    result.isSynced && diff <= MAX_DURATION_DIFF_SECONDS -> 0
                    result.isSynced && diff <= EXTENDED_SYNCED_DURATION_DIFF_SECONDS -> 1
                    else -> 2
                }
                is LrclibResult.Instrumental -> 3
                else -> Int.MAX_VALUE
            }
            return tier to diff
        }

        fun updateBest(candidate: LrclibResult) {
            if (candidate !is LrclibResult.Found && candidate !is LrclibResult.Instrumental) return
            val (tier, diff) = tierForResult(candidate, durationMs)
            if (tier < bestTier || (tier == bestTier && diff < bestDiff)) {
                bestResult = candidate
                bestTier = tier
                bestDiff = diff
            }
        }

        fun finishNotFoundOrBest(reason: String): LrclibResult {
            val chosen = bestResult
            if (chosen != null) {
                logDebug("returning best tier=$bestTier diff=${if (bestDiff < Double.MAX_VALUE) "%.2fs".format(bestDiff) else "n/a"} after $requestCount/$MAX_REQUESTS_PER_TRACK requests ($reason)")
                return chosen
            }
            logDebug(
                "not found after $requestCount/$MAX_REQUESTS_PER_TRACK requests: $reason, " +
                    "candidatesSeen=$totalCandidates rejections=$rejectionCounts"
            )
            return LrclibResult.NotFound
        }

        // Step 0: Exact /api/get when all four metadata fields are known (timeout retries once, then falls through to search)
        if (rawQuery.searchArtist != null && rawQuery.knownAlbum != null && knownDurationSec != null) {
            var exactResult = callGetApi(rawQuery.searchTitle, rawQuery.searchArtist, rawQuery.knownAlbum, knownDurationSec)
            requestCount++
            if (exactResult is LrclibResult.Error && exactResult.kind == LrclibErrorKind.TIMEOUT && requestCount < MAX_REQUESTS_PER_TRACK) {
                logDebug("/api/get timed out; retrying once")
                requestCount++
                exactResult = callGetApi(rawQuery.searchTitle, rawQuery.searchArtist, rawQuery.knownAlbum, knownDurationSec)
            }
            when (exactResult) {
                is LrclibResult.Found -> {
                    val (tier, _) = tierForResult(exactResult, durationMs)
                    if (tier == 0) {
                        logDurationComparison(durationMs, exactResult.durationSeconds, "/api/get")
                        logDebug("result (/api/get tier=0 synced, req=$requestCount) -> $exactResult")
                        return@withContext exactResult
                    }
                    logDebug("/api/get returned tier=$tier result; continuing searches for a closer synced match")
                    updateBest(exactResult)
                }
                is LrclibResult.Instrumental -> {
                    logDebug("/api/get returned instrumental; searching for synced version")
                    updateBest(exactResult)
                }
                is LrclibResult.Error -> {
                    if (exactResult.kind == LrclibErrorKind.TIMEOUT) {
                        logDebug("/api/get timed out; continuing with /api/search")
                    } else {
                        logDebug("stopping on /api/get error: $exactResult")
                        return@withContext bestResult ?: exactResult
                    }
                }
                LrclibResult.NotFound -> {
                    logDebug("/api/get returned NotFound, trying fallback searches")
                }
            }
        }

        // Build ordered, deduplicated fallback search plan (most likely matches first)
        data class SearchAttempt(
            val label: String,
            val trackName: String?,
            val artistName: String?,
            val generalQuery: String?,
            val matchTitle: String,
            val matchArtist: String?,
            val alternateTitles: List<String> = emptyList()
        )

        val attempts = mutableListOf<SearchAttempt>()
        val mainArtist = rawQuery.searchArtist?.let(::extractMainArtist)?.takeIf { it.isNotEmpty() }
        val rawBeforeLyrics = extractBeforeLyricsTag(rawQuery.rawUnstrippedTitle)
            ?: displayName?.let(::extractBeforeLyricsTag)
        val titleNoFeat = stripFeaturing(rawQuery.searchTitle)

        fun addPairAttempt(label: String, candTitle: String, candArtist: String?, extraAlts: List<String> = emptyList()) {
            val cleanT = cleanSearchTitle(candTitle)
            if (cleanT.isEmpty()) return
            val noFeatT = stripFeaturing(cleanT)
            val queryT = noFeatT.ifEmpty { cleanT }
            val cleanA = candArtist?.let { normalizeKnownTag(it, UNKNOWN_ARTISTS) }
            val mainA = cleanA?.let(::extractMainArtist)?.takeIf { it.isNotEmpty() }
            val alts = (listOf(cleanT, noFeatT) + extraAlts)
                .filter { it.isNotEmpty() && !it.equals(queryT, ignoreCase = true) }
                .distinct()
            attempts += SearchAttempt(
                label = label,
                trackName = queryT,
                artistName = mainA,
                generalQuery = null,
                matchTitle = queryT,
                matchArtist = cleanA,
                alternateTitles = alts
            )
        }

        // 1. If raw title has "Artist - Song" with a mismatched channel/artist tag (e.g. "7clouds", "The Vibe Guide"),
        // prioritize the parsed artist + song (including text before "(Lyrics)") FIRST.
        val titleSplitPairs = parseArtistTitlePairs(title, rawQuery.searchArtist, allowMismatchSplit = true)
        for ((idx, pair) in titleSplitPairs.withIndex()) {
            val (parsedTitle, parsedArtist) = pair
            val beforeLyrics = extractBeforeLyricsTag(parsedTitle)
            val primaryTitle = beforeLyrics ?: parsedTitle
            val label = if (idx == 0) "title_split" else "title_split_rev"
            addPairAttempt(
                label = label,
                candTitle = primaryTitle,
                candArtist = parsedArtist,
                extraAlts = listOfNotNull(parsedTitle.takeIf { it != primaryTitle })
            )
        }

        // 2. Cleaned title + main artist from tags (and text before "(Lyrics)" if present)
        if (!rawBeforeLyrics.isNullOrBlank()) {
            addPairAttempt("before_lyrics", rawBeforeLyrics, rawQuery.searchArtist, listOf(rawQuery.searchTitle))
        }
        addPairAttempt("cleaned", rawQuery.searchTitle, rawQuery.searchArtist, listOfNotNull(titleNoFeat.takeIf { it.isNotEmpty() }))

        // 3. Title without "feat." text (explicit step when distinct)
        if (titleNoFeat.isNotEmpty() && !titleNoFeat.equals(rawQuery.searchTitle, ignoreCase = true)) {
            addPairAttempt("no_feat", titleNoFeat, rawQuery.searchArtist, listOf(rawQuery.searchTitle))
        }

        // 4. Artist and title parsed from filename (supports both "Artist - Title" and "Title - Artist")
        if (!displayName.isNullOrBlank()) {
            for ((fnTitle, fnArtist) in parseFilenameCandidates(displayName, rawQuery.searchArtist)) {
                val fnBeforeLyrics = extractBeforeLyricsTag(fnTitle)
                addPairAttempt(
                    label = "filename",
                    candTitle = fnBeforeLyrics ?: fnTitle,
                    candArtist = fnArtist ?: rawQuery.searchArtist,
                    extraAlts = listOf(fnTitle)
                )
            }
        }

        // 5. General q= search
        val qPrimaryTitle = titleSplitPairs.firstOrNull()?.let { (t, _) ->
            stripFeaturing(cleanSearchTitle(extractBeforeLyricsTag(t) ?: t))
        }?.takeIf { it.isNotEmpty() } ?: titleNoFeat.ifBlank { rawQuery.searchTitle }
        val qPrimaryArtist = titleSplitPairs.firstOrNull()?.second?.let(::extractMainArtist)?.takeIf { it.isNotEmpty() }
            ?: mainArtist
        val qText = listOfNotNull(qPrimaryArtist, qPrimaryTitle)
            .joinToString(" ")
            .trim()
        if (qText.isNotEmpty()) {
            attempts += SearchAttempt(
                label = "general_q",
                trackName = null,
                artistName = null,
                generalQuery = qText,
                matchTitle = qPrimaryTitle,
                matchArtist = titleSplitPairs.firstOrNull()?.second ?: rawQuery.searchArtist,
                alternateTitles = listOfNotNull(
                    rawQuery.searchTitle.takeIf { !it.equals(qPrimaryTitle, ignoreCase = true) },
                    titleNoFeat.takeIf { it.isNotEmpty() && !it.equals(qPrimaryTitle, ignoreCase = true) }
                )
            )
        }

        for (attempt in attempts) {
            if (requestCount >= MAX_REQUESTS_PER_TRACK) {
                logDebug("reached request cap ($MAX_REQUESTS_PER_TRACK), skipping '${attempt.label}'")
                break
            }
            val dedupeKey = if (attempt.generalQuery != null) {
                "q:${attempt.generalQuery.lowercase()}"
            } else {
                "t:${attempt.trackName.orEmpty().lowercase()}|a:${attempt.artistName.orEmpty().lowercase()}"
            }
            if (!seenKeys.add(dedupeKey)) {
                logDebug("skipping duplicate attempt '${attempt.label}' ($dedupeKey)")
                continue
            }

            requestCount++
            var (result, count) = if (attempt.generalQuery != null) {
                callGeneralSearchApi(
                    query = attempt.generalQuery,
                    matchTitle = attempt.matchTitle,
                    alternateTitles = attempt.alternateTitles,
                    knownArtist = attempt.matchArtist,
                    knownAlbum = rawQuery.knownAlbum,
                    durationMs = durationMs,
                    onReject = ::recordRejection
                )
            } else {
                callSearchApi(
                    label = attempt.label,
                    trackName = attempt.trackName.orEmpty(),
                    artistParam = attempt.artistName,
                    matchTitle = attempt.matchTitle,
                    alternateTitles = attempt.alternateTitles,
                    knownArtist = attempt.matchArtist,
                    knownAlbum = rawQuery.knownAlbum,
                    durationMs = durationMs,
                    onReject = ::recordRejection
                )
            }
            // Retry a timed-out search request at most once within the request cap
            if (result is LrclibResult.Error && result.kind == LrclibErrorKind.TIMEOUT && requestCount < MAX_REQUESTS_PER_TRACK) {
                logDebug("${attempt.label} timed out; retrying once")
                requestCount++
                val retryRes = if (attempt.generalQuery != null) {
                    callGeneralSearchApi(
                        query = attempt.generalQuery,
                        matchTitle = attempt.matchTitle,
                        alternateTitles = attempt.alternateTitles,
                        knownArtist = attempt.matchArtist,
                        knownAlbum = rawQuery.knownAlbum,
                        durationMs = durationMs,
                        onReject = ::recordRejection
                    )
                } else {
                    callSearchApi(
                        label = "${attempt.label}_retry",
                        trackName = attempt.trackName.orEmpty(),
                        artistParam = attempt.artistName,
                        matchTitle = attempt.matchTitle,
                        alternateTitles = attempt.alternateTitles,
                        knownArtist = attempt.matchArtist,
                        knownAlbum = rawQuery.knownAlbum,
                        durationMs = durationMs,
                        onReject = ::recordRejection
                    )
                }
                result = retryRes.first
                count = retryRes.second
            }
            totalCandidates += count

            when (result) {
                is LrclibResult.Found -> {
                    val (tier, _) = tierForResult(result, durationMs)
                    if (tier == 0) {
                        logDurationComparison(durationMs, result.durationSeconds, attempt.label)
                        logDebug("result (${attempt.label} tier=0 synced, req=$requestCount/$MAX_REQUESTS_PER_TRACK) -> $result")
                        return@withContext result
                    }
                    updateBest(result)
                }
                is LrclibResult.Instrumental -> updateBest(result)
                is LrclibResult.Error -> {
                    if (result.kind == LrclibErrorKind.TIMEOUT) {
                        logDebug("continuing past ${attempt.label} timeout (req=$requestCount/$MAX_REQUESTS_PER_TRACK)")
                    } else {
                        logDebug("stopping on ${attempt.label} error (req=$requestCount/$MAX_REQUESTS_PER_TRACK): $result")
                        return@withContext bestResult ?: result
                    }
                }
                LrclibResult.NotFound -> Unit
            }
        }

        val reason = if (totalCandidates == 0) "no candidates returned" else "best match from safe searches"
        finishNotFoundOrBest(reason)
    }

    private fun logDurationComparison(localDurationMs: Long, lrclibDurationSec: Double?, stage: String) {
        if (localDurationMs <= 0L || lrclibDurationSec == null) return
        val localSec = localDurationMs / 1000.0
        val diffSec = lrclibDurationSec - localSec
        logDebug("duration check ($stage): local=${"%.2f".format(localSec)}s lrclib=${"%.2f".format(lrclibDurationSec)}s diff=${"%.2f".format(diffSec)}s")
    }

    private suspend fun callGetApi(
        trackName: String,
        artistName: String,
        albumName: String,
        durationSeconds: Int
    ): LrclibResult {
        return try {
            val response = api.getLyrics(
                trackName = trackName,
                artistName = artistName,
                albumName = albumName,
                durationSeconds = durationSeconds
            )
            logDebug("/api/get HTTP ${response.code()} for title='$trackName' artist='$artistName' album='$albumName' duration=$durationSeconds")
            when {
                response.isSuccessful -> response.body()?.let(::recordToResult) ?: LrclibResult.NotFound
                response.code() == 404 -> LrclibResult.NotFound
                else -> httpError(response.code())
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            exceptionToError(e)
        }
    }

    private suspend fun callSearchApi(
        label: String,
        trackName: String,
        artistParam: String?,
        matchTitle: String,
        alternateTitles: List<String>,
        knownArtist: String?,
        knownAlbum: String?,
        durationMs: Long,
        onReject: (LrclibRecordDto, String) -> Unit
    ): Pair<LrclibResult, Int> {
        return try {
            val response = api.searchLyrics(
                trackName = trackName,
                artistName = artistParam,
                albumName = null
            )
            val candidates = if (response.isSuccessful) response.body().orEmpty() else emptyList()
            logDebug(
                "/api/search[$label] HTTP ${response.code()} for title='$trackName' artist='$artistParam' count=${candidates.size}"
            )
            when {
                response.isSuccessful -> selectBestMatch(
                    candidates = candidates,
                    queryTitle = matchTitle,
                    knownArtist = knownArtist,
                    durationMs = durationMs,
                    knownAlbum = knownAlbum,
                    alternateTitles = alternateTitles,
                    onReject = onReject
                ) to candidates.size
                response.code() == 404 -> LrclibResult.NotFound to 0
                else -> httpError(response.code()) to 0
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            exceptionToError(e) to 0
        }
    }

    private suspend fun callGeneralSearchApi(
        query: String,
        matchTitle: String,
        alternateTitles: List<String>,
        knownArtist: String?,
        knownAlbum: String?,
        durationMs: Long,
        onReject: (LrclibRecordDto, String) -> Unit
    ): Pair<LrclibResult, Int> {
        return try {
            val response = api.searchByQuery(query = query)
            val candidates = if (response.isSuccessful) response.body().orEmpty() else emptyList()
            logDebug("/api/search[general_q] HTTP ${response.code()} for q='$query' count=${candidates.size}")
            when {
                response.isSuccessful -> selectBestMatch(
                    candidates = candidates,
                    queryTitle = matchTitle,
                    knownArtist = knownArtist,
                    durationMs = durationMs,
                    knownAlbum = knownAlbum,
                    alternateTitles = alternateTitles,
                    onReject = onReject
                ) to candidates.size
                response.code() == 404 -> LrclibResult.NotFound to 0
                else -> httpError(response.code()) to 0
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            exceptionToError(e) to 0
        }
    }

    private fun httpError(code: Int): LrclibResult.Error {
        val kind = when {
            code == 429 -> LrclibErrorKind.RATE_LIMIT
            code in 500..599 -> LrclibErrorKind.SERVER
            else -> LrclibErrorKind.UNKNOWN
        }
        val msg = when (kind) {
            LrclibErrorKind.RATE_LIMIT -> "LRCLIB rate limit exceeded (HTTP $code)"
            LrclibErrorKind.SERVER -> "LRCLIB server error (HTTP $code)"
            else -> "LRCLIB request failed (HTTP $code)"
        }
        return LrclibResult.Error(kind = kind, message = msg, httpCode = code)
    }

    private fun exceptionToError(e: Exception): LrclibResult.Error {
        return when (e) {
            is SocketTimeoutException,
            is InterruptedIOException -> LrclibResult.Error(
                kind = LrclibErrorKind.TIMEOUT,
                message = e.message ?: "LRCLIB request timed out"
            )
            is JsonDataException,
            is JsonEncodingException -> LrclibResult.Error(
                kind = LrclibErrorKind.SERVER,
                message = e.message ?: "Invalid response from LRCLIB"
            )
            is IOException -> LrclibResult.Error(
                kind = LrclibErrorKind.NETWORK,
                message = e.message ?: "Network error while contacting LRCLIB"
            )
            else -> LrclibResult.Error(
                kind = LrclibErrorKind.UNKNOWN,
                message = e.message ?: "Unexpected error while contacting LRCLIB"
            )
        }
    }

    data class ResolvedSearchQuery(
        val searchTitle: String,
        val searchArtist: String?,
        val knownAlbum: String?,
        val didSplitArtistPrefix: Boolean,
        val rawUnstrippedTitle: String = searchTitle
    )

    companion object {
        const val BASE_URL = "https://lrclib.net/"
        const val MAX_DURATION_DIFF_SECONDS = 2.0
        const val EXTENDED_SYNCED_DURATION_DIFF_SECONDS = 5.0
        const val MAX_REQUESTS_PER_TRACK = 8
        private const val TAG = "LrclibLyrics"

        private val UNKNOWN_ARTISTS = setOf("unknown artist", "<unknown>", "unknown")
        private val UNKNOWN_ALBUMS = setOf("unknown album", "<unknown>", "unknown")
        private val UNKNOWN_TITLES = setOf("unknown audio", "unknown", "<unknown>")

        private val APOSTROPHES_REGEX = Regex("""['’‘`ʼ]""")
        private val LRC_TIMESTAMP_STRIP_REGEX = Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?]""")
        private val LRC_META_TAG_LINE_REGEX = Regex("""^\[[a-zA-Z]+:.*]$""")

        private val DOWNLOAD_SITE_REGEX = Regex(
            """\b(?:pagalworld|pagalsong|pagalnew|djpunjab|djjohal|mr-?jatt|wapking|songspk|songs\.pk|mp3juices|y2mate|ytmp3|savefrom|spotidown|spotifydown|flvto|2conv|pendujatt|masstamilan|isaimini|naasongs|jiosaavn|gaana|wynk|hungama|myfreemp3|mp3paw|tubidy|snaptube|vidmate|freemp3|downloadming|webmusic|trendingmp3)\b""",
            RegexOption.IGNORE_CASE
        )

        private val ARTIST_TITLE_SEPARATOR_REGEX = Regex("""\s+[-–—|]\s+|\s*[:|]\s*""")
        private val ARTIST_TOPIC_SUFFIX_REGEX = Regex("""\s*[-–—]\s*topic\s*$""", RegexOption.IGNORE_CASE)
        private val CHANNEL_ARTIST_REGEX = Regex(
            """^(?:7clouds|the\s+vibe\s+guide|trap\s+nation|bass\s+nation|chill\s+nation|ncs|nocopyrightsounds|proximity|majestic\s+casual|mrsuicidesheep|cloudkid|syrebralvibes|unique\s+vibes|koala\s+kontrol|taz\s+network|wave\s+music|audio\s+library)$|\b(?:lyrics?|vevo|official\s+channel|music\s+channel|youtube\s+channel)\b""",
            RegexOption.IGNORE_CASE
        )
        private val HASHTAG_REGEX = Regex("""(?:^|\s)#[\p{L}\p{N}_]+""")
        private val QUOTED_TAGLINE_REGEX = Regex("""["“”'‘’][^"“”'‘’]{2,80}["“”'‘’]""")
        private val QUOTED_NOISE_WORDS_REGEX = Regex(
            """\b(?:lyrics?|official|audio|video|hd|4k|free|download|subscribe|tiktok|trending|viral|status|whatsapp|ringtone|full\s+song|music\s+video|visualizer)\b""",
            RegexOption.IGNORE_CASE
        )
        private val LATIN_COMBINING_MARKS_REGEX = Regex("""[\u0300-\u036F]+""")
        private val MULTI_ARTIST_SEPARATOR_REGEX = Regex(
            """\s*(?:&|,|;|/|\bfeat\.?|\bft\.?|\bfeaturing\b|\bwith\b|\s+x\s+)\s*""",
            RegexOption.IGNORE_CASE
        )

        private val FEAT_BRACKET_REGEX = Regex("""\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
        private val FEAT_INLINE_REGEX = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
        private val LYRICS_TAG_SPLIT_REGEX = Regex("""[(\[]\s*lyrics?\s*[)\]]""", RegexOption.IGNORE_CASE)

        // Strip leading/repeated question-mark mojibake (e.g., "???" or "????????" from failed flag/emoji decoding)
        private val LEADING_QUESTION_MARKS_REGEX = Regex("""^\s*\?+\s*""")
        private val REPEATED_QUESTION_MARKS_REGEX = Regex("""\s*\?{2,}\s*""")
        // Strip emoji symbols, flags (regional indicators), variation selectors, and zero-width joiners
        private val EMOJI_AND_FLAGS_REGEX = Regex("""[\p{So}\uFE0E\uFE0F\u200D]|\uD83C[\uDDE6-\uDDFF]""")

        private val AUDIO_EXTENSIONS_REGEX = Regex(
            """\.(?:mp3|flac|m4a|aac|ogg|opus|wav|wma|alac|ape|webm|mkv|mp4)$""",
            RegexOption.IGNORE_CASE
        )
        private val LEADING_TRACK_NUMBER_REGEX = Regex(
            """^\s*(?:\d{1,2}[-.])?\d{1,3}\s*(?:[-._)]|\s[-–—])\s*"""
        )
        private val BRACKETED_GROUP_REGEX = Regex("""(\([^()]*\)|\[[^\[\]]*])""")
        private val WEBSITE_DOMAIN_REGEX = Regex(
            """(?:https?://)?(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|net|org|cc|io|me|info|biz|co|xyz|tv|in|pk|ru|to|gg|fm|ws|la)\b""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_NOISE_SUFFIX_REGEX = Regex(
            """\s*(?:[-–—|]\s*)?(?:official\s+(?:music\s+|lyric\s+|lyrics\s+|hd\s+|4k\s+)?(?:audio|video|visualizer|mv)|lyric\s+video|lyrics\s+video|music\s+video|free\s+download)\s*$""",
            RegexOption.IGNORE_CASE
        )
        private val VERSION_KEEP_WORDS_REGEX = Regex(
            """\b(?:live|remix|rmx|acoustic|instrumental|demo|edit|version|ver\.?|cover|remaster(?:ed)?|extended|original\s+mix|radio\s+edit|sped\s+up|slowed|reverb|karaoke|vip|dub|unplugged|piano|orchestral|tv\s+size|short|full|off\s+vocal|reprise|mono|stereo|explicit\s+remix|bonus)\b""",
            RegexOption.IGNORE_CASE
        )
        private val NOISE_TAG_REGEX = Regex(
            """^(?:\s*(?:official|music|lyric|lyrics|audio|video|visualizer|hd|hq|4k|uhd|1080p|720p|480p|60fps|mv|m/v|pv|hi-?res|high\s+quality|free\s+download|flac|alac|mp3|aac|wav|opus|ogg|lossless|320\s*kbps|256\s*kbps|192\s*kbps|128\s*kbps|160\s*kbps|mp3\s*\d+\s*k(?:bps)?|320\s*k|256\s*k|192\s*k|160\s*k|128\s*k|24[- ]?bit|16[- ]?bit|explicit|clean|topic|vevo|auto-?generated|web(?:-?dl|rip)?|dvdrip|remux|cdrip|rip|full\s+song|single|album|hq\s+audio)\s*)+$""",
            RegexOption.IGNORE_CASE
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val MATCH_NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]+""")
        private val DANGLING_EDGE_PUNCT_REGEX = Regex("""^[\s\-–—|_]+|[\s\-–—|_]+$""")

        fun buildUserAgent(
            versionName: String = BuildConfig.VERSION_NAME,
            owner: String = BuildConfig.GITHUB_OWNER,
            repo: String = BuildConfig.GITHUB_REPO
        ): String = "Yorune v$versionName (https://github.com/$owner/$repo)"

        fun isDownloadSiteName(raw: String): Boolean {
            return DOWNLOAD_SITE_REGEX.containsMatchIn(raw) || WEBSITE_DOMAIN_REGEX.containsMatchIn(raw)
        }

        fun stripLrcTimestamps(raw: String): String {
            return raw.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !LRC_META_TAG_LINE_REGEX.matches(it) }
                .map { it.replace(LRC_TIMESTAMP_STRIP_REGEX, "").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
        }

        fun normalizeKnownTag(raw: String?, unknownValues: Set<String> = UNKNOWN_ARTISTS): String? {
            val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val cleaned = if (unknownValues === UNKNOWN_ARTISTS) {
                trimmed.replace(ARTIST_TOPIC_SUFFIX_REGEX, "").trim()
            } else {
                trimmed
            }
            if (cleaned.isEmpty()) return null
            if (isDownloadSiteName(cleaned)) return null
            return if (cleaned.lowercase() in unknownValues) null else cleaned
        }

        fun stripFeaturing(rawTitle: String): String {
            return rawTitle
                .replace(FEAT_BRACKET_REGEX, "")
                .replace(FEAT_INLINE_REGEX, "")
                .replace(MULTI_SPACE_REGEX, " ")
                .replace(DANGLING_EDGE_PUNCT_REGEX, "")
                .trim()
        }

        /**
         * Returns only the cleaned text before "(Lyrics)" / "[Lyrics]" if present.
         */
        fun extractBeforeLyricsTag(rawTitle: String): String? {
            val match = LYRICS_TAG_SPLIT_REGEX.find(rawTitle) ?: return null
            val before = rawTitle.substring(0, match.range.first)
            val cleaned = cleanSearchTitle(before)
            return cleaned.takeIf { it.isNotEmpty() }
        }

        fun cleanSearchTitle(rawTitle: String): String {
            var value = rawTitle.trim()
            if (value.isEmpty() || value.lowercase() in UNKNOWN_TITLES) return ""

            // Strip trailing audio file extension first so bracket tags at end are exposed cleanly
            value = value.replace(AUDIO_EXTENSIONS_REGEX, "")

            // Strip emoji, flags, and question-mark mojibake (e.g., "???" / "????????")
            value = value.replace(EMOJI_AND_FLAGS_REGEX, " ")
            value = value.replace(LEADING_QUESTION_MARKS_REGEX, "")
            value = value.replace(REPEATED_QUESTION_MARKS_REGEX, " ")

            // Strip leading track numbers like "01 - ", "01. ", "1-03 - ", "02) ", "01_" before replacing underscores
            value = value.replace(LEADING_TRACK_NUMBER_REGEX, "")

            // Convert underscores to spaces when used as filename separators
            value = value.replace('_', ' ')

            // Strip bracketed/parenthesized noise or website tags while preserving version-identifying tags
            value = BRACKETED_GROUP_REGEX.replace(value) { match ->
                val inner = match.value.substring(1, match.value.length - 1).trim()
                if (inner.isEmpty()) {
                    ""
                } else if (VERSION_KEEP_WORDS_REGEX.containsMatchIn(inner)) {
                    match.value
                } else if (NOISE_TAG_REGEX.matches(inner) || isDownloadSiteName(inner)) {
                    ""
                } else {
                    match.value
                }
            }

            // Strip standalone website domains (e.g., "www.example.com" watermarks)
            value = value.replace(WEBSITE_DOMAIN_REGEX, "")

            // Strip hashtags (e.g., "#lyrics", "#shorts", "#music")
            value = value.replace(HASHTAG_REGEX, " ")

            // Strip quoted taglines containing noise words (preserve legitimate quoted song titles and version words)
            value = QUOTED_TAGLINE_REGEX.replace(value) { match ->
                val inner = match.value.substring(1, match.value.length - 1).trim()
                if (!VERSION_KEEP_WORDS_REGEX.containsMatchIn(inner) && QUOTED_NOISE_WORDS_REGEX.containsMatchIn(inner)) {
                    ""
                } else {
                    match.value
                }
            }

            // Strip trailing unbracketed "- Official Audio" / "| Music Video" suffixes
            value = value.replace(TRAILING_NOISE_SUFFIX_REGEX, "")

            // Collapse whitespace and trim dangling separators
            value = value.replace(MULTI_SPACE_REGEX, " ")
            value = value.replace(DANGLING_EDGE_PUNCT_REGEX, "").trim()
            return value
        }

        /**
         * Parses (title, artist) pairs from a "left - right" title or filename.
         * When [allowMismatchSplit] is true, emits both (right, left) and (left, right) even if
         * [knownArtist] is a YouTube channel name that does not match either side.
         */
        fun parseArtistTitlePairs(
            raw: String,
            knownArtist: String?,
            allowMismatchSplit: Boolean = false
        ): List<Pair<String, String?>> {
            val preCleaned = raw.trim()
                .replace(AUDIO_EXTENSIONS_REGEX, "")
                .replace(EMOJI_AND_FLAGS_REGEX, " ")
                .replace(LEADING_QUESTION_MARKS_REGEX, "")
                .replace(REPEATED_QUESTION_MARKS_REGEX, " ")
                .replace(LEADING_TRACK_NUMBER_REGEX, "")
                .replace('_', ' ')
                .trim()
            if (preCleaned.isEmpty()) return emptyList()
            val sepMatch = ARTIST_TITLE_SEPARATOR_REGEX.find(preCleaned) ?: return emptyList()
            val left = preCleaned.substring(0, sepMatch.range.first).trim()
            val right = preCleaned.substring(sepMatch.range.last + 1).trim()
            if (left.isEmpty() || right.isEmpty()) return emptyList()

            val cleanLeftArtist = normalizeKnownTag(cleanSearchTitle(left), UNKNOWN_ARTISTS)
            val cleanRightArtist = normalizeKnownTag(cleanSearchTitle(right), UNKNOWN_ARTISTS)

            return if (knownArtist != null) {
                when {
                    artistsMatch(left, knownArtist) -> listOf(right to knownArtist)
                    artistsMatch(right, knownArtist) -> listOf(left to knownArtist)
                    allowMismatchSplit -> listOfNotNull(
                        cleanLeftArtist?.let { right to it },
                        cleanRightArtist?.let { left to it }
                    )
                    else -> emptyList()
                }
            } else {
                listOfNotNull(
                    cleanLeftArtist?.let { right to it },
                    cleanRightArtist?.let { left to it }
                )
            }
        }

        /**
         * Parses (title, artist) pairs from a filename, handling both "Artist - Title" and "Title - Artist".
         */
        fun parseFilenameCandidates(displayName: String, knownArtist: String?): List<Pair<String, String?>> {
            val cleaned = cleanSearchTitle(displayName)
            if (cleaned.isEmpty()) return emptyList()

            val sepMatch = ARTIST_TITLE_SEPARATOR_REGEX.find(cleaned)
            if (sepMatch == null) {
                return listOf(cleaned to knownArtist)
            }
            val left = cleaned.substring(0, sepMatch.range.first).trim()
            val right = cleaned.substring(sepMatch.range.last + 1).trim()
            if (left.isEmpty() || right.isEmpty()) return listOf(cleaned to knownArtist)

            val cleanLeftArtist = normalizeKnownTag(left, UNKNOWN_ARTISTS)
            val cleanRightArtist = normalizeKnownTag(right, UNKNOWN_ARTISTS)

            return if (knownArtist != null) {
                when {
                    artistsMatch(left, knownArtist) -> listOf(right to knownArtist)
                    artistsMatch(right, knownArtist) -> listOf(left to knownArtist)
                    else -> listOf(right to cleanLeftArtist, left to cleanRightArtist)
                }
            } else {
                listOfNotNull(
                    cleanLeftArtist?.let { right to it },
                    cleanRightArtist?.let { left to it }
                )
            }
        }

        fun isLikelyChannelArtist(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return false
            return isDownloadSiteName(trimmed) || CHANNEL_ARTIST_REGEX.containsMatchIn(trimmed)
        }

        fun normalizeForMatch(raw: String): String {
            // Strip Latin combining accents via NFD while keeping non-Latin marks (e.g., Japanese dakuten, Hindi/Arabic marks) intact
            val nfd = Normalizer.normalize(raw, Normalizer.Form.NFD)
            val strippedLatinAccents = nfd.replace(LATIN_COMBINING_MARKS_REGEX, "")
            val nfc = Normalizer.normalize(strippedLatinAccents, Normalizer.Form.NFC)
            return nfc.lowercase()
                .replace(APOSTROPHES_REGEX, "")
                .replace("&", " and ")
                .replace(MATCH_NON_ALNUM_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        fun recordToResult(record: LrclibRecordDto): LrclibResult {
            val trackName = (record.trackName ?: record.name).orEmpty()
            val artistName = record.artistName.orEmpty()
            val albumName = record.albumName.orEmpty()
            val synced = record.syncedLyrics?.trim()?.takeIf { it.isNotEmpty() }
            if (synced != null) {
                return LrclibResult.Found(
                    rawLyrics = synced,
                    isSynced = true,
                    recordId = record.id,
                    trackName = trackName,
                    artistName = artistName,
                    albumName = albumName,
                    durationSeconds = record.duration
                )
            }
            val plain = record.plainLyrics?.trim()?.takeIf { it.isNotEmpty() }
            if (plain != null) {
                return LrclibResult.Found(
                    rawLyrics = plain,
                    isSynced = false,
                    recordId = record.id,
                    trackName = trackName,
                    artistName = artistName,
                    albumName = albumName,
                    durationSeconds = record.duration
                )
            }
            if (record.instrumental) {
                return LrclibResult.Instrumental(
                    recordId = record.id,
                    trackName = trackName,
                    artistName = artistName,
                    albumName = albumName,
                    durationSeconds = record.duration
                )
            }
            return LrclibResult.NotFound
        }

        fun splitArtists(rawArtist: String): List<String> {
            val trimmed = rawArtist.trim()
            if (trimmed.isEmpty()) return emptyList()
            return MULTI_ARTIST_SEPARATOR_REGEX.split(trimmed)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }

        fun extractMainArtist(rawArtist: String): String {
            return splitArtists(rawArtist).firstOrNull().orEmpty()
        }

        /**
         * Matches whole artist names (never substrings).
         * Allows our main artist (first artist of [expectedArtist]) to appear anywhere in
         * [candidateArtist]'s listed artists (e.g., "Alan Walker" matches "K-391, Alan Walker & Tungevaag").
         */
        fun artistsMatch(candidateArtist: String, expectedArtist: String): Boolean {
            val normCand = normalizeForMatch(candidateArtist)
            val normExp = normalizeForMatch(expectedArtist)
            if (normCand.isEmpty() || normExp.isEmpty()) return false
            if (normCand == normExp) return true
            val expectedMain = normalizeForMatch(extractMainArtist(expectedArtist))
            if (expectedMain.isEmpty()) return false
            val candidateParts = splitArtists(candidateArtist).map(::normalizeForMatch).filter { it.isNotEmpty() }
            return expectedMain in candidateParts
        }

        /**
         * Resolves search title & artist without modifying stored track metadata.
         * If the cleaned title starts with "Artist - ":
         * - when the artist tag is unknown, splits into searchArtist = prefix, searchTitle = suffix;
         * - when the artist tag is known, strips the prefix only if it matches the known artist.
         */
        fun resolveSearchQuery(
            title: String,
            artist: String?,
            album: String?,
            displayName: String? = null
        ): ResolvedSearchQuery {
            val cleanedTitle = cleanSearchTitle(title)
                .ifBlank { displayName?.let(::cleanSearchTitle).orEmpty() }
            val knownArtist = normalizeKnownTag(artist, UNKNOWN_ARTISTS)
                ?.takeUnless(::isLikelyChannelArtist)
            val knownAlbum = normalizeKnownTag(album, UNKNOWN_ALBUMS)

            val sepMatch = ARTIST_TITLE_SEPARATOR_REGEX.find(cleanedTitle)
            if (sepMatch != null) {
                val prefix = cleanedTitle.substring(0, sepMatch.range.first).trim()
                val suffix = cleanedTitle.substring(sepMatch.range.last + 1).trim()
                if (prefix.isNotEmpty() && suffix.isNotEmpty()) {
                    if (knownArtist == null) {
                        return ResolvedSearchQuery(
                            searchTitle = suffix,
                            searchArtist = normalizeKnownTag(prefix, UNKNOWN_ARTISTS),
                            knownAlbum = knownAlbum,
                            didSplitArtistPrefix = true,
                            rawUnstrippedTitle = title
                        )
                    } else if (artistsMatch(prefix, knownArtist)) {
                        return ResolvedSearchQuery(
                            searchTitle = suffix,
                            searchArtist = knownArtist,
                            knownAlbum = knownAlbum,
                            didSplitArtistPrefix = true,
                            rawUnstrippedTitle = title
                        )
                    }
                }
            }

            return ResolvedSearchQuery(
                searchTitle = cleanedTitle,
                searchArtist = knownArtist,
                knownAlbum = knownAlbum,
                didSplitArtistPrefix = false,
                rawUnstrippedTitle = title
            )
        }

        fun selectBestMatch(
            candidates: List<LrclibRecordDto>,
            queryTitle: String,
            knownArtist: String?,
            durationMs: Long,
            knownAlbum: String? = null,
            alternateTitles: List<String> = emptyList(),
            onReject: ((LrclibRecordDto, String) -> Unit)? = null
        ): LrclibResult {
            if (candidates.isEmpty() || durationMs <= 0L) return LrclibResult.NotFound

            val allowedTitles = buildSet {
                normalizeForMatch(cleanSearchTitle(queryTitle)).takeIf { it.isNotEmpty() }?.let(::add)
                alternateTitles.forEach { alt ->
                    normalizeForMatch(cleanSearchTitle(alt)).takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
            if (allowedTitles.isEmpty()) return LrclibResult.NotFound

            val targetAlbum = knownAlbum?.let(::normalizeForMatch)?.takeIf { it.isNotEmpty() }
            val targetDurationSec = durationMs / 1000.0

            val eligible = candidates.mapNotNull { record ->
                val rawCandidateTitle = record.trackName ?: record.name
                if (rawCandidateTitle.isNullOrBlank()) {
                    onReject?.invoke(record, "empty candidate title")
                    return@mapNotNull null
                }
                val candidateTitle = normalizeForMatch(cleanSearchTitle(rawCandidateTitle))
                val candidateNoFeat = normalizeForMatch(stripFeaturing(cleanSearchTitle(rawCandidateTitle)))
                if (candidateTitle !in allowedTitles && candidateNoFeat !in allowedTitles) {
                    onReject?.invoke(record, "title mismatch (got '$candidateTitle', want $allowedTitles)")
                    return@mapNotNull null
                }

                val hasKnownArtist = !knownArtist.isNullOrBlank()
                if (hasKnownArtist) {
                    if (!artistsMatch(record.artistName.orEmpty(), knownArtist)) {
                        onReject?.invoke(record, "artist mismatch (got '${record.artistName}', want '$knownArtist')")
                        return@mapNotNull null
                    }
                }

                val candidateDuration = record.duration
                if (candidateDuration == null || candidateDuration <= 0.0) {
                    onReject?.invoke(record, "missing/invalid duration ($candidateDuration)")
                    return@mapNotNull null
                }
                val durationDiff = abs(candidateDuration - targetDurationSec)
                if (!hasKnownArtist && durationDiff > MAX_DURATION_DIFF_SECONDS) {
                    onReject?.invoke(record, "duration diff ${"%.2f".format(durationDiff)}s > ${MAX_DURATION_DIFF_SECONDS}s (unknown artist)")
                    return@mapNotNull null
                }

                val rawResult = recordToResult(record)
                val (result, tier) = when {
                    rawResult is LrclibResult.Found && rawResult.isSynced && durationDiff <= MAX_DURATION_DIFF_SECONDS -> {
                        rawResult to 0 // a. Synced within 2s
                    }
                    rawResult is LrclibResult.Found && rawResult.isSynced && hasKnownArtist && durationDiff <= EXTENDED_SYNCED_DURATION_DIFF_SECONDS -> {
                        rawResult to 1 // b. Synced within 5s (known artist required)
                    }
                    rawResult is LrclibResult.Found && !rawResult.isSynced && hasKnownArtist -> {
                        rawResult to 2 // c. Plain text (known artist required)
                    }
                    rawResult is LrclibResult.Found && rawResult.isSynced && hasKnownArtist && durationDiff > EXTENDED_SYNCED_DURATION_DIFF_SECONDS -> {
                        // c. Only synced exists and duration diff > 5s: strip timestamps and save as plain (isSynced = false)
                        val stripped = stripLrcTimestamps(rawResult.rawLyrics)
                        if (stripped.isEmpty()) {
                            onReject?.invoke(record, "no lyrics after stripping timestamps")
                            return@mapNotNull null
                        }
                        rawResult.copy(rawLyrics = stripped, isSynced = false) to 2
                    }
                    rawResult is LrclibResult.Instrumental && (durationDiff <= MAX_DURATION_DIFF_SECONDS || (hasKnownArtist && durationDiff <= EXTENDED_SYNCED_DURATION_DIFF_SECONDS)) -> {
                        rawResult to 3
                    }
                    else -> {
                        onReject?.invoke(record, "duration diff ${"%.2f".format(durationDiff)}s > ${MAX_DURATION_DIFF_SECONDS}s")
                        return@mapNotNull null
                    }
                }
                val albumMatches = if (targetAlbum != null) {
                    normalizeForMatch(record.albumName.orEmpty()) == targetAlbum
                } else {
                    false
                }
                Triple(result, tier, Pair(if (albumMatches) 0 else 1, durationDiff))
            }

            val best = eligible.minWithOrNull(
                compareBy<Triple<LrclibResult, Int, Pair<Int, Double>>> { it.second }
                    .thenBy { it.third.first }
                    .thenBy { it.third.second }
            )
            return best?.first ?: LrclibResult.NotFound
        }
    }
}
