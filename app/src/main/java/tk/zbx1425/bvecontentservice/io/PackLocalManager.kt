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

package tk.zbx1425.bvecontentservice.io

import android.annotation.SuppressLint
import android.os.*
import android.widget.Toast
import org.apache.commons.io.FileUtils
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.PackDownloadManager
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.*


object PackLocalManager {
    val BCS_DELIMITER = 0x202C.toChar()
    val BCS_MAGIC_CHAR = arrayOf(
        0x200B.toChar(), 0x200C.toChar(), 0x2060.toChar(), 0xFEFF.toChar(),
        0x202A.toChar(), 0x202B.toChar(), 0x200D.toChar(), 0x202D.toChar()
    )
    val BCS_MAGIC_TAIL = byteArrayOf(0x11, 0x45, 0x14, 0x19, 0x19, 0x81.toByte(), 0x00, 0x00)
    val BCS_SUFFIX = "." + encodeInvisibleString("bcs")
    val BCS_CHANGETRAIN_SUFFIX = "." + encodeInvisibleString("bct")
    val appDir = File(Environment.getExternalStorageDirectory(), "bveContentService")

    var _hmmDir: File? = null
    val hmmDir: File
        @SuppressLint("SdCardPath")
        get() {
            if (_hmmDir != null) {
                return _hmmDir!!
            } else {
                if (checkDirUsability(File("/mnt/sdcard/Hmmsim"))) {
                    _hmmDir = File("/mnt/sdcard/Hmmsim")
                } else if (checkDirUsability(File("/storage/emulated/0/Hmmsim"))) {
                    _hmmDir = File("/storage/emulated/0/Hmmsim")
                } else if (checkDirUsability(File(Environment.getExternalStorageDirectory(), "Hmmsim"))) {
                    _hmmDir = File(Environment.getExternalStorageDirectory(), "Hmmsim")
                }
                if (_hmmDir == null) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(ApplicationContext.context, "Unable to find Hmmsim folder!!!", Toast.LENGTH_LONG).show()
                    }
                    Log.e(PackDownloadManager.LOGCAT_TAG, "Unable to find Hmmsim folder")
                    _hmmDir = File(Environment.getExternalStorageDirectory(), "Hmmsim")
                }

                try {
                    if (!_hmmDir!!.exists()) _hmmDir!!.mkdirs()
                    val noMediaHint = File(_hmmDir, ".nomedia")
                    if (!noMediaHint.exists()) noMediaHint.createNewFile()
                } catch (ex: Exception) {
                    Log.i(PackDownloadManager.LOGCAT_TAG, "HmmDir $_hmmDir exception when checking usability: $ex")
                }

                val hotFix1 = File(_hmmDir, getLocalFileByMetadata(PackDownloadManager.MAGIC_UPDATE).name)
                if (hotFix1.exists()) hotFix1.delete()

                return _hmmDir!!
            }
        }

    @SuppressLint("SdCardPath")
    private fun checkDirUsability(dir: File): Boolean {
        try {
            if (!dir.exists()) dir.mkdirs()
            val testContent = UUID.randomUUID().toString()
            val testFile = File(dir, "bcsDirTest.tmp")
            FileUtils.writeStringToFile(testFile, testContent)
            val supposedFile = File("/mnt/sdcard/Hmmsim/bcsDirTest.tmp")
            if (!supposedFile.exists()) {
                Log.i(PackDownloadManager.LOGCAT_TAG, "HmmDir $dir supposedFile does not exist")
                testFile.delete()
                return false
            }
            if (FileUtils.readFileToString(supposedFile).toString() != testContent) {
                Log.i(PackDownloadManager.LOGCAT_TAG, "HmmDir $dir supposedFile wrong content")
                testFile.delete()
                return false
            }
            Log.i(PackDownloadManager.LOGCAT_TAG, "HmmDir $dir OK")
            testFile.delete()
            return true
        } catch (ex: Exception) {
            Log.i(PackDownloadManager.LOGCAT_TAG, "HmmDir $dir exception when checking usability: $ex")
            return false
        }
    }

    fun stripExtension(str: String): String { // Handle null case specially.
        val pos = str.lastIndexOf(".")
        return if (pos == -1) str else str.substring(0, pos)
    }

    fun encodeInvisibleString(src: String): String {
        val builder = StringBuilder()
        for (c in src.toCharArray()) {
            var str = String.format("%02d", Integer.parseInt(Integer.toString(c.code, 8)))
            for (i in BCS_MAGIC_CHAR.indices) {
                str = str.replace((0x30 + i).toChar(), BCS_MAGIC_CHAR[i])
            }
            builder.append(str)
        }
        return builder.toString()
    }

    fun decodeInvisibleString(src: String): String {
        val chars = CharArray(src.length / 2)
        var i = 0
        while (i < src.length) {
            var str = src.substring(i, i + 2)
            for (j in BCS_MAGIC_CHAR.indices) {
                str = str.replace(BCS_MAGIC_CHAR[j], (0x30 + j).toChar())
            }
            val nb = Integer.parseInt(str, 8)
            chars[i / 2] = nb.toChar()
            i += 2
        }
        return String(chars)
    }

    fun hasLocalFile(metadata: PackageMetadata): Boolean {
        ensureHmmsimDir()
        if (metadata.IsLocalNotIndexed) return true
        val packFile = getLocalFileByMetadata(metadata)
        return packFile.exists()
    }

    fun getLocalFileByMetadata(metadata: PackageMetadata): File {
        return if (metadata.IsLocalNotIndexed) {
            File(hmmDir, metadata.File_REL)
        } else {
            getLocalFileByVSID(metadata.VSID)
        }
    }

    fun getFileNameFromVSID(VSID: String): String {
        val tokens = VSID.reversed().split('_', limit = 2)
        return encodeInvisibleString(tokens[0].reversed()) + BCS_DELIMITER + tokens[1].reversed()
    }

    fun getLocalFileByVSID(VSID: String): File {
        return File(hmmDir, BCS_SUFFIX + BCS_DELIMITER + getFileNameFromVSID(VSID) + BCS_DELIMITER + ".zip")
    }

    fun getLocalFileForChangeTrain(routeMetadata: PackageMetadata, selectedTrains: Collection<String>): File {
        return File(
            hmmDir, BCS_CHANGETRAIN_SUFFIX + BCS_DELIMITER + routeMetadata.ID
                    + "$BCS_DELIMITER  (" + selectedTrains.joinToString(", ") + ")$BCS_DELIMITER.zip"
        )
    }

    fun getLocalTempFile(VSID: String): File {
        return File(appDir, BCS_SUFFIX + BCS_DELIMITER + getFileNameFromVSID(VSID) + BCS_DELIMITER + ".tmp")
    }

    fun getUpdateTempFile(): File {
        val tempFile = File(appDir, "update.apk")
        //if (tempFile.exists()) Log.i("DEBUG", tempFile.delete().toString())
        return tempFile
    }

    fun flushCache() {
        val allCache = appDir.listFiles() ?: arrayOf()
        for (cache in allCache) {
            if (cache.extension == ".tmp") cache.delete()
        }
        val downloadCache = ApplicationContext.context.getExternalFilesDir("downloadCache")?.listFiles() ?: arrayOf()
        for (cache in downloadCache) {
            if (cache.extension == ".tmp") cache.delete()
        }
    }

    fun removeLocalPack(metadata: PackageMetadata): Boolean {
        ensureHmmsimDir()
        val packFile = getLocalFileByMetadata(metadata)
        if (packFile.exists()) packFile.delete()
        return packFile.exists()
    }

    fun getLocalPackByID(ID: String): File? {
        for (file in getAllLocalPacks()) {
            val nameWithoutExtension = stripExtension(file.name)
            val parts = nameWithoutExtension.split(BCS_DELIMITER)
            if (nameWithoutExtension == ID || (parts.count() > 3 && parts[2] == ID)) {
                Log.d("BCSLocalMan", file.absolutePath)
                return file
            }
        }
        return null
    }

    fun removeLocalPacks(ID: String) {
        Log.i("BCSLocalMan", "Removing packs with ID $ID")
        for (file in getAllLocalPacks()) {
            val nameWithoutExtension = stripExtension(file.name)
            val parts = nameWithoutExtension.split(BCS_DELIMITER)
            if (nameWithoutExtension == ID || (parts.count() > 3 && parts[2] == ID)) {
                Log.i("BCSLocalMan", file.absolutePath)
                file.delete()
                //PackIndexManager.onPackUninstalled(parts[2]+"_"+decodeInvisibleString(parts[1]))
            }
        }
    }

    fun getAllLocalPacks(): Array<File> {
        return hmmDir.listFiles { file: File ->
            file.isFile &&
                    file.name.lowercase(Locale.US).endsWith(".zip")
        } ?: arrayOf()
    }

    fun trimEncryptedName(src: String): String {
        if (src.isEmpty()) return src
        val srcNoFirstDot = if (src[0] == '.') src.substring(1) else src
        return srcNoFirstDot.filterNot { it in BCS_MAGIC_CHAR || it == BCS_DELIMITER }
    }

    fun ensureHmmsimDir() {

    }

    fun ensureAppDir() {
        if (!appDir.exists()) {
            Log.i(PackDownloadManager.LOGCAT_TAG, "AppDir not there. Creating...")
            if (!appDir.mkdirs()) {
                throw IOException("Unable create AppDir folder")
            }
        }
    }

    fun deleteUnqualifiedFile() {
        //Evil little trick.
        hmmDir.listFiles()?.forEach {
            if (it.isFile) {
                if (it.name.startsWith(".") && !it.name.startsWith(BCS_SUFFIX)) {
                    it.delete(); return
                }
                val raf = RandomAccessFile(it, "r")
                val ba = ByteArray(BCS_MAGIC_TAIL.size)
                raf.seek(raf.length() - BCS_MAGIC_TAIL.size)
                raf.read(ba, 0, BCS_MAGIC_TAIL.size)
                if (ba contentEquals BCS_MAGIC_TAIL) {
                    val parts = it.nameWithoutExtension.split(BCS_DELIMITER)
                    if (parts.count() < 4) {
                        it.delete(); return
                    }
                    val VSID = parts[2] + "_" + decodeInvisibleString(parts[1])
                    /*if (!PackIndexManager.isPackInstalled(VSID)){
                        sendReport(VSID, "PI-DISAG")
                        it.delete(); return
                    }*/
                }
            }
        }
    }

    fun getTotalStorageSize(): Long {
        return if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
            val path = Environment.getExternalStorageDirectory()
            val stat = StatFs(path.path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                stat.blockSizeLong * stat.blockCountLong
            } else {
                stat.blockSize.toLong() * stat.blockCount.toLong()
            }
        } else {
            0
        }
    }

    fun getAvailStorageSize(): Long {
        return if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
            val path = Environment.getExternalStorageDirectory()
            val stat = StatFs(path.path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                stat.blockSizeLong * stat.availableBlocksLong
            } else {
                stat.blockSize.toLong() * stat.availableBlocks.toLong()
            }
        } else {
            0
        }
    }
}