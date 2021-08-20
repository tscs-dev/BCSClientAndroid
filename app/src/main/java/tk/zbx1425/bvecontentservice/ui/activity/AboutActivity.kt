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

import Identification
import android.content.DialogInterface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.mikepenz.aboutlibraries.LibsBuilder
import tk.zbx1425.bvecontentservice.*
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.databinding.ActivityAboutBinding
import tk.zbx1425.bvecontentservice.io.log.L4jConfig
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.sendReport
import tk.zbx1425.bvecontentservice.ui.component.MetadataView
import java.io.*
import java.util.*

class AboutActivity : AppCompatActivity() {

    private var clickTimes = 0
    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        binding.appMetadataPlaceholder.replaceView(MetadataView(this))
        binding.textUUID.text = Identification.deviceID
        binding.iconLayout.setOnClickListener {
            clickTimes++
            if (clickTimes >= 10) binding.aboutHidden.visibility = View.VISIBLE
            //throw RuntimeException("This should never happen")
        }
        binding.buttonSubmitLogcat.setOnClickListener {
            val builder = AlertDialog.Builder(this)
            builder.setTitle(R.string.text_log_settag)
            builder.setMessage(R.string.text_log_warning)
            val input = EditText(this)
            input.inputType = InputType.TYPE_CLASS_TEXT
            builder.setView(input)
            builder.setPositiveButton(android.R.string.yes) { intf: DialogInterface, _: Int ->
                intf.dismiss()
                if (input.text.isNotEmpty()) {
                    val outputWriter = StringWriter()
                    val writer = PrintWriter(outputWriter)
                    writer.println("BCS LogCat Dump")
                    writer.println("Tag: " + input.text)
                    writer.println(
                        BuildConfig.VERSION_NAME + " " +
                                BuildConfig.BUILD_TYPE + " " + BuildConfig.BUILD_TIME
                    )
                    writer.println("Triggered " + Date().toString())
                    writer.println()
                    writer.println(Log.getLogString())
                    writer.flush()
                    if (input.text.startsWith("full")) {
                        writer.write("\nSaved BCS Log:\n")
                        writer.write(File(L4jConfig.logFile).readText())
                    }
                    val metadata = MetadataManager.updateMetadata
                    if (metadata != null && metadata.CrashReport_REL != "") {
                        sendReport(outputWriter.toString(), "logcat")
                        Toast.makeText(ApplicationContext.context, R.string.info_log_sent, Toast.LENGTH_SHORT).show()
                    } else {
                        val showText = TextView(this)
                        showText.text = outputWriter.toString()
                        showText.setTextIsSelectable(true)
                        val copyableTextDlg = AlertDialog.Builder(this)
                        copyableTextDlg.setView(showText).setCancelable(true).show()
                    }
                }
            }
            builder.setNegativeButton(android.R.string.no, null)
            builder.show()
        }
        binding.btnSeeOSSLicense.setOnClickListener {
            LibsBuilder().start(this)
            /*val attributionPresenter = AttributionPresenter.Builder(this)
                .addAttributions(
                    Attribution.Builder("HmmsimRoutes")
                        .addCopyrightNotice("Copyright (C) 2021 zbx1425")
                        .addLicense(License.GPL_3)
                        .setWebsite("https://www.zbx1425.cn")
                        .build()
                )
                .addAttributions(
                    Library.OK_HTTP.attribution,
                    Attribution.Builder("DiskLruCache")
                        .addCopyrightNotice("Copyright (C) 2010 The Android Open Source Project")
                        .addLicense(License.APACHE)
                        .setWebsite("https://github.com/JakeWharton/DiskLruCache")
                        .build(),
                    Attribution.Builder("AndPermission")
                        .addCopyrightNotice("Copyright (C) Zhenjie Yan")
                        .addLicense(License.APACHE)
                        .setWebsite("https://github.com/yanzhenjie/AndPermission")
                        .build(),
                    Attribution.Builder("commons-io")
                        .addCopyrightNotice("Licensed to the Apache Software Foundation (ASF) under one or more contributor license agreements.")
                        .addLicense(License.APACHE)
                        .setWebsite("https://github.com/apache/commons-io")
                        .build(),
                    Attribution.Builder("android-logging-log4j")
                        .addCopyrightNotice("Copyright (C) 2011 Rolf Kulemann, Pascal Bockhorn")
                        .addLicense(License.APACHE)
                        .setWebsite("https://github.com/eetac/android-logging-log4j")
                        .build(),
                    Attribution.Builder("log4j")
                        .addCopyrightNotice("Licensed to the Apache Software Foundation (ASF) under one or more contributor license agreements.")
                        .addLicense(License.APACHE)
                        .setWebsite("https://github.com/apache/log4j")
                        .build(),
                    Attribution.Builder("AttributionPresenter")
                        .addCopyrightNotice("Copyright (c) 2017 Francisco José Montiel Navarro.")
                        .addLicense(License.APACHE)
                        .setWebsite("https://github.com/franmontiel/AttributionPresenter")
                        .build(),
                )
                .build()
            attributionPresenter.showDialog("Licenses")*/
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}