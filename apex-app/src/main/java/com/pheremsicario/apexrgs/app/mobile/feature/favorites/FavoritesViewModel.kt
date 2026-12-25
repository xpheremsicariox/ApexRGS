package com.pheremsicario.apexrgs.app.mobile.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.pheremsicario.apexrgs.common.paging.buildFlowPaging
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.flow.Flow

class FavoritesViewModel(apexDb: ApexDatabase) : ViewModel() {
    class Factory(val apexDb: ApexDatabase) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FavoritesViewModel(apexDb) as T
        }
    }

    val favorites: Flow<PagingData<Game>> =
        buildFlowPaging(20, viewModelScope) { apexDb.gameDao().selectFavorites() }
}
