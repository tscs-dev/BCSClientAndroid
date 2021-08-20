package tk.zbx1425.bvecontentservice.io

import Identification
import android.os.Build
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import tk.zbx1425.bvecontentservice.BuildConfig
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.MetadataManager
import java.text.SimpleDateFormat
import java.util.*

fun sendReport(text: String, type: String) {
    val metadata = MetadataManager.updateMetadata
    if (metadata != null && metadata.CrashReport_REL != "") {
        hThread {
            val body = RequestBody.create(
                "text/plain".toMediaTypeOrNull(),
                String.format(
                    "UUID: %s\nSDK : %s (%s)\nDEV : %s %s\n\n%s",
                    Identification.deviceID,
                    Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
                    Build.BRAND, Build.MODEL,
                    text
                )
            )
            try {
                val builder = HttpHelper.getBasicBuilder(
                    String.format(
                        metadata.CrashReport,
                        type, "and" + BuildConfig.VERSION_NAME, SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    )
                )
                val request = when (metadata.ReportMethod) {
                    "DAV" -> builder.put(body).build()
                    else -> builder.post(body).build()
                }
                HttpHelper.client.newCall(request).execute()
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }.start()
    }
}


fun hThread(r: () -> Unit): Thread{
    val thread = Thread(r)
    return thread
}