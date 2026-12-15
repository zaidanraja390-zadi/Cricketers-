package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.MatchStatus
import com.example.ui.components.CricketFormatters
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiCoachViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiCoachUiState {
    data object Idle : AiCoachUiState
    data object Loading : AiCoachUiState
    data class Streaming(val partialText: String) : AiCoachUiState
    data class Success(val text: String) : AiCoachUiState
    data class Error(val message: String) : AiCoachUiState
}

sealed interface TacticalBriefUiState {
    data object Idle : TacticalBriefUiState
    data object Loading : TacticalBriefUiState
    data class Success(val brief: TacticalBrief) : TacticalBriefUiState
    data class Error(val message: String) : TacticalBriefUiState
}

data class TacticalBrief(
    val headline: String,
    val tossRecommendation: String,
    val powerplayPlan: String,
    val keyFocusArea: String,
    val checklist: List<String>
)

data class AiCoachMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String
)

class AiCoachViewModel : ViewModel() {

    private val coachSystemInstruction: Content by lazy {
        content {
            text(
                "You are an expert Cricket Coach and Match Strategist inside the Cricketers app. " +
                    "Give concise, practical, actionable cricket advice on batting order, bowling changes, " +
                    "field placements, powerplay & death-over tactics, run chases, and training drills. " +
                    "Tailor recommendations to the player's or team's live stats when provided. " +
                    "Never invent match scores that weren't provided; if stats are empty, offer clear general guidance."
            )
        }
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = coachSystemInstruction
        )

    private val primaryChatModel by lazy {
        createChatModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val briefSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "headline" to Schema.string(description = "Short tactical brief title"),
                "tossRecommendation" to Schema.string(description = "Bat or bowl first advice with reason"),
                "powerplayPlan" to Schema.string(description = "Powerplay strategy for batting and bowling"),
                "keyFocusArea" to Schema.string(description = "Primary strength or gap to address"),
                "checklist" to Schema.array(
                    items = Schema.string(),
                    description = "3 to 5 concise pre-match or training action steps"
                )
            )
        )
    }

    private fun briefConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = briefSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryBriefModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = briefConfig(ThinkingLevel.LOW),
            systemInstruction = coachSystemInstruction
        )
    }

    private val fallbackBriefModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = briefConfig(ThinkingLevel.MINIMAL),
            systemInstruction = coachSystemInstruction
        )
    }

    private val conversationHistory = mutableListOf<Content>()

    private val _messages = MutableStateFlow<List<AiCoachMessage>>(emptyList())
    val messages: StateFlow<List<AiCoachMessage>> = _messages.asStateFlow()

    private val _uiState = MutableStateFlow<AiCoachUiState>(AiCoachUiState.Idle)
    val uiState: StateFlow<AiCoachUiState> = _uiState.asStateFlow()

    private val _briefState = MutableStateFlow<TacticalBriefUiState>(TacticalBriefUiState.Idle)
    val briefState: StateFlow<TacticalBriefUiState> = _briefState.asStateFlow()

    private var lastSubmittedPrompt: String? = null
    private var lastContextText: String = ""

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun sendPrompt(prompt: String, appState: AppUiState) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        if (_uiState.value is AiCoachUiState.Loading || _uiState.value is AiCoachUiState.Streaming) return

        val contextBlock = buildCricketContext(appState)
        lastSubmittedPrompt = cleanPrompt
        lastContextText = contextBlock

        val userBubble = AiCoachMessage(isUser = true, text = cleanPrompt)
        _messages.value = _messages.value + userBubble
        _uiState.value = AiCoachUiState.Loading

        val promptWithContext = if (contextBlock.isNotBlank()) {
            "Current App Context:\n$contextBlock\n\nUser Question: $cleanPrompt"
        } else {
            cleanPrompt
        }

        viewModelScope.launch {
            try {
                val replyText = runWithFallback(
                    primary = primaryChatModel,
                    fallback = fallbackChatModel
                ) { model ->
                    _uiState.value = AiCoachUiState.Loading
                    val chat = model.startChat(history = conversationHistory.toList())
                    val accumulated = StringBuilder()
                    chat.sendMessageStream(promptWithContext).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _uiState.value = AiCoachUiState.Streaming(accumulated.toString())
                        }
                    }
                    accumulated.toString()
                }

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(promptWithContext) })
                    conversationHistory.add(content("model") { text(replyText) })
                    _messages.value = _messages.value + AiCoachMessage(isUser = false, text = replyText)
                    _uiState.value = AiCoachUiState.Success(replyText)
                } else {
                    _uiState.value = AiCoachUiState.Error("Coach returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Streaming coach response timed out after fallback attempt", e)
                _uiState.value = AiCoachUiState.Error("Request timed out. Check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Coach streaming failed", e)
                _uiState.value = AiCoachUiState.Error(
                    e.localizedMessage ?: "Unable to reach AI Coach."
                )
            }
        }
    }

    fun retryLastPrompt(appState: AppUiState) {
        val prompt = lastSubmittedPrompt ?: return
        if (_uiState.value is AiCoachUiState.Loading || _uiState.value is AiCoachUiState.Streaming) return

        val contextBlock = lastContextText.ifBlank { buildCricketContext(appState) }
        val promptWithContext = if (contextBlock.isNotBlank()) {
            "Current App Context:\n$contextBlock\n\nUser Question: $prompt"
        } else {
            prompt
        }

        _uiState.value = AiCoachUiState.Loading
        viewModelScope.launch {
            try {
                val replyText = runWithFallback(
                    primary = primaryChatModel,
                    fallback = fallbackChatModel
                ) { model ->
                    _uiState.value = AiCoachUiState.Loading
                    val chat = model.startChat(history = conversationHistory.toList())
                    val accumulated = StringBuilder()
                    chat.sendMessageStream(promptWithContext).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _uiState.value = AiCoachUiState.Streaming(accumulated.toString())
                        }
                    }
                    accumulated.toString()
                }

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(promptWithContext) })
                    conversationHistory.add(content("model") { text(replyText) })
                    _messages.value = _messages.value + AiCoachMessage(isUser = false, text = replyText)
                    _uiState.value = AiCoachUiState.Success(replyText)
                } else {
                    _uiState.value = AiCoachUiState.Error("Coach returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Retry timed out", e)
                _uiState.value = AiCoachUiState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Retry failed", e)
                _uiState.value = AiCoachUiState.Error(e.localizedMessage ?: "Unable to reach AI Coach.")
            }
        }
    }

    fun generateTacticalBrief(appState: AppUiState) {
        if (_briefState.value is TacticalBriefUiState.Loading) return

        val contextBlock = buildCricketContext(appState)
        val prompt = buildString {
            appendLine("Create a concise, high-impact tactical cricket brief based on this user and squad context:")
            appendLine(contextBlock)
            appendLine("Provide a headline, tossRecommendation, powerplayPlan, keyFocusArea, and a 3 to 5 item checklist.")
        }

        viewModelScope.launch {
            _briefState.value = TacticalBriefUiState.Loading
            try {
                val jsonString = runWithFallback(
                    primary = primaryBriefModel,
                    fallback = fallbackBriefModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    _briefState.value = TacticalBriefUiState.Error("Tactical brief returned empty response.")
                    return@launch
                }

                val json = JSONObject(jsonString)
                val checklistJson = json.optJSONArray("checklist")
                val checklist = buildList {
                    if (checklistJson != null) {
                        for (i in 0 until checklistJson.length()) {
                            val item = checklistJson.optString(i).trim()
                            if (item.isNotBlank()) add(item)
                        }
                    }
                }
                val brief = TacticalBrief(
                    headline = json.optString("headline", "Matchday Tactical Brief"),
                    tossRecommendation = json.optString("tossRecommendation", ""),
                    powerplayPlan = json.optString("powerplayPlan", ""),
                    keyFocusArea = json.optString("keyFocusArea", ""),
                    checklist = checklist
                )
                _briefState.value = TacticalBriefUiState.Success(brief)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tactical brief generation timed out", e)
                _briefState.value = TacticalBriefUiState.Error("Tactical brief timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate tactical brief", e)
                _briefState.value = TacticalBriefUiState.Error(
                    e.localizedMessage ?: "Failed to generate tactical brief."
                )
            }
        }
    }

    fun clearSession() {
        conversationHistory.clear()
        _messages.value = emptyList()
        _uiState.value = AiCoachUiState.Idle
        _briefState.value = TacticalBriefUiState.Idle
        lastSubmittedPrompt = null
    }

    private fun buildCricketContext(state: AppUiState): String = buildString {
        val user = state.currentUser
        if (user != null) {
            appendLine("User: @${user.username.removePrefix("@")}, Role: ${state.currentRole.label}")
        }
        val myTeam = state.myTeam
        if (myTeam != null) {
            appendLine(
                "Team: ${myTeam.name} (${myTeam.category}, ${myTeam.location}) — Record: ${myTeam.wins}W-${myTeam.losses}L-${myTeam.draws}D"
            )
            if (state.myTeamPlayers.isNotEmpty()) {
                appendLine("Squad (${state.myTeamPlayers.size} players):")
                state.myTeamPlayers.take(12).forEach { p ->
                    appendLine(
                        "- ${p.name} (#${p.jerseyNumber}, ${p.role}): ${p.totalRuns} runs (SR ${String.format("%.1f", p.strikeRate)}), ${p.wickets} wkts (Econ ${String.format("%.2f", p.bowlingEconomy)})"
                    )
                }
            }
        } else {
            appendLine("Team: Not linked to a club yet (Free Agent / Captain onboarding).")
        }

        val liveMatches = state.liveMatches
        if (liveMatches.isNotEmpty()) {
            appendLine("Live Matches:")
            liveMatches.take(3).forEach { m ->
                appendLine(
                    "- ${m.homeTeamName} ${m.homeRuns}/${m.homeWickets} (${CricketFormatters.formatOvers(m.homeLegalBalls)}) vs " +
                        "${m.awayTeamName} ${m.awayRuns}/${m.awayWickets} (${CricketFormatters.formatOvers(m.awayLegalBalls)}), " +
                        "Innings ${m.currentInnings}/${m.oversPerSide} overs at ${m.venue}"
                )
            }
        }

        val upcoming = state.matches.filter {
            it.status == MatchStatus.ACCEPTED.name || it.status == MatchStatus.PENDING.name
        }.take(3)
        if (upcoming.isNotEmpty()) {
            appendLine("Upcoming / Pending Fixtures:")
            upcoming.forEach { m ->
                appendLine("- ${m.homeTeamName} vs ${m.awayTeamName} (${m.format}, ${m.oversPerSide} ov) at ${m.venue} [${m.status}]")
            }
        }
    }.trim()
}
