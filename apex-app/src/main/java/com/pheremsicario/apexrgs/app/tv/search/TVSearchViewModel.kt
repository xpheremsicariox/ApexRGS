package com.pheremsicario.apexrgs.app.tv.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.pheremsicario.apexrgs.common.paging.buildFlowPaging
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest

class TVSearchViewModel(private val apexDb: ApexDatabase) : ViewModel() {
    class Factory(val apexDb: ApexDatabase) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TVSearchViewModel(apexDb) as T
        }
    }

    val queryString = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchResults: Flow<PagingData<Game>> =
        queryString
            .flatMapLatest {
                buildFlowPaging(20, viewModelScope) { apexDb.gameSearchDao().search(it) }
            }
}
