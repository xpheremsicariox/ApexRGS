package com.swordfish.lemuroid.lib.library

import com.swordfish.lemuroid.common.files.readLines
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.GroupedStorageFiles
import com.swordfish.lemuroid.lib.storage.StorageProvider
import java.io.IOException
import java.io.InputStream

object StorageFilesMerger {
    private val cueFile =
        Regex("""^\s*FILE\s+(?:"([^"]+)"|(\S+))\s+\S+\s*$""", RegexOption.IGNORE_CASE)

    /** Resolve tracks before playlists so a playlist also contains the files of its referenced discs. */
    fun mergeDataFiles(
        storageProvider: StorageProvider,
        files: List<BaseStorageFile>,
    ): List<GroupedStorageFiles> {
        if (files.none { it.extension.equals("cue", true) || it.extension.equals("m3u", true) }) {
            return files.map { GroupedStorageFiles(it, emptyList()) }
        }
        val groups = groupFiles(files, BaseStorageFile::name) { storageProvider.getInputStream(it.uri) }
        return groups.map { GroupedStorageFiles(it.key, it.value) }
    }

    internal fun <T> groupFiles(
        files: List<T>,
        nameOf: (T) -> String,
        open: (T) -> InputStream?,
    ): Map<T, List<T>> {
        val groups = files.associateWithTo(linkedMapOf()) { emptyList<T>() }
        for (extension in listOf("cue", "m3u")) {
            val manifests = groups.keys.filter { nameOf(it).endsWith(".$extension", ignoreCase = true) }
            if (manifests.isEmpty()) continue
            val byName = groups.keys.groupBy(nameOf)
            val consumed = mutableSetOf<T>()
            for (manifest in manifests) {
                val references = readReferences(extension, open(manifest))
                if (references.any { it !in byName }) {
                    consumed.add(manifest)
                    continue
                }
                val members = references.flatMap { byName[it].orEmpty() }
                consumed.addAll(members)
                groups[manifest] = members.flatMap { listOf(it) + groups[it].orEmpty() }
            }
            consumed.forEach { groups.remove(it) }
        }
        return groups
    }

    private fun readReferences(
        extension: String,
        input: InputStream?,
    ): List<String> {
        // An unreadable manifest is not an empty one. Never overwrite known tracks on a read failure.
        val lines = input?.readLines() ?: throw IOException("Cannot open game manifest")
        val names =
            lines.mapNotNull { line ->
                val text = line.removePrefix("\uFEFF").trim()
                if (extension == "cue") {
                    cueFile.find(text)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
                } else {
                    text.takeUnless { it.isBlank() || it.startsWith("#") }
                }
            }
        return names.distinct()
    }
}
