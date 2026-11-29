package com.uc.caffeine.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R
import com.uc.caffeine.util.ExposureFeedback

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExposureFeedbackDialog(onDismiss: () -> Unit, onSave: (ExposureFeedback) -> Unit, savedToday: Int = 0) {
    var saving by remember { mutableStateOf(false) }
    var effect by rememberSaveable { mutableIntStateOf(-1) }
    var alertness by rememberSaveable { mutableIntStateOf(-1) }
    var headache by rememberSaveable { mutableIntStateOf(-1) }
    var mood by rememberSaveable { mutableIntStateOf(-1) }
    var jitter by rememberSaveable { mutableIntStateOf(-1) }
    var quality by rememberSaveable { mutableIntStateOf(-1) }
    var hours by rememberSaveable { mutableStateOf("") }
    var latency by rememberSaveable { mutableStateOf("") }
    var duration by rememberSaveable { mutableStateOf("") }
    var alcohol by rememberSaveable { mutableIntStateOf(-1) }
    var medication by rememberSaveable { mutableIntStateOf(-1) }
    val durationMinutes = duration.toIntOrNull()?.takeIf { it in 0..1440 }
    val elapsed = hours.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in 1.0..36.0 }
    val minutes = latency.toIntOrNull()?.takeIf { it in 0..360 }
    val sleepRequested = quality >= 0 || hours.isNotBlank() || latency.isNotBlank() || duration.isNotBlank()
    val sleepValid = !sleepRequested || (elapsed != null && (latency.isBlank() || minutes != null) && (quality >= 0 || minutes != null || durationMinutes != null) &&
        (duration.isBlank() || (durationMinutes != null && durationMinutes <= elapsed * 60)))
    val any = effect >= 0 || alertness >= 0 || headache >= 0 || mood >= 0 || jitter >= 0 || sleepRequested || alcohol >= 0 || medication >= 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adaptive_feedback_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.adaptive_feedback_optional))
                Text(stringResource(R.string.model_feedback_today, savedToday), style = MaterialTheme.typography.bodySmall)
                FeedbackChoices(R.string.adaptive_feedback_effect, effect, { effect = it },
                    listOf(R.string.adaptive_feedback_weak_short, R.string.adaptive_feedback_usual_short, R.string.adaptive_feedback_strong_short))
                FeedbackChoices(R.string.adaptive_feedback_alertness, alertness, { alertness = it })
                FeedbackChoices(R.string.adaptive_feedback_headache, headache, { headache = it },
                    listOf(R.string.adaptive_feedback_none, R.string.adaptive_feedback_mild, R.string.adaptive_feedback_strong_short))
                FeedbackChoices(R.string.adaptive_feedback_mood, mood, { mood = it })
                FeedbackChoices(R.string.adaptive_feedback_jitter, jitter, { jitter = it },
                    listOf(R.string.adaptive_feedback_none, R.string.adaptive_feedback_mild, R.string.adaptive_feedback_strong_short))
                FeedbackChoices(R.string.model_feedback_alcohol, alcohol, { alcohol = it }, listOf(R.string.model_no, R.string.model_yes))
                FeedbackChoices(R.string.model_feedback_medication, medication, { medication = it }, listOf(R.string.model_no, R.string.model_yes))
                HorizontalDivider()
                Text(stringResource(R.string.adaptive_feedback_sleep), style = MaterialTheme.typography.titleSmall)
                FeedbackChoices(R.string.adaptive_feedback_sleep_quality, quality, { quality = it },
                    listOf(R.string.adaptive_feedback_poor, R.string.adaptive_feedback_fair, R.string.adaptive_feedback_good))
                OutlinedTextField(hours, { hours = it.take(5) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.adaptive_feedback_sleep_hours)) },
                    isError = hours.isNotBlank() && elapsed == null)
                OutlinedTextField(latency, { latency = it.take(3) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.adaptive_feedback_sleep_latency)) },
                    isError = latency.isNotBlank() && minutes == null)
                OutlinedTextField(duration, { duration = it.take(4) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.model_feedback_duration)) },
                    isError = duration.isNotBlank() && (durationMinutes == null || elapsed?.let { durationMinutes > it * 60 } == true))
                Text(stringResource(R.string.model_feedback_health_connect_note), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.adaptive_feedback_sleep_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = any && sleepValid && !saving, onClick = {
                if (saving) return@TextButton
                saving = true
                val now = System.currentTimeMillis()
                onSave(ExposureFeedback(now, if (effect >= 0) effect - 1 else 0,
                    alertness, headache, mood, jitter, elapsed?.let { now - (it * 3_600_000).toLong() } ?: 0L,
                    quality, minutes ?: -1, effectObserved = effect >= 0, legacy = false, sleepDurationMinutes = durationMinutes ?: -1,
                    recentAlcohol = alcohol, medicationChange = medication))
            }) { Text(stringResource(R.string.adaptive_feedback_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FeedbackChoices(title: Int, selected: Int, select: (Int) -> Unit,
    labels: List<Int> = listOf(R.string.adaptive_feedback_low, R.string.adaptive_feedback_usual_short, R.string.adaptive_feedback_high)) {
    Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(selected = selected == index, onClick = { select(if (selected == index) -1 else index) },
                label = { Text(stringResource(label)) })
        }
    }
}
