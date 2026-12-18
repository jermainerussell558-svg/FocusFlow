package com.example.focusflow.ui
import com.example.focusflow.AiConfig
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import androidx.compose.ui.platform.LocalContext
import com.example.focusflow.Lang

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// One task the AI found in the user's note.
data class ParsedTask(val title: String, val labels: List<String>, val dueMillis: Long?)

// Sends the user's note to Gemini (through Firebase AI Logic) and reads back JSON.
object AiTaskParser {
    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = AiConfig.MODEL,
            generationConfig = generationConfig { responseMimeType = "application/json" }
        )
    }

    private val dueFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    suspend fun parse(text: String, labelNames: List<String>): List<ParsedTask> {
        val now = ZonedDateTime.now()
        val labelList = if (labelNames.isEmpty()) "none" else labelNames.joinToString(", ")
        val prompt = """
            You turn a short note into one or more to-do tasks.
            Today is ${now.toLocalDate()} (${now.dayOfWeek}) and the time is ${now.format(DateTimeFormatter.ofPattern("HH:mm"))}.
            The user's labels are: $labelList.
            Reply with JSON only, in exactly this shape:
            {"tasks":[{"title":"...","labels":["..."],"due":"yyyy-MM-dd HH:mm"}]}
            Rules:
            - One task for each separate thing the note asks for. If the note is a single thing, return one task.
            - "title" is short and clear, in the same language as the note.
            - "labels" may only contain names from the label list above. Use an empty list if none fit.
            - "due" is the due date and time in 24-hour local time, or null if the note gives no date.
              If there is a date but no time, use 09:00.
            Note: "$text"
        """.trimIndent()

        val reply = model.generateContent(prompt).text ?: error("The AI returned nothing.")
        val cleaned = reply.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val array = JSONObject(cleaned).getJSONArray("tasks")

        val result = mutableListOf<ParsedTask>()
        for (i in 0 until minOf(array.length(), 10)) {
            val o = array.getJSONObject(i)
            val title = o.optString("title").trim()
            if (title.isBlank()) continue

            // Only keep labels that really exist (matching upper/lower case).
            val chosen = mutableListOf<String>()
            val rawLabels = o.optJSONArray("labels")
            if (rawLabels != null) {
                for (k in 0 until rawLabels.length()) {
                    val match = labelNames.firstOrNull { it.equals(rawLabels.optString(k), ignoreCase = true) }
                    if (match != null && match !in chosen) chosen += match
                }
            }
            val due = if (o.isNull("due")) null else runCatching {
                LocalDateTime.parse(o.getString("due").replace('T', ' ').take(16), dueFormat)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrNull()

            result += ParsedTask(title, chosen, due)
        }
        if (result.isEmpty()) error("I could not find a task in that.")
        return result
    }
}

private fun showDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault()))

// Type or speak a note. The AI proposes one or more tasks, and you tick the ones to add.
@Composable
fun AiQuickAddDialog(
    labelNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<ParsedTask>) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ParsedTask>>(emptyList()) }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    fun ask(input: String) {
        scope.launch {
            busy = true
            errorText = null
            try {
                val list = withTimeout(AiConfig.TASK_TIMEOUT_MS) { AiTaskParser.parse(input, labelNames) }
                results = list
                picked = list.indices.toSet()          // everything ticked by default
            } catch (e: TimeoutCancellationException) {
                errorText = ctx.getString(R.string.ai_timeout)
            } catch (e: Exception) {
                errorText = ctx.getString(R.string.ai_error, e.localizedMessage ?: "")
            }
            busy = false
        }
    }

    // Voice: Android's own speech screen. No microphone permission is needed in our app.
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                text = spoken
                results = emptyList()
                ask(spoken)                              // send it to the AI straight away
            }
        }
    }
    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, ctx.getString(R.string.voice_prompt))
            Lang.speechTag(ctx)?.let { putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
        }
        try {
            speech.launch(intent)
        } catch (e: ActivityNotFoundException) {
            errorText = ctx.getString(R.string.voice_unavailable)
        }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_quick_add_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; results = emptyList(); errorText = null },
                    label = { Text(stringResource(R.string.ai_type_or_mic)) },
                    placeholder = { Text(stringResource(R.string.ai_placeholder)) },
                    trailingIcon = {
                        IconButton(onClick = { listen() }, enabled = !busy) {
                            Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.cd_speak))
                        }
                    },
                    minLines = 2,
                    enabled = !busy
                )
                Spacer(Modifier.height(12.dp))
                if (busy) Text(stringResource(R.string.thinking))
                results.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            modifier = Modifier.semantics { contentDescription = r.title },
                            checked = i in picked,
                            onCheckedChange = { picked = if (it) picked + i else picked - i }
                        )
                        Column {
                            Text(r.title, style = MaterialTheme.typography.bodyLarge)
                            val details = listOfNotNull(
                                r.labels.takeIf { it.isNotEmpty() }?.joinToString(", "),
                                r.dueMillis?.let { showDateTime(it) }
                            ).joinToString(" \u00B7 ")
                            if (details.isNotEmpty()) {
                                Text(
                                    details,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                errorText?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (results.isEmpty()) {
                TextButton(enabled = text.isNotBlank() && !busy, onClick = { ask(text) }) { Text(stringResource(R.string.ask_ai)) }
            } else {
                // You always confirm. Nothing from the AI is saved by itself.
                TextButton(
                    enabled = picked.isNotEmpty(),
                    onClick = { onConfirm(results.filterIndexed { i, _ -> i in picked }) }
                ) { Text(stringResource(R.string.add_n_tasks, picked.size)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
