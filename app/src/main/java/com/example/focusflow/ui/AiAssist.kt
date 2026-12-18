package com.example.focusflow.ui
import com.example.focusflow.AiConfig

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import org.json.JSONObject

// Extra AI helpers that share the same Gemini connection as AI quick add.
object AiAssist {
    private const val MODEL = AiConfig.MODEL

    // Replies in JSON (used when the app needs to read the answer).
    private val jsonModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig { responseMimeType = "application/json" }
        )
    }

    // Replies in plain text (used when the answer is just shown to the user).
    private val textModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(modelName = MODEL)
    }

    // Splits one task into a few short, ordered steps.
    suspend fun breakdown(title: String): List<String> {
        val prompt = """
            Break this task into 3 to 7 short, concrete steps that a student can do in order.
            Each step is under 8 words and starts with a verb.
            Write the steps in the same language as the task.
            Reply with JSON only, in exactly this shape: {"steps":["...","..."]}
            Task: "$title"
        """.trimIndent()

        val reply = jsonModel.generateContent(prompt).text ?: error("The AI returned nothing.")
        val cleaned = reply.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val array = JSONObject(cleaned).getJSONArray("steps")

        val steps = mutableListOf<String>()
        for (i in 0 until minOf(array.length(), 8)) {
            val step = array.optString(i).trim()
            if (step.isNotBlank()) steps += step
        }
        if (steps.isEmpty()) error("No steps came back.")
        return steps
    }

    // Turns the week's numbers into short, friendly advice. Only numbers are sent, never task titles.
    suspend fun coach(summary: String, languageNote: String = ""): String {
        val prompt = """
            You are a friendly, honest focus coach for a student.
            Here are their numbers for the last 7 days: $summary
            Write a weekly summary of at most 110 words, in plain text with no markdown, in three parts:
            1) what went well, 2) one thing to improve, 3) one specific plan for next week.
            If every number is zero, encourage one small first step instead. Do not invent data.
            $languageNote
        """.trimIndent()

        val reply = textModel.generateContent(prompt).text ?: error("The AI returned nothing.")
        return reply.replace("*", "").trim()
    }
}
