package com.pheremsicario.apexrgs.app.mobile.feature.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.pheremsicario.apexrgs.R
import com.pheremsicario.apexrgs.app.mobile.feature.systems.MetaSystemsViewModel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexGameCard
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexRgsBrand
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSectionLabel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexSegmentedTabs
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.rememberInterfacePreference
import com.pheremsicario.apexrgs.app.shared.library.LibraryIndexScheduler
import com.pheremsicario.apexrgs.app.shared.systems.MetaSystemInfo
import com.pheremsicario.apexrgs.app.utils.android.ComposableLifecycle
import com.pheremsicario.apexrgs.common.displayDetailsSettingsScreen
import com.pheremsicario.apexrgs.lib.library.MetaSystemID
import com.pheremsicario.apexrgs.lib.library.db.entity.Game

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel,
    systemsViewModel: MetaSystemsViewModel,
    onOpenSystem: (MetaSystemID) -> Unit,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenSystems: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext

    ComposableLifecycle { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> {
                viewModel.updatePermissions(applicationContext)
                // Files deleted in the file manager clear their library
                // entries when the library opens again, not only after a
                // manual rescan hunt. Throttled; guards keep entries when
                // a folder is inaccessible.
                LibraryIndexScheduler.scheduleLibrarySyncThrottled(applicationContext)
            }
            else -> { }
        }
    }

    val permissionsLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { isGranted: Boolean ->
            if (!isGranted) {
                context.displayDetailsSettingsScreen()
            }
        }

    val state = viewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    HomeScreen(
        modifier,
        state.value,
        systemsViewModel.availableMetaSystems.collectAsState(emptyList()).value,
        onOpenSystem,
        onGameClick,
        onGameLongClick,
        {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return@HomeScreen
            }

            permissionsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        { viewModel.changeLocalStorageFolder(context) },
        onOpenSearch,
        onOpenSystems,
        onOpenSettings,
    )
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    state: HomeViewModel.UIState,
    systems: List<MetaSystemInfo>,
    onOpenSystem: (MetaSystemID) -> Unit,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onEnableNotificationsClicked: () -> Unit,
    onSetDirectoryClicked: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenSystems: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val setting = rememberInterfacePreference("home_layout", "")
    val layout = remember(setting.value) { HomeLayout.decode(setting.value) }
    var customizing by rememberSaveable { mutableStateOf(false) }
    if (customizing) {
        CustomizeHome(layout, { setting.set(it.encode()) }, { customizing = false })
    }
    var filter by rememberSaveable { mutableStateOf(0) }
    val allGames =
        remember(state) {
            (state.recentGames + state.favoritesGames + state.discoveryGames)
                .distinctBy { it.id }
        }
    val gridGames =
        when (filter) {
            1 -> state.favoritesGames
            2 -> state.recentGames
            else -> allGames
        }
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (layout.showHeader) ApexRgsBrand()
        ApexSegmentedTabs(
            labels =
                listOf(
                    stringResource(R.string.hub_library_tab),
                    stringResource(R.string.title_systems),
                    stringResource(R.string.title_settings),
                ),
            icons =
                listOf(
                    Icons.Default.List,
                    Icons.Default.SportsEsports,
                    Icons.Default.Settings,
                ),
            selectedIndex = 0,
            onSelect = { index ->
                when (index) {
                    1 -> onOpenSystems()
                    2 -> onOpenSettings()
                }
            },
        )
        LibrarySearchBar(onOpenSearch)
        LibraryStats(
            gameCount = systems.sumOf { it.count },
            systemCount = systems.size,
            busy = state.indexInProgress,
        )
        LibraryFilterChips(
            filter = filter,
            onFilter = { filter = it },
            systems = systems,
            onOpenSystem = onOpenSystem,
        )
        ApexSectionLabel(
            text = stringResource(R.string.hub_your_library),
            trailing = {
                Row {
                    IconButton(
                        onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                        enabled = !state.indexInProgress,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            stringResource(R.string.rescan),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = { customizing = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            stringResource(R.string.hub_customize),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            },
        )
        if (state.showNoGamesCard) {
            FeaturedGame(null, state.indexInProgress, onGameClicked, onGameLongClick, onSetDirectoryClicked)
        } else if (gridGames.isEmpty()) {
            Text(
                stringResource(R.string.hub_folder_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // Two-column landscape cover grid, sample layout.
            gridGames.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { game ->
                        ApexGameCard(
                            modifier = Modifier.weight(1f),
                            game = game,
                            onClick = { onGameClicked(game) },
                            onLongClick = { onGameLongClick(game) },
                        )
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
        if (HomeSection.SYSTEMS !in layout.hidden) {
            SystemShortcuts(systems, onOpenSystem)
        }
        AnimatedVisibility(state.showNoNotificationPermissionCard) {
            HomeNotification(
                titleId = R.string.home_notification_title,
                messageId = R.string.home_notification_message,
                actionId = R.string.home_notification_action,
                onAction = onEnableNotificationsClicked,
            )
        }
    }
}

@Composable
private fun HomeNotification(
    titleId: Int,
    messageId: Int,
    actionId: Int,
    enabled: Boolean = true,
    onAction: () -> Unit = { },
) {
    ElevatedCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(titleId),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(messageId),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                modifier = Modifier.align(Alignment.End),
                onClick = onAction,
                enabled = enabled,
            ) {
                Text(stringResource(id = actionId))
            }
        }
    }
}
