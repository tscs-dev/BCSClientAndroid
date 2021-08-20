package tk.zbx1425.bvecontentservice.io.network.telemetry

import org.json.JSONObject

class PackageRemoveTelemetryEvent(private val pkgVsId: String) : TelemetryEvent("package_remove") {

    override fun writePayload(jsonObject: JSONObject) {
        super.writePayload(jsonObject)
        jsonObject.put("pkg_vs_id", pkgVsId)
    }
}