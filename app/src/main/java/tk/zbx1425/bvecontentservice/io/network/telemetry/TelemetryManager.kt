package tk.zbx1425.bvecontentservice.io.network.telemetry

import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.io.hThread
import tk.zbx1425.bvecontentservice.io.log.Log
import java.io.IOException
import java.util.concurrent.Executors

object TelemetryManager {

    private val executor = Executors.newSingleThreadExecutor()

    fun send(payload: TelemetryEvent) {
        val sink = MetadataManager.telemetryMetadata ?: return
        val bodyJsonObj = JSONObject()
        payload.writePayload(bodyJsonObj)
        val body = bodyJsonObj.toString().toRequestBody("application/json".toMediaType())
        val request = HttpHelper.getBasicBuilder(sink.APIURL).post(body).build()
        executor.execute {
            try {
                HttpHelper.client.newCall(request).execute().use {
                    Log.i("BCSTelemetry", "Sent " + payload.type + " " + it.body?.string())
                }
            } catch (ignored: Exception) {

            }
        }
    }
}