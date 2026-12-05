package com.onthecrow.projectcologne.core.designsystem.component

/**
 * The heights of [count] bars, 0 to 1, from loudness [levels] (decibels scaled to 0..1, evenly through a
 * track). Mastered music is about as loud all through, a few seconds at a time: drawn as it is, every bar
 * comes out the same. So each bar is drawn by its standing rather than its loudness:
 *
 * - against the whole track, by rank, so the quietest bar is lowest and the loudest highest and the rest
 *   are spread evenly between: quiet verses, loud choruses;
 * - against its neighbours, by rank of how much louder or quieter it is than the bars round it, so a
 *   beat or a break stands out where the part as a whole is even.
 *
 * Half of each, over a floor, so no bar of the music lies flat. What is far quieter than the loudest bar,
 * a pause or the silence at the ends, lies flat.
 *
 * While the levels are read, some are NaN: a bar with any of them is NaN too, and the rest are drawn
 * against each other alone, to be drawn again as more come.
 */
internal object WaveformContrast {
    /** The bars on either side a bar is weighed against. */
    private const val NEIGHBOURS = 4

    /** How much of a bar's height is its standing among its neighbours; the rest is among all. */
    private const val LOCAL_SHARE = 0.5f

    /** The lowest a bar of the music is. */
    private const val FLOOR = 0.08f

    /** Quieter than this under the loudest bar (40 dB of the levels' 60) is a pause. */
    private const val SILENCE = 40f / 60f

    /** Bars nearer than this in loudness rank alike. */
    private const val TIE = 0.0005f

    fun bars(levels: FloatArray, count: Int): FloatArray {
        if (levels.isEmpty() || count <= 0) return FloatArray(count.coerceAtLeast(0))
        val loudness = FloatArray(count) { bar ->
            val from = (bar.toLong() * levels.size / count).toInt().coerceAtMost(levels.size - 1)
            val to = maxOf(from + 1, ((bar + 1).toLong() * levels.size / count).toInt()).coerceAtMost(levels.size)
            var sum = 0f
            for (i in from until to) sum += levels[i]
            sum / (to - from)
        }
        val loudest = loudness.filter { !it.isNaN() }.maxOrNull() ?: return FloatArray(count) { Float.NaN }
        val isMusic = BooleanArray(count) { loudness[it] > 0f && loudness[it] >= loudest - SILENCE }
        val music = (0 until count).filter { isMusic[it] }
        if (music.isEmpty()) return FloatArray(count) { if (loudness[it].isNaN()) Float.NaN else 0f }
        // Pauses are left out of both: they would lift every bar of the music.
        val overall = ranks(music.map { loudness[it] })
        val local = ranks(music.map { bar -> loudness[bar] - neighbourhood(loudness, isMusic, bar) })
        val heights = FloatArray(count) { if (loudness[it].isNaN()) Float.NaN else 0f }
        music.forEachIndexed { index, bar ->
            heights[bar] = FLOOR + (1 - FLOOR) * ((1 - LOCAL_SHARE) * overall[index] + LOCAL_SHARE * local[index])
        }
        return heights
    }

    /** How loud the music round [bar] is, itself among it. */
    private fun neighbourhood(loudness: FloatArray, isMusic: BooleanArray, bar: Int): Float {
        var sum = 0f
        var count = 0
        for (i in (bar - NEIGHBOURS).coerceAtLeast(0)..(bar + NEIGHBOURS).coerceAtMost(loudness.size - 1)) {
            if (isMusic[i]) {
                sum += loudness[i]
                count++
            }
        }
        return sum / count
    }

    /** Each value's place among [values], 0 (the least) to 1 (the most); alike values share theirs. */
    private fun ranks(values: List<Float>): FloatArray {
        val ranks = FloatArray(values.size)
        if (values.size == 1) {
            ranks[0] = 1f
            return ranks
        }
        val order = values.indices.sortedBy { values[it] }
        var start = 0
        while (start < order.size) {
            var end = start
            while (end + 1 < order.size && values[order[end + 1]] - values[order[start]] <= TIE) end++
            val rank = (start + end) / 2f / (order.size - 1)
            for (i in start..end) ranks[order[i]] = rank
            start = end + 1
        }
        return ranks
    }
}
