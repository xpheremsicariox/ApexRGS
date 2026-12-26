package com.pheremsicario.apexrgs.app.mobile.feature.cheats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pheremsicario.apexrgs.app.shared.game.CheatFormat
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CheatMenuViewModel(
    private val apexDb: ApexDatabase,
) : ViewModel() {
    class Factory(
        private val apexDb: ApexDatabase,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CheatMenuViewModel(apexDb) as T
        }
    }

    data class UiState(
        val loading: Boolean = true,
        val games: List<Game> = emptyList(),
    )

    private val mutableState = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val supportedGames =
                withContext(Dispatchers.IO) {
                    apexDb.gameDao()
                        .selectAll()
                        .filter { CheatFormat.forSystem(it.systemId) != null }
                }
            mutableState.value =
                UiState(
                    loading = false,
                    games = supportedGames,
                )
        }
    }
}
