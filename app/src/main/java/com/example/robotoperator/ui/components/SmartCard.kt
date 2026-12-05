package com.example.robotoperator.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Radius
import com.example.ui.theme.Spacing

/**
 * The design system's content card: white surface, hairline outline, 8 dp radius, 16 dp inset.
 *
 * Replaces the M3 [androidx.compose.material3.Card] wherever a card should read as a flat
 * technical panel rather than an elevated material surface.
 */
@Composable
fun SmartCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(Radius.md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PureWhite)
            .border(1.dp, BorderHairline, shape)
            .padding(Spacing.lg),
        content = content
    )
}
