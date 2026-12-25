package ai.antigem.ui.components

import ai.antigem.data.audio.ChatReadAloud
import ai.antigem.data.audio.ReadAloudState
import ai.antigem.data.audio.speech.PronunciationCardEntry
import ai.antigem.data.audio.speech.PronunciationCards
import ai.antigem.data.audio.speech.PronunciationPractice
import ai.antigem.data.audio.speech.pronunciationScore
import ai.antigem.data.clipboard.SafeClipboard
import ai.antigem.i18n.L
import ai.antigem.theme.AppColors
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.delay

private sealed interface PracticeState {
    object Idle : PracticeState
    data class Listening(val heard: String = "") : PracticeState
    data class Result(val heard: String, val score: Float) : PracticeState
    data class Error(val message: String) : PracticeState
}

private const val PRACTICE_PASS_SCORE = 0.72f

/**
 * A ```pronunciation block: a Liquid Glass card with the word, its respelling, on-device play/pause and speed,
 * copy, voice practice (Android speech recognition) and a saved flashcard. Playback reuses [ChatReadAloud] with the
 * chat voice profile (on-device neural voices by default).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PronunciationCardView(
    word: String,
    respelling: String,
    language: String,
    complete: Boolean = true,
    modifier: Modifier = Modifier
) {
    val phrase = remember(word) { word.trim() }
    if (phrase.isEmpty()) return
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val spelling = remember(respelling) { respelling.trim().uppercase(Locale.ROOT) }

    // One shared selection player: only this card's own start owns the selection target while its text is being read.
    val playback by ChatReadAloud.state.collectAsState()
    var ownPlayback by remember(phrase) { mutableStateOf(false) }
    val isMine = ownPlayback && playback.isSelection &&
        (playback.preview.isEmpty() || playback.preview.contains(phrase, ignoreCase = true))
    val active: ReadAloudState? = if (isMine) playback else null
    LaunchedEffect(playback.isActive) {
        if (!playback.isActive) ownPlayback = false
    }
    val onPlay: () -> Unit = {
        if (active == null) {
            ownPlayback = true
            ChatReadAloud.playSelection(context, phrase)
        } else when {
            active.isLoading -> ChatReadAloud.stop()
            active.isPlaying -> ChatReadAloud.pause()
            else -> ChatReadAloud.resume(context)
        }
    }
    val playLabel = when {
        active?.isLoading == true -> L.components.pronunciation.loading
        active?.isPlaying == true -> L.components.pronunciation.pause
        active?.isPaused == true || active?.isFinished == true -> L.components.pronunciation.resume
        else -> L.components.pronunciation.play
    }

    val speed = playback.speed
    val speedLabel = remember(speed) {
        val formatted = ChatReadAloud.formatSpeed(speed)
        if (formatted.endsWith("x")) "×" + formatted.dropLast(1) else formatted
    }
    val onSpeed: () -> Unit = {
        val speeds = ChatReadAloud.SPEEDS
        val index = speeds.indexOfFirst { kotlin.math.abs(it - speed) < 0.001f }
            .let { if (it >= 0) it else speeds.indexOfFirst { it == 1f }.coerceAtLeast(0) }
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        ChatReadAloud.setSpeed(context, speeds[(index + 1) % speeds.size])
    }

    var copied by remember(phrase, spelling) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    val onCopy: () -> Unit = {
        val text = spelling.ifEmpty { phrase }
        if (SafeClipboard.copy(context, L.components.pronunciation.copy, text)) {
            copied = true
            Toast.makeText(context, L.components.pronunciation.copied, Toast.LENGTH_SHORT).show()
        }
    }

    // Learn the word by ear: one-shot speech recognition, scored against the card's word.
    var practice by remember(phrase) { mutableStateOf<PracticeState>(PracticeState.Idle) }
    val recognizer = remember(phrase) { PronunciationPractice(context) }
    DisposableEffect(recognizer) {
        onDispose { recognizer.destroy() }
    }
    val practiceLanguage = remember(language, phrase) {
        language.trim().ifEmpty {
            if (phrase.any { it.code in 0x0600..0x06FF }) "ar" else "en-US"
        }
    }
    val startPractice: () -> Unit = {
        practice = PracticeState.Listening()
        recognizer.start(
            language = practiceLanguage,
            onPartial = { heard ->
                val current = practice
                if (current is PracticeState.Listening) practice = PracticeState.Listening(heard)
            },
            onResult = { heard ->
                practice = if (heard.isNullOrBlank()) PracticeState.Error(L.components.pronunciation.noSpeech)
                else PracticeState.Result(heard, pronunciationScore(phrase, heard))
            },
            onError = { message -> practice = PracticeState.Error(message) }
        )
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startPractice()
        else practice = PracticeState.Error(L.components.pronunciation.micDenied)
    }
    val onPractice: () -> Unit = {
        if (practice is PracticeState.Listening) {
            recognizer.stop()
            practice = PracticeState.Idle
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) {
            startPractice()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    val practiceLabel = when (practice) {
        is PracticeState.Listening -> L.components.pronunciation.stopPractice
        is PracticeState.Result, is PracticeState.Error -> L.components.pronunciation.tryAgain
        PracticeState.Idle -> L.components.pronunciation.practice
    }
    val practiceIcon: ImageVector = when (practice) {
        is PracticeState.Listening -> ChatActionIcons.Stop
        is PracticeState.Result, is PracticeState.Error -> Icons.Outlined.Refresh
        PracticeState.Idle -> Icons.Outlined.Mic
    }

    // Flashcards live only on this phone (SharedPreferences), one saved entry per word.
    var cards by remember { mutableStateOf(PronunciationCards.cards(context)) }
    val inCards = cards.any { it.word.equals(phrase, ignoreCase = true) }
    var showCards by remember { mutableStateOf(false) }
    val onCard: () -> Unit = {
        if (inCards) {
            showCards = true
        } else {
            val added = PronunciationCards.add(
                context,
                PronunciationCardEntry(word = phrase, respelling = spelling, language = language.trim())
            )
            cards = PronunciationCards.cards(context)
            Toast.makeText(
                context,
                if (added) L.components.pronunciation.added else L.components.pronunciation.exists,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    if (showCards) {
        PronunciationCardsDialog(
            cards = cards,
            onRemove = { entry ->
                PronunciationCards.remove(context, entry.word)
                cards = PronunciationCards.cards(context)
            },
            onDismiss = { showCards = false }
        )
    }

    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(6.dp)
            .chatGlass(shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                L.components.pronunciation.title,
                modifier = Modifier.weight(1f).semantics { heading() },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant
            )
            if (!complete) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.primary)
            }
            Box(
                Modifier
                    .a11yMinTouchTarget(LocalTalkBackOn.current)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = .08f))
                    .clickable(role = Role.Button, onClick = onCopy)
                    .semantics {
                        contentDescription = if (copied) {
                            L.components.pronunciation.copied
                        } else {
                            L.components.pronunciation.copy
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (copied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = colors.primary
                )
            }
        }

        Text(
            phrase,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface
        )
        if (spelling.isNotEmpty()) {
            Text(
                spelling,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                color = colors.onSurface.copy(alpha = .62f)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable(role = Role.Button, onClick = onPlay)
                    .padding(horizontal = 16.dp)
                    .semantics(mergeDescendants = true) { contentDescription = playLabel },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (active?.isLoading == true) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        color = colors.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        if (active?.isPlaying == true) Icons.Rounded.Pause else ChatActionIcons.Volume,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.onPrimary
                    )
                }
                Text(
                    playLabel,
                    color = colors.onPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = if (active != null) .16f else .09f))
                    .clickable(role = Role.Button, onClick = onSpeed)
                    .a11yMinTouchTarget(LocalTalkBackOn.current)
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 12.dp)
                    .semantics {
                        contentDescription = "${L.components.readAloud.playbackSpeed}, $speedLabel"
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    speedLabel,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary,
                    maxLines = 1
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PronunciationActionPill(
                icon = practiceIcon,
                label = practiceLabel,
                onClick = onPractice,
                active = practice is PracticeState.Listening
            )
            PronunciationActionPill(
                icon = if (inCards) Icons.Filled.Check else Icons.Outlined.BookmarkAdd,
                label = if (inCards) L.components.pronunciation.inCards else L.components.pronunciation.addCards,
                onClick = onCard
            )
        }

        when (val state = practice) {
            PracticeState.Idle -> Unit
            is PracticeState.Listening -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.primary)
                Text(
                    state.heard.ifBlank { L.components.pronunciation.listening },
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
            is PracticeState.Result -> {
                val pass = state.score >= PRACTICE_PASS_SCORE
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (pass) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = if (pass) AppColors.success else AppColors.warning
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            if (pass) L.components.pronunciation.great else L.components.pronunciation.close,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (pass) AppColors.success else AppColors.warning
                        )
                        Text(
                            L.components.pronunciation.heard(state.heard),
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
            is PracticeState.Error -> Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = colors.error
                )
                Text(
                    state.message,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.error,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PronunciationActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(CircleShape)
            .background(colors.primary.copy(alpha = if (active) .18f else .08f))
            .clickable(role = Role.Button, onClick = onClick)
            .a11yMinTouchTarget(LocalTalkBackOn.current)
            .heightIn(min = 38.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.primary)
        Text(
            label,
            color = colors.primary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PronunciationCardsDialog(
    cards: List<PronunciationCardEntry>,
    onRemove: (PronunciationCardEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(L.components.pronunciation.myCards, fontWeight = FontWeight.SemiBold)
                if (cards.isNotEmpty()) {
                    Text(
                        L.components.pronunciation.cardsCount(cards.size),
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            if (cards.isEmpty()) {
                Text(
                    L.components.pronunciation.emptyCards,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.onSurfaceVariant
                )
            } else {
                Column(
                    Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    cards.forEach { card ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(card.word, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                val spelling = card.respelling.trim().uppercase(Locale.ROOT)
                                if (spelling.isNotEmpty()) {
                                    Text(
                                        spelling,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        letterSpacing = 1.sp,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onRemove(card) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = L.components.pronunciation.removeCard,
                                    modifier = Modifier.size(18.dp),
                                    tint = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(L.common.close) }
        }
    )
}
