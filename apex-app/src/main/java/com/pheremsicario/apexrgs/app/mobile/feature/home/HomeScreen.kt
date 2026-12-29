package com.pheremsicario.apexrgs.app.mobile.feature.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.pheremsicario.apexrgs.app.mobile.feature.settings.general.PhoneSetupCard
import com.pheremsicario.apexrgs.app.mobile.feature.systems.MetaSystemsViewModel
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexGameCard
import com.pheremsicario.apexrgs.app.mobile.shared.compose.ui.ApexRgsBrand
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
    onOpenCoreSelection: () -> Unit,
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
        onOpenCoreSelection,
        {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return@HomeScreen
            }

            permissionsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        { permissionsLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        { viewModel.changeLocalStorageFolder(context) },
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
    onOpenCoreSelection: () -> Unit,
    onEnableNotificationsClicked: () -> Unit,
    onEnableMicrophoneClicked: () -> Unit,
    onSetDirectoryClicked: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val setting = rememberInterfacePreference("home_layout", "")
    val layout = remember(setting.value) { HomeLayout.decode(setting.value) }
    var customizing by rememberSaveable { mutableStateOf(false) }
    if (customizing) {
        CustomizeHome(layout, { setting.set(it.encode()) }, { customizing = false })
    }
    val featured =
        state.recentGames.firstOrNull() ?: state.favoritesGames.firstOrNull()
            ?: state.discoveryGames.firstOrNull()
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (layout.showHeader) ApexRgsBrand(Modifier.padding(horizontal = 16.dp))
        LibraryToolbar(
            count = systems.sumOf { it.count },
            busy = state.indexInProgress,
            onRescan = { LibraryIndexScheduler.scheduleLibrarySync(context) },
            onCustomize = { customizing = true },
        )
        PhoneSetupCard()
        if (state.showNoGamesCard || (layout.showFeatured && featured != null)) {
            FeaturedGame(featured, state.indexInProgress, onGameClicked, onGameLongClick, onSetDirectoryClicked)
        }
        layout.order.filterNot { it in layout.hidden }.forEach { section ->
            key(section) {
                if (section == HomeSection.SYSTEMS) {
                    SystemShortcuts(systems, onOpenSystem)
                } else {
                    val games =
                        when (section) {
                            HomeSection.RECENT ->
                                if (layout.showFeatured) state.recentGames.drop(1) else state.recentGames
                            HomeSection.FAVORITES -> state.favoritesGames
                            else -> state.discoveryGames
                        }
                    HomeRow(
                        stringResource(section.label),
                        games,
                        layout.compact,
                        onGameClicked,
                        onGameLongClick,
                    )
                }
            }
        }
        AnimatedVisibility(state.showNoNotificationPermissionCard) {
            HomeNotification(
                titleId = R.string.home_notification_title,
                messageId = R.string.home_notification_message,
                actionId = R.string.home_notification_action,
                onAction = onEnableNotificationsClicked,
            )
        }
        AnimatedVisibility(state.showNoMicrophonePermissionCard) {
            HomeNotification(
                titleId = R.string.home_microphone_title,
                messageId = R.string.home_microphone_message,
                actionId = R.string.home_microphone_action,
                onAction = onEnableMicrophoneClicked,
            )
        }
        AnimatedVisibility(state.showDesmumeDeprecatedCard) {
            HomeNotification(
                titleId = R.string.home_notification_desmume_deprecated_title,
                messageId = R.string.home_notification_desmume_deprecated_message,
                actionId = R.string.home_notification_desmume_deprecated_action,
                onAction = onOpenCoreSelection,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeRow(
    title: String,
    games: List<Game>,
    compact: Boolean,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    if (games.isEmpty()) {
        return
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp),
        )
        LazyRow(
            modifier =
                Modifier
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            items(games.size, key = { games[it].id }) { index ->
                val game = games[index]
                ApexGameCard(
                    modifier =
                        Modifier
                            .widthIn(0.dp, if (compact) 144.dp else 176.dp)
                            .animateItemPlacement(),
                    game = game,
                    onClick = { onGameClicked(game) },
                    onLongClick = { onGameLongClick(game) },
                )
            }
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
