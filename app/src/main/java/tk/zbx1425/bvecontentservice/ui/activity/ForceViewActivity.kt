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

package tk.zbx1425.bvecontentservice.ui.activity

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.databinding.ActivityWebviewBinding
import tk.zbx1425.bvecontentservice.getPreference
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.FetchDownloadManager
import tk.zbx1425.bvecontentservice.io.network.PackDownloadManager
import tk.zbx1425.bvecontentservice.ui.InterceptedWebViewClient
import java.net.URL
import java.net.URLDecoder


class ForceViewActivity : AppCompatActivity() {

    lateinit var binding: ActivityWebviewBinding

    lateinit var metadata: PackageMetadata
    var guidedDownload: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWebviewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        metadata = intent.getSerializableExtra("metadata") as PackageMetadata
        guidedDownload = metadata.GuidedDownload || metadata.SourceChoose
        if (metadata.ForceView || metadata.NoFile || guidedDownload) binding.continueButton.visibility = View.GONE
        binding.continueButton.setOnClickListener {
            setResult(Activity.RESULT_OK, Intent().putExtra("url", metadata.File))
            finish()
        }
        binding.webView.settings.javaScriptEnabled = getPreference("enableJavascript", true)
        binding.webView.settings.userAgentString = HttpHelper.deviceUA
        if (Build.VERSION.SDK_INT >= 21) {
            binding.webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        binding.webView.webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                setTitle(title)
            }
        }
        binding.webView.webViewClient = object : InterceptedWebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                binding.loadingProgress.visibility = View.VISIBLE
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                binding.loadingProgress.visibility = View.GONE
                super.onPageFinished(view, url)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, url: String): Boolean {
                if (url == resources.getString(R.string.url_start_download)) {
                    if (!metadata.NoFile) {
                        Log.i("BCSWeb", "Got result url " + url)
                        setResult(Activity.RESULT_OK, Intent().putExtra("url", metadata.File))
                        finish()
                    }
                    return true
                }
                if (url.endsWith("bcs_hint_start_download")) {
                    Log.i("BCSWeb", "Got result url " + url)
                    setResult(
                        Activity.RESULT_OK, Intent().putExtra("url", url)
                            .putExtra("cookie", CookieManager.getInstance().getCookie(url))
                            .putExtra("referer", binding.webView.url)
                    )
                    finish()
                }
                return super.shouldOverrideUrlLoading(view, url)
            }

        }
        binding.webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            Log.i("BCSWeb", "DownloadListener Called")
            if (!guidedDownload) return@setDownloadListener
            var fileName = URLDecoder.decode(
                contentDisposition.replaceFirst(
                    "(?i)^.*filename=\"?([^\"]+)\"?.*$", "$1"
                ), "UTF-8"
            )
            if (fileName == "") fileName = URL(url).path
            if (!metadata.SourceChoose) {
                if (!fileName.endsWith(".zip", true)) return@setDownloadListener
            }
            Log.i("BCSWeb", "Got result url " + url)
            setResult(
                Activity.RESULT_OK, Intent().putExtra("url", url)
                    .putExtra("cookie", CookieManager.getInstance().getCookie(url))
                    .putExtra("referer", binding.webView.url)
            )
            finish()
        }
        if (guidedDownload) {
            if (metadata.SourceChoose) {
                if (PackDownloadManager.useFetchDM) {
                    Log.i("BCSWeb", "Loading url " + metadata.File + "?src=choose&fetch=" + FetchDownloadManager.FETCH_VER)
                    binding.webView.loadUrl(metadata.File + "?src=choose&fetch=" + FetchDownloadManager.FETCH_VER)
                } else {
                    Log.i("BCSWeb", "Loading url " + metadata.File + "?src=choose")
                    binding.webView.loadUrl(metadata.File + "?src=choose")
                }
            } else {
                binding.webView.loadUrl(if (metadata.File_REL != "") metadata.File; else metadata.Homepage)
            }
        } else {
            binding.webView.loadUrl(metadata.Homepage)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK) {
            if (binding.webView.canGoBack()) {
                binding.webView.goBack()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        binding.webView.destroy()
    }
}