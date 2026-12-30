package com.crowleysimon.launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.theme.FamilyMotion
import com.crowleysimon.family.ui.theme.FamilyTheme
import com.crowleysimon.launcher.R

/** The T9 query display: digits, with `0` shown as the word separator it is. */
@Composable
fun QueryStrip(query: String, modifier: Modifier = Modifier) {
    val colors = FamilyTheme.colors
    val shape = RoundedCornerShape(8.dp)
    val active = query.isNotEmpty()
    val containerColor by animateColorAsState(
        targetValue = if (active) colors.focusFill else colors.surfaceSubtle,
        animationSpec = FamilyMotion.fastSpec(),
        label = "queryStripContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) colors.accent else Color.Transparent,
        animationSpec = FamilyMotion.fastSpec(),
        label = "queryStripBorder",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor, shape)
            .border(width = 1.5.dp, color = borderColor, shape = shape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        if (!active) {
            Text(
                text = stringResource(R.string.allapps_query_empty),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary,
            )
        } else {
            Text(
                text = query.replace('0', ' '),
                style = MaterialTheme.typography.titleMedium,
                color = colors.accent,
            )
        }
    }
}
