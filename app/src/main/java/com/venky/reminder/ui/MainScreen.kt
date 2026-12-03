package com.venky.reminder.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.venky.reminder.R
import com.venky.reminder.model.ReminderType
import com.venky.reminder.ui.advanced.AdvancedReminderScreen
import com.venky.reminder.ui.bs.BsNavTabs
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.edit.EditOneTimeScreen
import com.venky.reminder.ui.backup.BackupScreen
import com.venky.reminder.ui.backup.BackupViewModel
import com.venky.reminder.ui.backup.FirstRestoreDialog
import com.venky.reminder.ui.list.AddReminderButtons
import com.venky.reminder.ui.list.ReminderListScreen
import com.venky.reminder.ui.simple.SimpleReminderScreen
import com.venky.reminder.ui.theme.LocalBsColors
import com.venky.reminder.ui.voice.AiModelDialog
import com.venky.reminder.ui.voice.VoiceDone
import com.venky.reminder.ui.voice.VoiceManageDialog
import com.venky.reminder.ui.voice.VoiceReviewDialog
import com.venky.reminder.ui.voice.VoiceViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val tabs = listOf(
    "Simple" to R.drawable.ic_tab_simple,
    "Advanced" to R.drawable.ic_tab_advanced,
)

/** Asks the main screen to start voice input, or (debug builds) hands it recognized text. */
sealed interface VoiceRequest {
    data object Listen : VoiceRequest
    data class Heard(val text: String) : VoiceRequest
}

/** Screens, kept as a string so they survive rotation and process death. The list is home. */
private sealed interface Route {
    data object List : Route
    /** New reminder: the Simple and Advanced tabs, optionally with a title already filled in. */
    data class Add(val title: String? = null) : Route
    data class Edit(val id: Long, val type: ReminderType) : Route
    data object Backup : Route

    fun encode(): String = when (this) {
        List -> "list"
        Backup -> "backup"
        is Add -> if (title == null) "add" else "add:" + URLEncoder.encode(title, "UTF-8")
        is Edit -> "edit:$id:${type.name}"
    }

    /** Where back goes from here; null at the top. */
    fun parent(): Route? = when (this) {
        List -> null
        is Add, is Edit, Backup -> List
    }

    companion object {
        fun decode(value: String): Route = when {
            value == "add" -> Add()
            value == "backup" -> Backup
            value.startsWith("add:") -> Add(URLDecoder.decode(value.removePrefix("add:"), "UTF-8"))
            value.startsWith("edit:") -> value.split(":").let { Edit(it[1].toLong(), ReminderType.valueOf(it[2])) }
            else -> List
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(voiceRequests: Flow<VoiceRequest> = emptyFlow()) {
    var routeKey by rememberSaveable { mutableStateOf(Route.List.encode()) }
    val route = Route.decode(routeKey)
    val navigate: (Route) -> Unit = { routeKey = it.encode() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }
    val showUndo: (String, () -> Unit) -> Unit = { message, undo ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }
    RequestNotificationPermission()

    // Voice: Android's own speech recognition listens; VoiceParser (on the device) understands.
    val voice: VoiceViewModel = viewModel(factory = VoiceViewModel.Factory)
    val review by voice.review.collectAsStateWithLifecycle()
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) voice.onHeard(text)
    }
    val listen: () -> Unit = {
        try {
            speech.launch(speechIntent())
        } catch (_: ActivityNotFoundException) {
            showMessage("Voice input isn't available on this phone")
        }
    }
    LaunchedEffect(voiceRequests) {
        voiceRequests.collect { request ->
            when (request) {
                VoiceRequest.Listen -> listen()
                is VoiceRequest.Heard -> voice.onHeard(request.text)
            }
        }
    }
    LaunchedEffect(voice) {
        voice.saved.collect { at -> showMessage("Reminder set for ${at.format(savedFormat)}") }
    }
    LaunchedEffect(voice) {
        voice.done.collect { done ->
            when (done) {
                is VoiceDone.Deleted -> showUndo("Deleted \u201c${done.reminder.title}\u201d") { voice.undoDelete(done.reminder) }
                is VoiceDone.Updated -> showMessage("Updated \u201c${done.reminder.title}\u201d")
            }
        }
    }
    val manage by voice.manage.collectAsStateWithLifecycle()
    val viaAi by voice.viaAi.collectAsStateWithLifecycle()
    val aiStatus by voice.aiStatus.collectAsStateWithLifecycle()
    var showAiModel by rememberSaveable { mutableStateOf(false) }
    if (showAiModel) {
        AiModelDialog(
            status = aiStatus,
            onDownload = { voice.downloadAi() },
            onUseMobileData = { voice.useMobileDataForAi() },
            onRemove = { voice.removeAi() },
            onDismiss = { showAiModel = false },
        )
    }
    manage?.let { current ->
        VoiceManageDialog(
            state = current,
            viaAi = viaAi,
            onConfirm = { voice.confirm() },
            onPick = { voice.pick(it) },
            onTryAgain = {
                voice.dismissManage()
                listen()
            },
            onDismiss = voice::dismissManage,
        )
    }
    review?.let { current ->
        VoiceReviewDialog(
            review = current,
            viaAi = viaAi,
            onTitleChange = voice::onTitleChange,
            onAlertChange = voice::onAlertChange,
            onSave = { voice.save() },
            onTryAgain = {
                voice.dismiss()
                listen()
            },
            onSetTimeManually = {
                voice.dismiss()
                navigate(Route.Add(current.title))
            },
            onDismiss = voice::dismiss,
        )
    }
    route.parent()?.let { parent -> BackHandler { navigate(parent) } }

    // Backup: one view model for the Backup screen and the first-launch "Restore?" offer.
    val backupViewModel: BackupViewModel = viewModel(factory = BackupViewModel.Factory)
    val backupState by backupViewModel.state.collectAsStateWithLifecycle()
    if (route == Route.List && backupState.offerFirstRestore && review == null && manage == null) {
        FirstRestoreDialog(
            onRestore = {
                backupViewModel.dismissFirstRestore()
                navigate(Route.Backup)
                backupViewModel.connect()
            },
            onNotNow = backupViewModel::dismissFirstRestore,
        )
    }

    Scaffold(
        topBar = {
            // Bootstrap's `.navbar.bg-primary` with white text (a raised dark surface in dark mode).
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LocalBsColors.current.navbar,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
                title = {
                    Text(
                        when (route) {
                            Route.List -> stringResource(R.string.app_name)
                            is Route.Add -> "New reminder"
                            is Route.Edit -> "Edit reminder"
                            Route.Backup -> "Backup"
                        },
                        modifier = Modifier.semantics { heading() },
                    )
                },
                actions = {
                    if (route == Route.List) {
                        IconButton(onClick = { navigate(Route.Backup) }) {
                            Icon(painterResource(R.drawable.ic_backup), contentDescription = "Backup")
                        }
                    }
                    if (route == Route.List && voice.hasAi) {
                        IconButton(onClick = { showAiModel = true }) {
                            Icon(painterResource(R.drawable.ic_ai), contentDescription = "On-device AI")
                        }
                    }
                },
                navigationIcon = {
                    route.parent()?.let { parent ->
                        IconButton(onClick = { navigate(parent) }) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                        }
                    }
                },
            )
        },
        // Adding is the main action, so it's a labeled button within thumb reach rather than
        // a small icon in the top bar.
        floatingActionButton = {
            if (route == Route.List) {
                AddReminderButtons(onNew = { navigate(Route.Add()) }, onVoice = listen)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (route) {
                Route.Backup -> BackupScreen(backupViewModel, onMessage = showMessage)
                Route.List -> ReminderListScreen(
                    onEdit = { navigate(Route.Edit(it.id, it.type)) },
                    onUndoable = showUndo,
                )
                is Route.Add -> {
                    BsNavTabs(
                        tabs = tabs,
                        selected = selectedTab,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.readableWidth(),
                    )
                    // Back to the list once saved, where the new reminder shows up.
                    when (selectedTab) {
                        0 -> SimpleReminderScreen(
                            onMessage = showMessage,
                            onSaved = { navigate(Route.List) },
                            initialTitle = route.title,
                        )
                        else -> AdvancedReminderScreen(
                            onMessage = showMessage,
                            onSaved = { navigate(Route.List) },
                            initialTitle = route.title,
                        )
                    }
                }
                is Route.Edit -> when (route.type) {
                    ReminderType.ONE_TIME -> EditOneTimeScreen(
                        id = route.id,
                        onMessage = showMessage,
                        onSaved = { navigate(Route.List) },
                    )
                    else -> AdvancedReminderScreen(
                        onMessage = showMessage,
                        editId = route.id,
                        onSaved = { navigate(Route.List) },
                    )
                }
            }
        }
    }
}

private val savedFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

/**
 * Google's speech recognition screen: no microphone permission needed in this app, and
 * offline where the phone has the language downloaded. The parser understands English.
 */
private fun speechIntent(): Intent {
    val locale = Locale.getDefault()
    val language = if (locale.language == "en") locale.toLanguageTag() else "en-US"
    return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a reminder, like \u201Ccall mom in 15 minutes\u201D, or \u201Cdelete call mom\u201D")
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
}

/** Asks once per launch on Android 13+; reminders still save if the user declines. */
@Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
