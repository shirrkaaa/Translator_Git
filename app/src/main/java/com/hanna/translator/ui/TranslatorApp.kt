package com.hanna.translator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.hanna.translator.SessionStatus
import com.hanna.translator.TranslationDirection
import com.hanna.translator.TranslationHistoryItem
import com.hanna.translator.TranslatorUiState
import com.hanna.translator.ui.theme.TranslatorTheme

@Composable
fun TranslatorApp(
    state: TranslatorUiState,
    onDirectionSelected: (TranslationDirection) -> Unit,
    onToggleListening: () -> Unit,
    onToggleSpeech: () -> Unit
) {
    val isActive = state.status != SessionStatus.Idle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Header(
            direction = state.direction,
            status = state.status,
            isSpeechEnabled = state.isSpeechEnabled,
            onToggleSpeech = onToggleSpeech
        )

        DirectionSelector(
            selected = state.direction,
            onDirectionSelected = onDirectionSelected
        )

        LivePanel(
            title = "Сказано",
            text = state.sourceText,
            accent = MaterialTheme.colorScheme.primary
        )

        LivePanel(
            title = "Перевод",
            text = state.translatedText,
            accent = MaterialTheme.colorScheme.secondary
        )

        HistoryPanel(items = state.history)

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onToggleListening,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isActive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        ) {
            Text(
                text = if (isActive) "Stop" else "Start",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun Header(
    direction: TranslationDirection,
    status: SessionStatus,
    isSpeechEnabled: Boolean,
    onToggleSpeech: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Live Translator",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = direction.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        TextButton(onClick = onToggleSpeech) {
            Text(if (isSpeechEnabled) "Voice on" else "Muted")
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .height(10.dp)
                .width(10.dp)
                .clip(CircleShape)
                .background(statusColor(status))
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DirectionSelector(
    selected: TranslationDirection,
    onDirectionSelected: (TranslationDirection) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TranslationDirection.entries.forEach { direction ->
            FilterChip(
                selected = selected == direction,
                onClick = { onDirectionSelected(direction) },
                label = { Text(direction.title) }
            )
        }
    }
}

@Composable
private fun LivePanel(
    title: String,
    text: String,
    accent: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun HistoryPanel(items: List<TranslationHistoryItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "История",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        LazyColumn(
            modifier = Modifier.height(112.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items) { item ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = item.source,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.translation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun statusColor(status: SessionStatus): Color {
    return when (status) {
        SessionStatus.Idle -> Color(0xFF8A94A6)
        SessionStatus.Listening -> Color(0xFF0D9488)
        SessionStatus.Translating -> Color(0xFF2563EB)
        SessionStatus.Speaking -> Color(0xFF7C3AED)
        SessionStatus.Error -> Color(0xFFDC2626)
    }
}

@Preview(showBackground = true)
@Composable
private fun TranslatorAppPreview() {
    TranslatorTheme {
        TranslatorApp(
            state = TranslatorUiState(),
            onDirectionSelected = {},
            onToggleListening = {},
            onToggleSpeech = {}
        )
    }
}
