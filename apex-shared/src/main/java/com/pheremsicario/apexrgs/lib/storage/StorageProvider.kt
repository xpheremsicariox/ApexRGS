/*
 * GameLibraryProvider.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.pheremsicario.apexrgs.lib.storage

import android.net.Uri
import androidx.leanback.preference.LeanbackPreferenceFragment
import com.pheremsicario.apexrgs.lib.library.EntryPresence
import com.pheremsicario.apexrgs.lib.library.db.entity.DataFile
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.InputStream

interface StorageProvider {
    val id: String

    val name: String

    val uriSchemes: List<String>

    val prefsFragmentClass: Class<out LeanbackPreferenceFragment>?

    val enabledByDefault: Boolean

    /**
     * False when no folder is selected for this provider. An unconfigured
     * provider listing nothing proves nothing, so its games must be kept.
     */
    val isConfigured: Boolean
        get() = true

    /**
     * False when the last listing could not read every folder (permission
     * revoked, storage unmounted, provider still loading). An incomplete
     * listing proves nothing about missing entries. Identification errors
     * for individual files must not flip this: listing and identifying are
     * separate steps.
     */
    val lastListingComplete: Boolean
        get() = true

    /** Plain reason the last listing was incomplete, for the scan report. */
    val lastListingError: String?
        get() = null

    /**
     * True when [uri] lives inside the folder this provider scans. Scheme
     * alone is not ownership: file:// entries from Downloads are not owned
     * by a completed listing of the internal ROMs folder.
     */
    fun ownsUri(uri: String): Boolean = uri.substringBefore(':', "") in uriSchemes

    /** Direct existence check for one entry URI. Cache copies never count. */
    fun probeUri(uri: String): EntryPresence = EntryPresence.UNCHECKABLE

    fun listBaseStorageFiles(): Flow<List<BaseStorageFile>>

    fun getInputStream(uri: Uri): InputStream?

    fun getStorageFile(baseStorageFile: BaseStorageFile): StorageFile?

    /** The launch file comes first, followed by any companion tracks or discs. */
    fun getGameRomFiles(
        game: Game,
        dataFiles: List<DataFile>,
    ): List<File>
}
