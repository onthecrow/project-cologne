package com.onthecrow.projectcologne.core.playback

/** A word of a line and when it is sung. [text] keeps the space after it, so a line's words make up its text. */
data class LyricsWord(val startMs: Long, val text: String)

/**
 * One line of a song's text. [startMs] is when it is sung, null when the text has no timing; [endMs] when
 * it ends, when the source says. [words], when the source times them, make up [text] exactly.
 */
data class LyricsLine(
    val startMs: Long?,
    val text: String,
    val endMs: Long? = null,
    val words: List<LyricsWord>? = null,
)

/**
 * A song's text, in the order it is sung, and where it came from (for the screen to credit). [id] tells
 * it from the song's other texts (another language, another hand's timing) and stays the same between
 * loads, so a choice among them can be kept. [album] and [durationMs]: of the recording it was timed to,
 * when the source says.
 */
data class Lyrics(
    val lines: List<LyricsLine>,
    val source: String,
    val id: String = source,
    val album: String? = null,
    val durationMs: Long? = null,
) {
    /** Every line knows when it is sung: the screen can follow along and seek by line. */
    val isSynced: Boolean get() = lines.isNotEmpty() && lines.all { it.startMs != null }

    /** Words are timed too: the line being sung can fill in word by word. */
    val isWordSynced: Boolean get() = isSynced && lines.any { it.words != null }
}

/** Why texts online couldn't be had. */
enum class LyricsError {
    /** No network, or the service out of reach. */
    NoConnection,

    /** The service didn't answer in time. */
    Timeout,

    /** Asked too often: it takes no more for a while. */
    RateLimited,

    /** It answered with an error. */
    ServiceError,
}

/** The texts found for a song, and why none could be had online when that failed: [variants] may still hold the file's own. */
data class LyricsResult(val variants: List<Lyrics>, val error: LyricsError? = null)

/** Finds the texts of the song at a local address: in the file, beside it, or online. */
interface LyricsLoader {
    /**
     * Every text found, the best to show first. The file's own are read each time; those online are asked
     * for once per song and kept, so they are there offline after, and aren't asked for again. Finding
     * none online is asked again after a while. [durationMs], when known, tells versions of a song apart.
     */
    suspend fun load(uri: String, durationMs: Long?): LyricsResult

    /** The address of each song whose texts online were just found and kept: a load now gets them without asking. */
    val saved: kotlinx.coroutines.flow.Flow<String>
}

/** Where song texts may come from. */
interface LyricsSettings {
    /** Whether a song with no text of its own may have one looked up online. On by default. */
    val isOnlineLookupEnabled: kotlinx.coroutines.flow.StateFlow<Boolean>

    fun setOnlineLookupEnabled(enabled: Boolean)

    /** The [Lyrics.id] the user chose for the song at [uri], when they chose one of several; then each new choice. */
    fun chosenLyrics(uri: String): kotlinx.coroutines.flow.Flow<String?>

    fun setChosenLyrics(uri: String, id: String)
}
