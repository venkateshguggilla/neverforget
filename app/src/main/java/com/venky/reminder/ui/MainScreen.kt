package com.venky.reminder.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import com.venky.reminder.R
import com.venky.reminder.model.ReminderType
import com.venky.reminder.ui.advanced.AdvancedReminderScreen
import com.venky.reminder.ui.bs.BsNavTabs
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.edit.EditOneTimeScreen
import com.venky.reminder.ui.list.ReminderListScreen
import com.venky.reminder.ui.simple.SimpleReminderScreen
import com.venky.reminder.ui.theme.LocalBsColors
import kotlinx.coroutines.launch

private val tabs = listOf(
    "Simple" to R.drawable.ic_tab_simple,
    "Advanced" to R.drawable.ic_tab_advanced,
)

/** Screens, kept as a string so they survive rotation and process death. The list is home. */
private sealed interface Route {
    data object List : Route
    /** New reminder: the Simple and Advanced tabs. */
    data object Add : Route
    data class Edit(val id: Long, val type: ReminderType) : Route

    fun encode(): String = when (this) {
        List -> "list"
        Add -> "add"
        is Edit -> "edit:$id:${type.name}"
    }

    /** Where back goes from here; null at the top. */
    fun parent(): Route? = when (this) {
        List -> null
        Add, is Edit -> List
    }

    companion object {
        fun decode(value: String): Route = when {
            value == "add" -> Add
            value.startsWith("edit:") -> value.split(":").let { Edit(it[1].toLong(), ReminderType.valueOf(it[2])) }
            else -> List
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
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
    route.parent()?.let { parent -> BackHandler { navigate(parent) } }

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
                            Route.Add -> "New reminder"
                            is Route.Edit -> "Edit reminder"
                        },
                        modifier = Modifier.semantics { heading() },
                    )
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
                ExtendedFloatingActionButton(
                    text = { Text("New reminder") },
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    onClick = { navigate(Route.Add) },
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    // The animated label isn't exposed to accessibility services on its own.
                    modifier = Modifier.semantics { contentDescription = "New reminder" },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (route) {
                Route.List -> ReminderListScreen(
                    onEdit = { navigate(Route.Edit(it.id, it.type)) },
                    onUndoable = showUndo,
                )
                Route.Add -> {
                    BsNavTabs(
                        tabs = tabs,
                        selected = selectedTab,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.readableWidth(),
                    )
                    // Back to the list once saved, where the new reminder shows up.
                    when (selectedTab) {
                        0 -> SimpleReminderScreen(onMessage = showMessage, onSaved = { navigate(Route.List) })
                        else -> AdvancedReminderScreen(onMessage = showMessage, onSaved = { navigate(Route.List) })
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
