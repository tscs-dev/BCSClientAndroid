package tk.zbx1425.bvecontentservice.io.network

import Identification
import tk.zbx1425.bvecontentservice.BuildConfig
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.api.model.IndexMetadata
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.getPreference
import tk.zbx1425.bvecontentservice.io.hThread
import tk.zbx1425.bvecontentservice.io.log.Log
import java.net.URLEncoder
import java.util.TreeMap

object UGCManager {
    fun getActiveUGCServer(): IndexMetadata? {
        val ugcEnabled = getPreference("useUGCSource", true)
        return if (ugcEnabled && MetadataManager.ugcServers.count() > 0) {
            MetadataManager.ugcServers[0]
        } else {
            null
        }
    }

    fun getURL(metadata: PackageMetadata, action: String = ""): String? {
        val server = getActiveUGCServer() ?: return null
        return if (action == "") {
            String.format(
                "%s?pkg=%s&ver=%s&author=%s&uuid=%s", server.APIURL,
                URLEncoder.encode(metadata.ID, "UTF-8"),
                URLEncoder.encode(metadata.Version.get(), "UTF-8"),
                URLEncoder.encode(metadata.Author.ID, "UTF-8"),
                URLEncoder.encode(Identification.deviceID, "UTF-8")
            )
        } else {
            String.format(
                "%s?pkg=%s&ver=%s&author=%s&uuid=%s&act=%s", server.APIURL,
                URLEncoder.encode(metadata.ID, "UTF-8"),
                URLEncoder.encode(metadata.Version.get(), "UTF-8"),
                URLEncoder.encode(metadata.Author.ID, "UTF-8"),
                URLEncoder.encode(Identification.deviceID, "UTF-8"),
                URLEncoder.encode(action, "UTF-8")
            )
        }
    }

    fun runActionAsync(metadata: PackageMetadata, action: String) {
        val url = getURL(metadata, action) ?: return
        val devID = Identification.deviceID
        val checkSum = Identification.getChecksum(metadata)
        hThread {
            try {
                val request = HttpHelper.getBasicBuilder(url)
                    .header("X-BCS-UUID", devID)
                    .header("X-BCS-CHECKSUM", checkSum)
                    .header("X-BCS-VERSION", BuildConfig.VERSION_NAME)
                    .build()
                val result = HttpHelper.client.newCall(request).execute().use {
                    it.body?.string()
                }
                Log.i("BCSUGC", result ?: "NOINFO")
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }.start()
    }

    var popSequence: Array<String> = arrayOf()
    var popInfoMap: HashMap<String, Pair<Int, Int>> = hashMapOf()
    fun fetchPopSequence() {
        popSequence = arrayOf()
        try {
            val server = getActiveUGCServer() ?: return
            val array = HttpHelper.fetchArray(server.APIURL + "?act=popseq2") ?: return
            popSequence = Array(array.length()) { array.getJSONObject(it).getString("PKG") }
            popInfoMap = HashMap(array.length())
            for (i in 0 until array.length()) {
                popInfoMap[array.getJSONObject(i).getString("PKG")] = Pair(
                    array.getJSONObject(i).getInt("VIEW"),
                    array.getJSONObject(i).getInt("DOWNLOAD")
                )
            }
        } catch (ex: Exception) {
            Log.e("FetchPopSequence", ex.toString())
        }
    }

}