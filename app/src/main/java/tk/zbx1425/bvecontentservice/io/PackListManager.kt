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

import android.os.Handler
import android.os.Looper
import tk.zbx1425.bvecontentservice.ApplicationContext
import tk.zbx1425.bvecontentservice.api.MetadataManager
import tk.zbx1425.bvecontentservice.api.Version
import tk.zbx1425.bvecontentservice.api.model.PackageMetadata
import tk.zbx1425.bvecontentservice.getPreference
import tk.zbx1425.bvecontentservice.io.PackLocalManager.decodeInvisibleString
import tk.zbx1425.bvecontentservice.io.PackLocalManager.stripExtension
import tk.zbx1425.bvecontentservice.io.log.Log
import tk.zbx1425.bvecontentservice.io.network.UGCManager
import tk.zbx1425.bvecontentservice.ui.PackListAdapter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.locks.ReentrantLock

object PackListManager {
    const val LOGCAT_TAG = "BCSPackListMan"
    val lock = ReentrantLock()

    val localList: MutableList<PackageMetadata> = mutableListOf()
    val onlineList: MutableList<PackageMetadata> = mutableListOf()

    val tempLocalList: ArrayList<PackageMetadata> = ArrayList()
    val tempOnlineList: ArrayList<PackageMetadata> = ArrayList()

    val adapters: MutableList<PackListAdapter> = mutableListOf()

    fun populate(popSort: Boolean? = null): Int {
        var updateCount = 0
        lock.lock()
        try {
            Log.i("BCSPackListMan", "Populate started")
            tempLocalList.clear(); tempOnlineList.clear()
            val localPacks = HashMap<String, Version?>(PackLocalManager.getAllLocalPacks().map {
                if (it.name.lowercase().startsWith(PackLocalManager.BCS_SUFFIX)) {
                    val parts = stripExtension(it.name).split(PackLocalManager.BCS_DELIMITER)
                    if (parts.count() > 3) {
                        parts[2] to Version(decodeInvisibleString(parts[1]))
                    } else {
                        it.name to Version("0.0", false)
                    }
                } else if (it.name.lowercase().startsWith(PackLocalManager.BCS_CHANGETRAIN_SUFFIX)) {
                    it.name to null
                } else {
                    it.name to Version("0.0", false)
                }
            }.toMap())
            val localChangeTrains = PackLocalManager.getAllLocalPacks().map {
                if (it.name.lowercase().startsWith(PackLocalManager.BCS_CHANGETRAIN_SUFFIX)) {
                    val parts = stripExtension(it.name).split(PackLocalManager.BCS_DELIMITER)
                    if (parts.count() > 3) {
                        Triple(it.name, parts[1], parts[2])
                    } else {
                        Triple(it.name, null, null)
                    }
                } else {
                    Triple(it.name, null, null)
                }
            }
            for (pack in MetadataManager.packMap) {
                if (pack.value == null) continue
                if (localPacks.containsKey(pack.key)) {
                    Log.d(
                        LOGCAT_TAG, "Pack " + pack.key + " found on local disk with ver " +
                                localPacks[pack.key]?.get()
                    )
                    if (localPacks[pack.key]!! < pack.value.Version) {
                        Log.i(LOGCAT_TAG, "Pack " + pack.key + " can be updated")
                        pack.value.IsUpdateAvailable = true
                        updateCount++
                    } else {
                        pack.value.IsUpdateAvailable = false
                    }
                    localPacks.remove(pack.key)
                    tempLocalList.add(pack.value)
                } else {
                    Log.d(LOGCAT_TAG, "Pack " + pack.key + " not installed")
                    tempOnlineList.add(pack.value)
                }
            }
            for (pack in localPacks) {
                if (pack.value == null) continue
                Log.d(LOGCAT_TAG, "Non-indexed pack " + pack.key)
                val metadata = PackageMetadata(stripExtension(pack.key), pack.value!!.isValid)
                tempLocalList.add(metadata)
                //tempLocalList.add(PackageMetadata(pack.key))
            }
            /* if (getPreference("allPacks", false)) {
            tempOnlineList = MetadataManager.packs
        } */
            if (!(popSort ?: getPreference("popSort", false))) {
                Log.d(LOGCAT_TAG, "Sorted by Timestamp")
                tempOnlineList.sortByDescending { it.Timestamp }
            } else {
                Log.d(LOGCAT_TAG, "Sorted by PopSequence")
                val popSequence = UGCManager.popSequence
                Log.d(LOGCAT_TAG, popSequence.joinToString(","))
                tempOnlineList.sortWith(compareByDescending<PackageMetadata> { popSequence.indexOf(it.ID) }
                    .thenByDescending { it.Timestamp })
            }
            tempLocalList.sortWith(compareBy({ it.IsLocalNotIndexed }, { !it.IsUpdateAvailable }))
            for (pack in localChangeTrains) {
                val localMetadata = PackageMetadata(stripExtension(pack.first), true)
                if (pack.second == null) {
                    continue
                }
                localMetadata.IsFromChangeTrain = true
                if (MetadataManager.packMap.containsKey(pack.second)) {
                    val onlineMetadata = MetadataManager.packMap[pack.second]!!
                    localMetadata.Name_LO = onlineMetadata.Name_LO + pack.third
                    localMetadata.Name_EN = onlineMetadata.Name_EN + pack.third
                    localMetadata.Name_SA = pack.third.toString()
                    localMetadata.Thumbnail_REL = onlineMetadata.Thumbnail_REL
                    localMetadata.ThumbnailLQ_REL = onlineMetadata.ThumbnailLQ_REL
                    if (tempLocalList.contains(onlineMetadata)) {
                        localMetadata.SourceChoose = true
                        tempLocalList.add(tempLocalList.indexOf(onlineMetadata) + 1, localMetadata)
                        continue
                    } else {
                        localMetadata.SourceChoose = false
                        tempLocalList.add(localMetadata)
                        continue
                    }
                } else {
                    localMetadata.SourceChoose = false
                    tempLocalList.add(localMetadata)
                    continue
                }
            }
            localList.clear()
            localList.addAll(tempLocalList)
            onlineList.clear()
            onlineList.addAll(tempOnlineList)
            Log.i("BCSPackListMan", "Populate finished")

            if (Looper.getMainLooper().thread == Thread.currentThread()) {
                updateAdapters()
            } else {
                Handler(Looper.getMainLooper()).post {
                    updateAdapters()
                }
            }
        } finally {
            lock.unlock()
        }
        return updateCount
    }

    fun updateAdapters() {
        adapters.forEach { it.notifyDataSetChanged() }
    }
}