package com.pheremsicario.apexrgs.app.mobile.feature.game

import androidx.compose.runtime.Composable
import com.pheremsicario.apexrgs.app.mobile.feature.gamemenu.GameMenuActivity
import com.pheremsicario.apexrgs.app.shared.game.BaseGameActivity
import com.pheremsicario.apexrgs.app.shared.game.BaseGameScreenViewModel

class GameActivity : BaseGameActivity() {
    @Composable
    override fun GameScreen(viewModel: BaseGameScreenViewModel) {
        MobileGameScreen(viewModel)
    }

    override fun getDialogClass() = GameMenuActivity::class.java
}
