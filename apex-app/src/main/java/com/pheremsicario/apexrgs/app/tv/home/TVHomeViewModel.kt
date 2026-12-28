package com.pheremsicario.apexrgs.app.tv.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pheremsicario.apexrgs.app.shared.library.PendingOperationsMonitor
import com.pheremsicario.apexrgs.app.shared.systems.MetaSystemInfo
import com.pheremsicario.apexrgs.lib.library.GameSystem
import com.pheremsicario.apexrgs.lib.library.db.ApexDatabase
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import com.pheremsicario.apexrgs.lib.library.metaSystemID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class TVHomeViewModel(apexDb: ApexDatabase, appContext: Context) : ViewModel() {
    companion object {
        const val CAROUSEL_MAX_ITEMS = 10
        const val DEBOUNCE_TIME = 100L
    }

    class Factory(
        val apexDb: ApexDatabase,
        val appContext: Context,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TVHomeViewModel(apexDb, appContext) as T
        }
    }

    data class HomeViewState(
        val favoritesGames: List<Game> = emptyList(),
        val recentGames: List<Game> = emptyList(),
        val metaSystems: List<MetaSystemInfo> = emptyList(),
        val indexInProgress: Boolean = false,
        val scanInProgress: Boolean = false,
    )

    private val viewStates = MutableStateFlow(HomeViewState())

    fun getViewStates(): Flow<HomeViewState> {
        return viewStates
    }

    private fun buildViewState(
        favoritesGames: List<Game>,
        recentGames: List<Game>,
        metaSystems: List<MetaSystemInfo>,
        indexInProgress: Boolean,
        scanInProgress: Boolean,
    ): HomeViewState {
        return HomeViewState(
            favoritesGames,
            recentGames,
            metaSystems,
            indexInProgress,
            scanInProgress,
        )
    }

    init {
        viewModelScope.launch {
            val uiStatesFlow =
                combine(
                    favoriteGames(apexDb),
                    recentGames(apexDb),
                    availableSystems(apexDb, appContext),
                    indexingInProgress(appContext),
                    directoryScanInProgress(appContext),
                    ::buildViewState,
                )

            uiStatesFlow
                .debounce(DEBOUNCE_TIME)
                .flowOn(Dispatchers.IO)
                .collect { viewStates.value = it }
        }
    }

    private fun directoryScanInProgress(appContext: Context) =
        PendingOperationsMonitor(appContext).isDirectoryScanInProgress()

    private fun indexingInProgress(appContext: Context) =
        PendingOperationsMonitor(appContext).anyLibraryOperationInProgress()

    private fun availableSystems(
        apexDb: ApexDatabase,
        appContext: Context,
    ) = apexDb.gameDao()
        .selectSystemsWithCount()
        .map { systemCounts ->
            systemCounts.asSequence()
                .filter { (_, count) -> count > 0 }
                .mapNotNull { (systemId, count) ->
                    GameSystem.findByIdOrNull(systemId)?.metaSystemID()?.let { it to count }
                }
                .groupBy { (metaSystemId, _) -> metaSystemId }
                .map { (metaSystemId, counts) -> MetaSystemInfo(metaSystemId, counts.sumBy { it.second }) }
                .sortedBy { it.getName(appContext) }
                .toList()
        }

    // Legacy rows for removed systems are hidden rather than crashing home.
    private fun favoriteGames(apexDb: ApexDatabase) =
        apexDb.gameDao()
            .selectFirstFavoritesRecents(CAROUSEL_MAX_ITEMS + 1)
            .map { games -> games.filter { GameSystem.findByIdOrNull(it.systemId) != null } }

    private fun recentGames(apexDb: ApexDatabase) =
        apexDb.gameDao()
            .selectFirstUnfavoriteRecents(CAROUSEL_MAX_ITEMS)
            .map { games -> games.filter { GameSystem.findByIdOrNull(it.systemId) != null } }
}
