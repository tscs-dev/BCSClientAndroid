package tk.zbx1425.bvecontentservice.io.network.telemetry

import android.os.Build
import org.json.JSONObject
import tk.zbx1425.bvecontentservice.io.PackLocalManager

class StartupTelemetryEvent : TelemetryEvent("startup") {

    override fun writePayload(jsonObject: JSONObject) {
        super.writePayload(jsonObject)
        jsonObject.put("android_sdk_int", android.os.Build.VERSION.SDK_INT)
        jsonObject.put("device_model", android.os.Build.MODEL)
        jsonObject.put("device_manufacturer", android.os.Build.MANUFACTURER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            jsonObject.put("device_cpu_abis", android.os.Build.SUPPORTED_ABIS.joinToString(", "))
        } else {
            jsonObject.put("device_cpu_abis", android.os.Build.CPU_ABI + ", " + android.os.Build.CPU_ABI2)
        }
        jsonObject.put("ext_storage_total", PackLocalManager.getTotalStorageSize())
        jsonObject.put("ext_storage_free", PackLocalManager.getAvailStorageSize())

        jsonObject.put("local_pack_files",
            JSONObject(PackLocalManager.getAllLocalPacks().associate {
                if (it.name.lowercase().startsWith(PackLocalManager.BCS_SUFFIX)) {
                    val parts = PackLocalManager.stripExtension(it.name).split(PackLocalManager.BCS_DELIMITER)
                    if (parts.count() > 3) {
                        parts[2] to PackLocalManager.decodeInvisibleString(parts[1])
                    } else {
                        it.name to "unknown"
                    }
                } else if (it.name.lowercase().startsWith(PackLocalManager.BCS_CHANGETRAIN_SUFFIX)) {
                    val parts = PackLocalManager.stripExtension(it.name).split(PackLocalManager.BCS_DELIMITER)
                    if (parts.count() > 3) {
                        (parts[1] + ";" + parts[2]) to "change_train"
                    } else {
                        it.name to "change_train"
                    }
                } else {
                    it.name to "user"
                }
            })
        )
    }
}