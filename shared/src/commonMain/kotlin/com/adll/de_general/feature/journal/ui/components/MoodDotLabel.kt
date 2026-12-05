package com.adll.de_general.feature.journal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.adll.de_general.core.ui.theme.MindfulTheme
import com.adll.de_general.feature.journal.domain.JournalMood

/** The design system's 6px mood dot, the same one the composer's chips carry. */
private val MoodDotSize: Dp = 6.dp

/** The mood a person picked, as a dot and its name. Read-only — picking is `MoodChip`'s job. */
@Composable
internal fun MoodDotLabel(mood: JournalMood, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(MindfulTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier
                .size(MoodDotSize)
                .background(MindfulTheme.moods[mood.accent].accent, CircleShape),
        )
        Text(
            mood.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
