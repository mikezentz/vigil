package com.example.data.lightning

/**
 * Blitzortung global lightning stream decoder.
 *
 * Frames arrive LZW-compressed into a string where code points >= 256 refer to
 * dictionary entries (port of the decoder in Blitzortung's web client).
 */
object BlitzortungDecoder {

    data class Strike(
        val latitude: Double,
        val longitude: Double,
        val timeMs: Long
    )

    // Precompiled once: the global stream is high-volume, so no per-frame Regex work.
    private val numberPatterns = mapOf(
        "lat" to Regex("\"lat\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)"),
        "lon" to Regex("\"lon\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)"),
        "time" to Regex("\"time\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)")
    )

    fun decodeLzw(input: String, maxChars: Int = Int.MAX_VALUE): String {
        if (input.isEmpty()) return input
        val dict = HashMap<Int, String>()
        var c = input.substring(0, 1)
        var prev = c
        val out = StringBuilder(input.length * 3).append(c)
        var nextCode = 256
        for (i in 1 until input.length) {
            val code = input[i].code
            val entry = when {
                code < 256 -> input[i].toString()
                dict.containsKey(code) -> dict.getValue(code)
                else -> prev + c
            }
            out.append(entry)
            c = entry.substring(0, 1)
            dict[nextCode++] = prev + c
            prev = entry
            if (out.length >= maxChars) break
        }
        return out.toString()
    }

    /**
     * Extracts only the strike's top-level lat/lon/time without a full JSON parse —
     * the global stream is high-volume and frames carry a large `sig` array whose
     * station entries also contain lat/lon/time keys. The strike's own fields always
     * appear first in the frame, so the FIRST occurrence of each key is the strike's.
     */
    fun parseStrike(decodedJson: String): Strike? {
        val lat = extractNumber(decodedJson, "lat") ?: return null
        val lon = extractNumber(decodedJson, "lon") ?: return null
        val time = extractNumber(decodedJson, "time") ?: return null
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return null
        if (time <= 0.0) return null
        // Blitzortung sends nanoseconds; convert to ms when the value is clearly ns.
        val timeMs = if (time > 1_700_000_000_000_000.0) time / 1_000_000.0 else time
        return Strike(latitude = lat, longitude = lon, timeMs = timeMs.toLong())
    }

    private fun extractNumber(json: String, key: String): Double? {
        return numberPatterns[key]?.find(json)?.groupValues?.get(1)?.toDoubleOrNull()
    }
}
