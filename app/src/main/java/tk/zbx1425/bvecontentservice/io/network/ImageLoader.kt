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

package tk.zbx1425.bvecontentservice.io.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.AsyncTask
import android.os.Environment
import android.os.Environment.isExternalStorageRemovable
import android.widget.ImageView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.jakewharton.disklrucache.DiskLruCache
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.R
import tk.zbx1425.bvecontentservice.api.HttpHelper
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.api.model.SourceMetadata
import tk.zbx1425.bvecontentservice.getPreference
import tk.zbx1425.bvecontentservice.io.PackLocalManager
import tk.zbx1425.bvecontentservice.io.log.Log
import java.io.File
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.WeakHashMap
import java.util.concurrent.Executors


object ImageLoader {
    const val LOGCAT_TAG = "BCSImage"

    lateinit var diskLruCache: DiskLruCache

    val COMPRESS_WORKER = Executors.newSingleThreadExecutor()

    fun initCache() {
        if (ImageLoader::diskLruCache.isInitialized) diskLruCache.delete()
        val lruCacheSize = (getPreference("cacheSize", "200").toLongOrNull() ?: 100L).coerceAtLeast(100L) * 1024 * 1024
        if (PackLocalManager.getAvailStorageSize() < lruCacheSize) {
            Toast.makeText(
                ApplicationContext.context, ApplicationContext.context.resources.getText(
                    R.string.info_insufficient_storage_title), Toast.LENGTH_SHORT
            ).show()
        } else {
            diskLruCache = DiskLruCache.open(
                getDiskCacheDir(ApplicationContext.context, "thumb"), 1, 1,
                lruCacheSize
            )
        }
    }

    fun getDiskCacheDir(context: Context, uniqueName: String): File {
        val cachePath: String =
            if (Environment.MEDIA_MOUNTED == Environment.getExternalStorageState() ||
                !isExternalStorageRemovable()
            )
                context.externalCacheDir?.path ?: context.cacheDir.path
            else
                context.cacheDir.path
        Log.i(LOGCAT_TAG, "Disk Cache Dir is " + cachePath + File.separator.toString() + uniqueName)
        return File(cachePath + File.separator.toString() + uniqueName)
    }

    fun getBitmap(url: String, source: SourceMetadata? = null, writeToDisk: Boolean = true): Bitmap? {
        if (url == "") return null

        if (ImageLoader::diskLruCache.isInitialized && !diskLruCache.isClosed) {
            val diskBitmap = diskLruCache.get(hashKeyForDisk(url))
            if (diskBitmap != null) {
                Log.d(LOGCAT_TAG, "Used Disk Bitmap for " + url)
                return BitmapFactory.decodeStream(diskBitmap.getInputStream(0))
            }
        }

        val networkBitmap: Bitmap
        try {
            HttpHelper.openResponse(source, url).use {
                val inStream: InputStream = it.body?.byteStream() ?: return null
                networkBitmap = BitmapFactory.decodeStream(inStream) ?: return null
                Log.d(LOGCAT_TAG, "Fetched Online Bitmap for " + url)
                return networkBitmap
            }
        } catch (ignored: InterruptedIOException) {
            return null
        } catch (e: Exception) {
            Log.e(LOGCAT_TAG, "Fetch Fail: " + e.message)
            e.printStackTrace()
            return null
        }
    }

    fun hashKeyForDisk(key: String): String {
        val cacheKey: String
        cacheKey = try {
            val mDigest: MessageDigest = MessageDigest.getInstance("MD5")
            mDigest.update(key.toByteArray())
            bytesToHexString(
                mDigest.digest()
            )
        } catch (e: NoSuchAlgorithmException) {
            key.hashCode().toString()
        }
        return cacheKey
    }

    private fun bytesToHexString(bytes: ByteArray): String { // http://stackoverflow.com/questions/332079
        val sb = StringBuilder()
        for (i in bytes.indices) {
            val hex = Integer.toHexString(0xFF and bytes[i].toInt())
            if (hex.length == 1) {
                sb.append('0')
            }
            sb.append(hex)
        }
        return sb.toString()
    }

    val taskMap = WeakHashMap<ImageView, AsyncTask<String?, Void?, Bitmap?>>()

    fun runTaskForImageView(bmImage: ImageView, task: AsyncTask<String?, Void?, Bitmap?>) {
        if (taskMap.containsKey(bmImage)) {
            val taskNow = taskMap[bmImage]
            if (taskNow!!.status == AsyncTask.Status.FINISHED) {
                taskMap[bmImage] = task.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR)
            } else {
                taskNow.cancel(true)
                taskMap[bmImage] = task.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR)
            }
        } else {
            taskMap[bmImage] = task.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR)
        }
    }
    fun setImageAsync(bmImage: ImageView, uri: String, writeToDisk: Boolean = true) {
        runTaskForImageView(bmImage, ImageTask(bmImage, this, uri, null, writeToDisk))
    }

    fun setPackImageAsync(bmImage: ImageView, metadata: PackageMetadata, writeToDisk: Boolean = true) {
        runTaskForImageView(bmImage, ImageTask(bmImage, this, metadata.Thumbnail, metadata.Source, writeToDisk))
    }

    fun setPackThumbImageAsync(bmImage: ImageView, metadata: PackageMetadata, writeToDisk: Boolean = true) {
        if (metadata.ThumbnailLQ_REL != "") {
            runTaskForImageView(bmImage, ImageTask(bmImage, this, metadata.ThumbnailLQ, metadata.Source, writeToDisk))
        } else {
            runTaskForImageView(bmImage, ImageTask(bmImage, this, metadata.Thumbnail, metadata.Source, writeToDisk))
        }
    }

    class ImageTask(
        var bmImage: ImageView, val loader: ImageLoader,
        val url: String, val source: SourceMetadata? = null, val writeToDisk: Boolean = true
    ) :
        AsyncTask<String?, Void?, Bitmap?>() {

        override fun onPreExecute() {
            /*if (!loader.isInCache(url)) {
                bmImage.setImageDrawable(
                    ContextCompat.getDrawable(
                        ApplicationContext.context,
                        R.drawable.landscape_placeholder
                    )
                )
            }*/
            /*bmImage.setImageDrawable(ColorDrawable(
                ContextCompat.getColor(ApplicationContext.context, R.color.colorPrimaryDark)))*/
            //It has to be reload everytime, since RecyclerView will recycle some elements into new places!
            bmImage.setImageDrawable(
                ContextCompat.getDrawable(
                    ApplicationContext.context,
                    R.drawable.landscape_loading
                )
            )
        }

        override fun doInBackground(vararg urls: String?): Bitmap? {
            if (url == "") return null
            return getBitmap(
                url,
                source,
                writeToDisk
            )
        }

        override fun onPostExecute(result: Bitmap?) {
            if (result != null) {
                bmImage.setImageBitmap(result)

                if (writeToDisk && ImageLoader::diskLruCache.isInitialized && !diskLruCache.isClosed) {
                    COMPRESS_WORKER.execute {
                        val editor = diskLruCache.edit(hashKeyForDisk(url))
                        if (editor != null) {
                            val outputStream: OutputStream = editor.newOutputStream(0)
                            if (result.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)) {
                                editor.commit()
                            } else {
                                editor.abort()
                            }
                            diskLruCache.flush()
                        }
                    }
                }

            } else {
                Log.w(LOGCAT_TAG, "Failed fetching " + url)
                bmImage.setImageDrawable(
                    ContextCompat.getDrawable(
                        ApplicationContext.context,
                        R.drawable.landscape_placeholder
                    )
                )
            }
        }
    }
}