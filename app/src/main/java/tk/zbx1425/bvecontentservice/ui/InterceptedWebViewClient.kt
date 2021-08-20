package tk.zbx1425.bvecontentservice.ui

import android.net.Uri
import android.os.Build
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.nullify
import tk.zbx1425.bvecontentservice.replace
import tk.zbx1425.bvecontentservice.ui.component.AutoSizeWebView

open class InterceptedWebViewClient : WebViewClient() {

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            if (!HttpHelper.shouldInterceptRequest(request.url.toString())) return null
            return try {
                val builder = HttpHelper.getBasicBuilder(request.url.toString(), true)
                request.requestHeaders.forEach { builder.header(it.key, it.value) }
                HttpHelper.client.newCall(builder.build()).execute().use {
                    return WebResourceResponse(
                        it.header("Content-Type")?.substringBefore(";")
                            ?: ApplicationContext.context.contentResolver.getType(request.url) ?: "text/html",
                        it.header("Content-Type")?.substringAfter("charset=", "")?.nullify()?.trim()
                            ?: it.header("Content-Encoding") ?: "UTF-8", it.body?.byteStream()
                    )
                }
            } catch (ex: Exception) {
                Log.i("BCSWebView", "Non-fatal network fault: " + ex.message)
                WebResourceResponse("", "", null)
            }
        }
        return super.shouldInterceptRequest(view, request)
    }

    override fun shouldInterceptRequest(view: WebView, url: String): WebResourceResponse? {
        if (!HttpHelper.shouldInterceptRequest(url)) return null
        return try {
            val builder = HttpHelper.getBasicBuilder(url, true)
            HttpHelper.client.newCall(builder.build()).execute().use {
                return WebResourceResponse(
                    it.header("Content-Type")?.substringBefore(";")
                        ?: ApplicationContext.context.contentResolver.getType(Uri.parse(url)) ?: "text/html",
                    it.header("Content-Type")?.substringAfter("charset=", "")?.nullify()?.trim()
                        ?: it.header("Content-Encoding") ?: "UTF-8", it.body?.byteStream()
                )
            }
        } catch (ex: Exception) {
            Log.i("BCSWebView", "Non-fatal network fault: " + ex.message)
            WebResourceResponse("", "", null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.KITKAT)
    override fun onPageFinished(view: WebView?, url: String?) {
        if (view is AutoSizeWebView) {
            view.measurePage()
        }
        super.onPageFinished(view, url)
    }
}