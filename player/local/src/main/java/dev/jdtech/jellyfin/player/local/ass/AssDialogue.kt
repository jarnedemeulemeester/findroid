package dev.jdtech.jellyfin.player.local.ass

/** Media3 prepends a zero start and relative end to Matroska's ReadOrder,Layer,... packet. */
internal class AssDialogue
private constructor(
    val startUs: Long,
    val durationMs: Long,
    val readOrder: Int,
    val data: ByteArray,
    val offset: Int,
) {
    val endUs = startUs + durationMs * 1000

    companion object {
        private val prefix = Regex("""^Dialogue: 0:00:00:00,(\d):(\d\d):(\d\d)[:.](\d\d),(\d+),""")

        fun parse(startUs: Long, data: ByteArray): AssDialogue? {
            val match =
                prefix.find(data.decodeToString(endIndex = minOf(data.size, 48))) ?: return null
            val (hours, minutes, seconds, centiseconds, order) = match.destructured
            val durationMs =
                hours.toLong() * 3_600_000 +
                    minutes.toLong() * 60_000 +
                    seconds.toLong() * 1000 +
                    centiseconds.toLong() * 10
            if (durationMs == 0L) return null
            val offset = match.groups[5]!!.range.first
            return AssDialogue(
                startUs,
                durationMs,
                order.toIntOrNull() ?: return null,
                data,
                offset,
            )
        }
    }
}
