//  This file is part of BVE Content Service Client (BCSC).
//
//  BCSC is free software: you can redistribute it and/or modify
//  it under the terms of the GNU General Public License as published by
//  the Free Software Foundation, either version 3 of the License, or
//  (at your option) any later version.
//
//  BCSC is distributed in the hope that it will be useful,
//  but WITHOUT ANY WARRANTY; without even the implied warranty of
//  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//  GNU General Public License for more details.
//
//  You should have received a copy of the GNU General Public License
//  along with BCSC.  If not, see <https://www.gnu.org/licenses/>.

package tk.zbx1425.bvecontentservice.api

import Identification
import android.webkit.WebSettings
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.BuildConfig
import tk.zbx1425.bvecontentservice.api.model.SourceMetadata
import tk.zbx1425.bvecontentservice.getPreference
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.replace
import java.io.InputStream
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object HttpHelper {
    val client: OkHttpClient = OkHttpClient.Builder().ignoreAllSSLErrors().build()
    val cachedResponse = SimpleStringMap()

    /* private val requestInterceptMap: Map<String, String> = mapOf(
        //NICELY DONE!
        "ajax.googleapis.com/ajax/libs/jquery" to "cdn.staticfile.org/jquery",
        "maxcdn.bootstrapcdn.com/bootstrap" to "cdn.staticfile.org/twitter-bootstrap",
        "translate.google.com" to "127.0.0.1",
        "platform.twitter.com" to "127.0.0.1"
    ) */
    private val requestInterceptMap: Map<String, String> = emptyMap()
    const val REFERER = "https://anti-hotlink.zbx1425.cn"
    val uaPrefix = "HmmsimRoutes/" + BuildConfig.VERSION_NAME + " (X-BCS-UUID=" + Identification.deviceID + ";) "
    val deviceUA = (uaPrefix + if (android.os.Build.VERSION.SDK_INT < 19) {
        val systemInfo = System.getProperty("http.agent")
        "Mozilla/5.0 ($systemInfo) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/33.0.0.0 Mobile Safari/537.36"
    } else {
        WebSettings.getDefaultUserAgent(ApplicationContext.context)
    }) ?: ("Mozilla/5.0 (Linux; Android 4.4.4; SAMSUNG-SM-N900A Build/tt) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/33.0.0.0 Mobile Safari/537.36")

    fun fetchApiArray(source: SourceMetadata, sub: String): JSONArray? {
        return JSONArray(fetchApiString(source, sub) ?: return null)
    }

    fun fetchApiObject(source: SourceMetadata, sub: String): JSONObject? {
        return JSONObject(fetchApiString(source, sub) ?: return null)
    }

    fun fetchApiString(source: SourceMetadata, sub: String): String? {
        val url = //if (ManagerConfig.reverseProxy && source.APIRProxy != "") {
        //Log.i("BCSHttpHelper", "Built request with RPROXY "+source.APIRProxy)
        //source.APIRProxy.trim() + sub
            //} else {
            source.APIURL.trim() + sub
        //}
        return fetchString(source, url)
    }

    fun fetchArray(url: String): JSONArray? {
        return JSONArray(fetchString(url) ?: return null)
    }

    fun fetchObject(url: String): JSONObject? {
        return JSONObject(fetchString(url) ?: return null)
    }

    fun fetchString(source: SourceMetadata, url: String): String? {
        if (source.APIType == "httpBasicAuth") {
            if (cachedResponse[source.Username + "@" + url] != null) return cachedResponse[source.Username + "@" + url]
            Log.i("BCSNetwork", "Requested " + source.Username + "@" + url)
        } else {
            if (cachedResponse[url] != null) return cachedResponse[url]
            Log.i("BCSNetwork", "Requested " + url)
        }
        val request = getBasicBuilder(url).build()
        getSourceClient(source).newCall(request).execute().use {
            return it.body?.string() ?: return null
        }
    }

    fun fetchString(url: String): String? {
        if (cachedResponse[url] != null) return cachedResponse[url]
        Log.i("BCSNetwork", "Requested " + url)
        val request = getBasicBuilder(url).build()
        client.newCall(request).execute().use {
            return it.body?.string() ?: return null
        }
    }

    fun openResponse(source: SourceMetadata?, url: String): Response {
        val request: Request = getBasicBuilder(url).build()
        return if (source != null) {
            getSourceClient(source).newCall(request).execute()
        } else {
            client.newCall(request).execute()
        }
    }

    fun getBasicBuilder(url: String, noHack: Boolean = false): Request.Builder {
        val builder = if (getPreference("interceptRequest", true)) {
            Request.Builder().url(url.replace(requestInterceptMap))
        } else {
            Request.Builder().url(url)
        }
        return builder
            .header("User-Agent", deviceUA)
            .header("Referer", REFERER)
            .header("X-BCS-UUID", Identification.deviceID)
            .header("X-BCS-CHECKSUM", Identification.getDateChecksum())
            .header("X-BCS-VERSION", BuildConfig.VERSION_NAME)
    }

    fun shouldInterceptRequest(url: String): Boolean {
        if (!getPreference("interceptRequest", true)) return false
        requestInterceptMap.forEach { if (url.contains(it.key)) return true }
        return false
    }

    fun getSourceClient(source: SourceMetadata): OkHttpClient {
        return when (source.APIType) {
            "httpSimple" -> client
            "httpBasicAuth" -> OkHttpClient.Builder()
                .ignoreAllSSLErrors()
                .authenticator { route: Route?, response: Response ->
                    val credential: String = Credentials.basic(source.Username, source.Password)
                    response.request.newBuilder()
                        .header("Authorization", credential).build()
                }.build()
            else -> throw IllegalArgumentException("Bad APIType! " + source.APIType)
        }
    }

    fun OkHttpClient.Builder.ignoreAllSSLErrors(): OkHttpClient.Builder {
        val naiveTrustManager = object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            override fun checkClientTrusted(certs: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(certs: Array<X509Certificate>, authType: String) = Unit
        }

        val insecureSocketFactory = SSLContext.getInstance("TLSv1.2").apply {
            val trustAllCerts = arrayOf<TrustManager>(naiveTrustManager)
            init(null, trustAllCerts, SecureRandom())
        }.socketFactory

        sslSocketFactory(insecureSocketFactory, naiveTrustManager)
        hostnameVerifier(HostnameVerifier { _, _ -> true })
        return this
    }
}