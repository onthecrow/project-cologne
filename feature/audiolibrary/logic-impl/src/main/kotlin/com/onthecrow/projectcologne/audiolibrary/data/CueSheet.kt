package com.onthecrow.projectcologne.audiolibrary.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * A CUE sheet: the tracks of an album kept as one file (an image of the CD), where each starts in it and
 * what it is called. Only what the library shows is read.
 */
internal data class CueSheet(
    val title: String?,
    val performer: String?,
    val files: List<File>,
) {
    data class File(val name: String, val tracks: List<Track>)

    data class Track(val number: Int, val title: String?, val performer: String?, val startMs: Long)

    companion object {
        /** Old sheets are in the system's code page of the time: Cyrillic ones in Windows-1251. */
        private val FALLBACK_CHARSET: Charset = Charset.forName("windows-1251")

        fun parse(bytes: ByteArray): CueSheet = parse(decode(bytes))

        fun parse(text: String): CueSheet {
            var title: String? = null
            var performer: String? = null
            val files = mutableListOf<File>()
            var fileName: String? = null
            val tracks = mutableListOf<Track>()
            var track: Track? = null

            fun endTrack() {
                track?.takeIf { it.startMs >= 0 }?.let(tracks::add)
                track = null
            }

            fun endFile() {
                endTrack()
                fileName?.let { files += File(it, tracks.toList()) }
                tracks.clear()
            }

            for (raw in text.lineSequence()) {
                val line = raw.trim()
                val command = line.substringBefore(' ').uppercase()
                val rest = line.substringAfter(' ', "").trim()
                when (command) {
                    "FILE" -> {
                        endFile()
                        fileName = fileNameOf(rest)
                    }
                    "TRACK" -> {
                        endTrack()
                        track = Track(rest.substringBefore(' ').toIntOrNull() ?: (tracks.size + 1), null, null, -1)
                    }
                    "TITLE" -> {
                        val value = unquote(rest).takeIf(String::isNotBlank)
                        val current = track
                        if (current != null) track = current.copy(title = value) else title = value
                    }
                    "PERFORMER" -> {
                        val value = unquote(rest).takeIf(String::isNotBlank)
                        val current = track
                        if (current != null) track = current.copy(performer = value) else performer = value
                    }
                    // INDEX 01 is where the track starts; 00, the pause before it, is left to the one before.
                    "INDEX" -> {
                        val (number, time) = rest.split(Regex("\\s+")).let { it.getOrNull(0) to it.getOrNull(1) }
                        if (number?.toIntOrNull() == 1) time?.let(::timeMs)?.let { ms -> track = track?.copy(startMs = ms) }
                    }
                }
            }
            endFile()
            return CueSheet(title, performer, files)
        }

        /** UTF-8 when it is valid UTF-8 (a byte order mark or not), the old code page otherwise. */
        private fun decode(bytes: ByteArray): String {
            val hasBom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
            val body = if (hasBom) ByteBuffer.wrap(bytes, 3, bytes.size - 3) else ByteBuffer.wrap(bytes)
            return try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(body)
                    .toString()
            } catch (error: CharacterCodingException) {
                String(bytes, FALLBACK_CHARSET)
            }
        }

        /** `"Name.ape" WAVE`, or a name without quotes and the type after the last space. */
        private fun fileNameOf(rest: String): String =
            if (rest.startsWith('"')) rest.substring(1).substringBefore('"') else rest.substringBeforeLast(' ')

        private fun unquote(value: String): String =
            if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) value.substring(1, value.length - 1) else value

        /** `mm:ss:ff`, frames being 1/75 of a second. */
        private fun timeMs(time: String): Long? {
            val parts = time.split(':').map { it.toLongOrNull() ?: return null }
            if (parts.size != 3) return null
            val (minutes, seconds, frames) = parts
            return (minutes * 60 + seconds) * 1000 + frames * 1000 / 75
        }
    }
}
