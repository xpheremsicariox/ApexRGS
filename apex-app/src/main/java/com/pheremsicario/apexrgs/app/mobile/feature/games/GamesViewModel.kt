package com.pheremsicario.apexrgs.app.mobile.feature.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.pheremsicario.apexrgs.common.paging.buildFlowPaging
import com.pheremsicario.apexrgs.lib.library.MetaSystemID
import com.pheremsicario.apexrgs.lib.library.SystemID
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

class GamesViewModel(
    private val apexDb: ApexDatabase,
    initialMetaSystem: MetaSystemID?,
) : ViewModel() {
    class Factory(
        private val apexDb: ApexDatabase,
        private val initialMetaSystem: MetaSystemID?,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GamesViewModel(apexDb, initialMetaSystem) as T
        }
    }

    private val metaSystemId = MutableStateFlow(initialMetaSystem)

    @OptIn(ExperimentalCoroutinesApi::class)
    val games: Flow<PagingData<Game>> =
        metaSystemId
            .map { metaSystem -> metaSystem?.systemIDs ?: SystemID.values().toList() }
            .map { systemIds -> systemIds.map { it.dbname } }
            .flatMapLatest {
                when (it.size) {
                    0 -> emptyFlow()
                    1 -> buildFlowPaging(20, viewModelScope) { apexDb.gameDao().selectBySystem(it.first()) }
                    else -> buildFlowPaging(20, viewModelScope) { apexDb.gameDao().selectBySystems(it) }
                }
            }
}
