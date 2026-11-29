package com.deepseek.balance.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatusChip(
    text: String,
    color: Color,
    containerColor: Color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
    labelColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    SuggestionChip(
        onClick = { },
        label = {
            GlassText(
                text = text,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        icon = {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        },
        shape = MaterialTheme.shapes.extraLarge,
        colors = SuggestionChipDefaults.suggestionChipColors(
            containerColor = containerColor,
            labelColor = labelColor,
            iconContentColor = labelColor,
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun StatusChipPreview() {
    MaterialTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            StatusChip(text = "低于预警线", color = Color(0xFFFFAA00))
        }
    }
}
