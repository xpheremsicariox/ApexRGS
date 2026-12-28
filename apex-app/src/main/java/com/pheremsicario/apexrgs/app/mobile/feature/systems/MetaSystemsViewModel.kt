package com.pheremsicario.apexrgs.app.mobile.feature.systems

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.pheremsicario.apexrgs.app.shared.systems.MetaSystemInfo
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.MetaSystemID
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.metaSystemID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MetaSystemsViewModel(apexDb: ApexDatabase, appContext: Context) : ViewModel() {
    class Factory(
        val apexDb: ApexDatabase,
        val appContext: Context,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MetaSystemsViewModel(apexDb, appContext) as T
        }
    }

    val availableMetaSystems: Flow<List<MetaSystemInfo>> =
        apexDb.gameDao()
            .selectSystemsWithCount()
            .map { systemCounts ->
                val detected =
                    systemCounts.asSequence()
                        .filter { (_, count) -> count > 0 }
                        .mapNotNull { (systemId, count) ->
                            GameSystem.findByIdOrNull(systemId)?.metaSystemID()?.let { it to count }
                        }
                        .groupBy { (metaSystemId, _) -> metaSystemId }
                        .map { (metaSystemId, counts) -> MetaSystemInfo(metaSystemId, counts.sumBy { it.second }) }
                val systems =
                    if (detected.none { it.metaSystem == MetaSystemID.GAMECUBE }) {
                        detected + MetaSystemInfo(MetaSystemID.GAMECUBE, 0)
                    } else {
                        detected
                    }
                systems.sortedBy { it.getName(appContext) }
            }
}
