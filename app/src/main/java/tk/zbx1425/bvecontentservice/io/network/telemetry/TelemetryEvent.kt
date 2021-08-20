package tk.zbx1425.bvecontentservice.io.network.telemetry

import Identification
import org.json.JSONObject
import tk.zbx1425.bvecontentservice.BuildConfig
import java.text.CharacterIterator
import java.text.SimpleDateFormat
import java.text.StringCharacterIterator
import java.util.Date
import java.util.Locale


abstract class TelemetryEvent(val type: String) {

    open fun writePayload(jsonObject: JSONObject) {
        jsonObject.put("type", type)
        jsonObject.put("uuid", Identification.deviceID)
        jsonObject.put("version", BuildConfig.VERSION_NAME)
        jsonObject.put("date_checksum", Identification.getDateChecksum())
        jsonObject.put("timestamp", Date().time / 1000)
        jsonObject.put("timestamp_human",
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date()))
    }

    fun send() {
        TelemetryManager.send(this)
    }

    protected fun humanByteSize(bytes: Long): String {
        val absB = if (bytes == Long.MIN_VALUE) Long.MAX_VALUE else Math.abs(bytes)
        if (absB < 1024) {
            return "$bytes B"
        }
        var value = absB
        val ci: CharacterIterator = StringCharacterIterator("KMGTPE")
        var i = 40
        while (i >= 0 && absB > 0xfffccccccccccccL shr i) {
            value = value shr 10
            ci.next()
            i -= 10
        }
        value *= java.lang.Long.signum(bytes).toLong()
        return String.format("%.1f %ciB", value / 1024.0, ci.current())
    }
}