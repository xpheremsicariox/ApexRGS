package com.pheremsicario.apexrgs.app.mobile.shared.compose.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pheremsicario.apexrgs.R

/**
 * Brand row, sample layout: mark, then the name in bold italic sans
 * split white/crimson (Apex + RGS), letterspaced credit under it.
 * The name stays ApexRGS.
 */
@Composable
internal fun ApexRgsBrand(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.apexrgs_mark),
            contentDescription = null,
            modifier = Modifier.size(52.dp),
        )
        Column {
            Text(
                text =
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = colors.onSurface)) { append("Apex") }
                        withStyle(SpanStyle(color = colors.primary)) { append("RGS") }
                    },
                style = MaterialTheme.typography.headlineMedium,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = stringResource(R.string.apexrgs_credit).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 2.5.sp,
                color = colors.primary,
            )
        }
    }
}
