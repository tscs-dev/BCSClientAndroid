package tk.zbx1425.bvecontentservice.io.pkg

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.FileHeader
import org.apache.commons.io.FileUtils
import org.apache.commons.io.IOUtils
import tk.zbx1425.bvecontentservice.io.log.Log
import java.io.File

class ZipPackage(path: String) {

    val Path: String = path
    val IsHmmsimPack: Boolean
    val ExtractedSize: Long
    val TrainNames = mutableSetOf<String>()
    val RouteNames = mutableSetOf<String>()
    val EntryCount: Int

    private val zipFile: ZipFile

    val StateStr: String

    init {
        var hasObject = false
        var hasTrain = false
        var hasRoute = false
        var hasRouteIndex = false
        var allowChangeTrain = true
        var size = 0L

        zipFile = ZipFile(Path)
        var entryCount = 0

        zipFile.fileHeaders.forEach {
            val fileName = it.fileName.trim(' ', '/', '\\').replace('\\', '/')
            if (!it.isDirectory) {
                size += it.uncompressedSize
                entryCount++
                val dirName = if (fileName.contains('/')) {
                    fileName.substring(0, fileName.lastIndexOf('/')).trim(' ', '/')
                } else {
                    ""
                }
                if (dirName.startsWith("railway/object", true)) {
                    hasObject = true
                }
                if (dirName.startsWith("train/", true)) {
                    hasTrain = true
                    if (dirName.count { c -> c == '/' } == 1) {
                        TrainNames.add(dirName.substring(6))
                    }
                }
                if (fileName.lowercase() == "routes.txt") hasRouteIndex = true
                if (fileName.lowercase() == "railway/route/routes.txt") allowChangeTrain = false
                if (dirName.lowercase() == "railway/route") {
                    hasRoute = true
                    RouteNames.add(fileName)
                }
            }
        }

        StateStr = "Object:$hasObject, Train:$hasTrain, Route:$hasRoute, HasRouteIndex:$hasRouteIndex, AllowChangeTrain:$allowChangeTrain"
        Log.i("ZipPackage", StateStr)
        IsHmmsimPack = hasObject && hasTrain && hasRoute && hasRouteIndex && allowChangeTrain
        ExtractedSize = size
        EntryCount = entryCount
    }

    fun ExtractRailway(progress: (Float) -> Unit) {
        ExtractSubFolder("railway/", progress)
        makeSubFolderLowercase(TrainSwitchManager.TempDir)
        makeSubFolderLowercase(File(TrainSwitchManager.TempDir, "railway"))
        FileUtils.cleanDirectory(File(File(TrainSwitchManager.TempDir, "railway"), "route"))
    }

    fun ExtractTrain(name: String, progress: (Float) -> Unit) {
        ExtractSubFolder("train/$name/", progress)
        makeSubFolderLowercase(TrainSwitchManager.TempDir)
    }

    private fun ExtractSubFolder(dirName: String, progress: (Float) -> Unit) {
        val extractList = arrayListOf<FileHeader>()
        var totalSize = 0L
        zipFile.fileHeaders.forEach {
            if (!it.isDirectory && it.fileName.startsWith(dirName, true)) {
                extractList.add(it)
                totalSize += it.uncompressedSize
            }
        }
        var extractedSize = 0L
        extractList.forEach {
            val outputPath = TrainSwitchManager.TempDir.absolutePath
            zipFile.extractFile(it, outputPath)
            extractedSize += it.uncompressedSize
            progress(extractedSize.toFloat() / totalSize)
            if (Thread.currentThread().isInterrupted) {
                return
            }
        }
    }

    fun ReadEntry(name: String): String? {
        val fileHeader = zipFile.getFileHeader(name)
        return if (fileHeader == null) {
            null
        } else {
            val inputStream = zipFile.getInputStream(fileHeader)
            IOUtils.toString(inputStream, "ascii")
        }
    }

    private fun makeSubFolderLowercase(parent: File) {
        // A helper function.
        // Since most devices come with FAT internal storage, this is not very useful
        // But this might help just in case the internal storage is case-sensitive
        if (!parent.isDirectory || !parent.exists()) return
        parent.listFiles()?.forEach {
            if (it.name != it.name.lowercase()) {
                Log.i("SwitchTrain", it.absolutePath + " to lowercase")
                val lowercaseFile = File(it.parent, it.name.lowercase())
                if (lowercaseFile.exists()) {
                    it.listFiles()?.forEach { sub ->
                        val subNewLocation = File(lowercaseFile, sub.name)
                        if (!subNewLocation.exists()) {
                            sub.renameTo(subNewLocation)
                        }
                    }
                } else {
                    it.renameTo(lowercaseFile)
                }
            }
        }
    }
}