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

package tk.zbx1425.bvecontentservice

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.app.SearchManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import com.google.android.material.snackbar.Snackbar
import com.karumi.dexter.Dexter
import com.karumi.dexter.PermissionToken
import com.karumi.dexter.listener.PermissionDeniedResponse
import com.karumi.dexter.listener.PermissionGrantedResponse
import com.karumi.dexter.listener.PermissionRequest
import com.karumi.dexter.listener.single.CompositePermissionListener
import com.karumi.dexter.listener.single.DialogOnDeniedPermissionListener
import com.karumi.dexter.listener.single.PermissionListener
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.databinding.ActivityMainBinding
import tk.zbx1425.bvecontentservice.databinding.ActivityWebviewBinding
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.ui.SectionsPagerAdapter
import tk.zbx1425.bvecontentservice.ui.activity.AboutActivity
import tk.zbx1425.bvecontentservice.ui.activity.LoaderActivity
import tk.zbx1425.bvecontentservice.ui.activity.PackDetailActivity
import tk.zbx1425.bvecontentservice.ui.activity.SettingActivity
import tk.zbx1425.bvecontentservice.ui.component.InfoFragment
import kotlin.system.exitProcess


class MainActivity : AppCompatActivity() {

    private lateinit var searchView: SearchView
    private lateinit var sectionsPagerAdapter: SectionsPagerAdapter
    private var mExitTime: Long = 0

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appLinkAction = intent.action
        val appLinkData = intent.data
        val packID = appLinkData?.getQueryParameter("id")

        if (!MetadataManager.initialized) {
            requestPermission {
                val intent = Intent(this, LoaderActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (Intent.ACTION_VIEW == appLinkAction) {
                    intent.action = Intent.ACTION_VIEW
                    intent.data = appLinkData
                }
                startActivity(intent)
                finish()
            }
        } else if (Intent.ACTION_VIEW == appLinkAction &&
            MetadataManager.packMap.containsKey(packID)
        ) {
            val intent = Intent(this, PackDetailActivity::class.java)
            intent.putExtra("metadata", MetadataManager.packMap[packID])
            startActivity(intent)
            finish()
        } else {
            //showPreviousCrash()
            binding = ActivityMainBinding.inflate(layoutInflater)
            setContentView(binding.root)
            setSupportActionBar(binding.toolbar)
            sectionsPagerAdapter = SectionsPagerAdapter(this, supportFragmentManager)
            binding.tabs.setupWithViewPager(binding.viewPager)
            binding.viewPager.adapter = sectionsPagerAdapter
            binding.fab.setOnClickListener {
                val launchIntent =
                    packageManager.getLaunchIntentForPackage("com.Jeminie.Hmmsim2")
                        ?: packageManager.getLaunchIntentForPackage("com.Jeminie.Hmmsim")
                if (launchIntent == null) {
                    Snackbar.make(
                        binding.rootView,
                        R.string.info_hmmsim_fail,
                        Snackbar.LENGTH_SHORT
                    ).show()
                } else {
                    val dlgAlert = AlertDialog.Builder(this)
                    dlgAlert.setNegativeButton(android.R.string.no, null)
                    dlgAlert.setCancelable(true)
                    dlgAlert.setTitle(R.string.app_name)
                    dlgAlert.setMessage(R.string.alert_hmmsim)
                    dlgAlert.setPositiveButton(android.R.string.yes) { _: DialogInterface, i: Int ->
                        if (i == DialogInterface.BUTTON_POSITIVE) {
                            startActivity(launchIntent)
                            exitProcess(0)
                        }
                    }
                    dlgAlert.create().show()
                }
            }

            PackLocalManager.ensureHmmsimDir()
            PackLocalManager.ensureAppDir()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        val inflater = menuInflater
        inflater.inflate(R.menu.menu_main, menu)
        try {
            val searchManager = getSystemService(Context.SEARCH_SERVICE) as SearchManager
            searchView = menu!!.findItem(R.id.action_search).actionView as SearchView
            searchView.setSearchableInfo(searchManager.getSearchableInfo(componentName))
            searchView.maxWidth = Int.MAX_VALUE
            searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?): Boolean {
                    sectionsPagerAdapter.setAllFilter(query ?: return false)
                    return false
                }

                override fun onQueryTextChange(newText: String?): Boolean {
                    sectionsPagerAdapter.setAllFilter(newText ?: return false)
                    return false
                }
            })
        } catch (ex: Exception) {
            // It seems to be causing crash on some devices (Not found string resource ID #0x7f0e001e
        }
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.refresh -> {
                val intent = Intent(this, LoaderActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
                startActivity(intent)
                finish()
            }
            R.id.setting -> {
                val intent = Intent(this, SettingActivity::class.java)
                startActivity(intent)
            }
            R.id.about -> {
                val intent = Intent(this, AboutActivity::class.java)
                startActivity(intent)
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK) {
            if (::sectionsPagerAdapter.isInitialized) { // Seems like there's an edge case
                val activeView = sectionsPagerAdapter.getItem(binding.viewPager.currentItem)
                if (activeView is InfoFragment) {
                    val webViewBinding = ActivityWebviewBinding.bind(activeView.requireView())
                    if (webViewBinding.webView.canGoBack()) {
                        webViewBinding.webView.goBack()
                    }
                    return true
                }
            }
            if ((System.currentTimeMillis() - mExitTime) > 2000) {
                Snackbar.make(
                    binding.rootView,
                    R.string.info_exit_again,
                    Snackbar.LENGTH_SHORT
                ).show()
                mExitTime = System.currentTimeMillis()
            } else {
                finishAffinity()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun requestPermission(onGranted: () -> Unit) {
        val dialogPermissionListener: PermissionListener = DialogOnDeniedPermissionListener.Builder
            .withContext(this)
            .withMessage(R.string.permission_fail)
            .withButtonText(android.R.string.ok) {
                Log.e("BCSDebug", "AndPermission Installation Denied")
                val var10001 = Intent(
                    "android.settings.APPLICATION_DETAILS_SETTINGS",
                    Uri.parse("package:" + ApplicationContext.context.packageName)
                )
                var10001.addCategory("android.intent.category.DEFAULT")
                var10001.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                ApplicationContext.context.startActivity(var10001)
                exitProcess(-1)
            }
            .withIcon(R.mipmap.ic_launcher)
            .build()
        val listener = CompositePermissionListener(dialogPermissionListener, object : PermissionListener {
            override fun onPermissionGranted(response: PermissionGrantedResponse) {
                onGranted()
            }

            override fun onPermissionDenied(response: PermissionDeniedResponse) { /* ... */
            }

            override fun onPermissionRationaleShouldBeShown(permission: PermissionRequest?, token: PermissionToken?) { /* ... */
            }
        })
        Dexter.withContext(this)
            .withPermission(WRITE_EXTERNAL_STORAGE)
            .withListener(listener)
            .check()
    }
}