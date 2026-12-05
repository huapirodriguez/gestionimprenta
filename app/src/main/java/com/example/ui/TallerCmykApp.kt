package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.EmailDraft
import com.example.data.EmailDraftHelper
import com.example.data.EmailLaunchResult
import com.example.data.PrintAiRepository
import com.example.data.PrintShopRepository
import com.example.ui.screens.AiAgentScreen
import com.example.ui.screens.ClientsScreen
import com.example.ui.screens.EmailDraftFallbackDialog
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.QuoteScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.CmykCyan
import com.example.ui.theme.CmykMagenta
import com.example.ui.theme.CmykYellow
import com.example.ui.theme.TallerCmykTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun TallerCmykApp() {
    var darkTheme by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    TallerCmykTheme(darkTheme = darkTheme) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        } else {
            val uid = user.uid
            key(uid) {
                AuthenticatedWorkspace(
                    currentUserId = uid,
                    userDisplayEmail = user.email.orEmpty(),
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme }
                )
            }
        }
    }
}

private fun AppTab.icon(): ImageVector = when (this) {
    AppTab.ORDERS -> Icons.Rounded.Print
    AppTab.QUOTE -> Icons.Rounded.Calculate
    AppTab.AI_AGENT -> Icons.Rounded.AutoAwesome
    AppTab.CLIENTS -> Icons.Rounded.People
    AppTab.REPORTS -> Icons.Rounded.BarChart
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    userDisplayEmail: String,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PrintShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                PrintShopViewModel(
                    repository = PrintShopRepository(db),
                    aiRepository = PrintAiRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val materialsState by viewModel.materialsState.collectAsStateWithLifecycle()
    val extrasState by viewModel.extrasState.collectAsStateWithLifecycle()
    val clientsState by viewModel.clientsState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val calcState by viewModel.calculatorState.collectAsStateWithLifecycle()
    val isSavingOrder by viewModel.isSavingOrder.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiStreamingText by viewModel.aiStreamingText.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val monthlySummary by viewModel.monthlyReport.collectAsStateWithLifecycle()
    val availableMonths by viewModel.availableMonths.collectAsStateWithLifecycle()
    val reportAiInsights by viewModel.reportAiInsights.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.ORDERS) }
    var fallbackEmailDraft by remember { mutableStateOf<EmailDraft?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PrintShopEvent.ShowMessage -> {
                    scope.launch { snackbarHostState.showSnackbar(event.message) }
                }
                is PrintShopEvent.NavigateToTab -> {
                    currentTab = event.tab
                }
                is PrintShopEvent.LaunchEmailDraft -> {
                    when (val res = EmailDraftHelper.launchEmailDraft(context, event.draft)) {
                        is EmailLaunchResult.Launched -> {
                            scope.launch { snackbarHostState.showSnackbar("Borrador de correo abierto.") }
                        }
                        is EmailLaunchResult.NoEmailAppFound -> {
                            fallbackEmailDraft = res.draft
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(CmykCyan, CmykMagenta, CmykYellow).forEach { ink ->
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(ink)
                                    )
                                }
                            }
                            Column {
                                Text("Taller CMYK", style = MaterialTheme.typography.titleMedium)
                                if (userDisplayEmail.isNotBlank()) {
                                    Text(
                                        text = userDisplayEmail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Cambiar tema visual"
                            )
                        }
                        IconButton(
                            onClick = { signOutUser(credentialManager, scope) },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Cerrar sesión"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon(), contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon(), contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        AppTab.ORDERS -> OrdersScreen(
                            ordersState = ordersState,
                            onAdvanceStatus = viewModel::changeOrderStatus,
                            onResendEmail = viewModel::resendOrderEmailDraft,
                            onUpdateMetadata = viewModel::updateOrderMetadata,
                            onDeleteOrder = viewModel::deleteOrder,
                            onNavigateToQuote = { currentTab = AppTab.QUOTE }
                        )
                        AppTab.QUOTE -> QuoteScreen(
                            calcState = calcState,
                            materialsState = materialsState,
                            extrasState = extrasState,
                            clientsState = clientsState,
                            isSavingOrder = isSavingOrder,
                            viewModel = viewModel
                        )
                        AppTab.AI_AGENT -> AiAgentScreen(
                            messages = aiMessages,
                            streamingText = aiStreamingText,
                            isBusy = isAiBusy,
                            onSendChat = viewModel::sendAiChatMessage,
                            onGenerateStructuredQuote = viewModel::generateAiQuoteFromPrompt,
                            onApplyQuoteSuggestion = viewModel::applyAiQuoteSuggestionToCalculator
                        )
                        AppTab.CLIENTS -> ClientsScreen(
                            clientsState = clientsState,
                            ordersState = ordersState,
                            onSaveClient = { viewModel.saveClient(it) },
                            onStartQuoteForClient = viewModel::startQuoteForClient
                        )
                        AppTab.REPORTS -> ReportsScreen(
                            summary = monthlySummary,
                            availableMonths = availableMonths,
                            aiInsightsState = reportAiInsights,
                            onSelectMonth = viewModel::selectReportMonth,
                            onGenerateAiInsights = viewModel::generateMonthlyAiInsights,
                            onSendReportEmail = { draft ->
                                when (val res = EmailDraftHelper.launchEmailDraft(context, draft)) {
                                    is EmailLaunchResult.Launched -> {
                                        scope.launch { snackbarHostState.showSnackbar("Reporte preparado en tu app de correo.") }
                                    }
                                    is EmailLaunchResult.NoEmailAppFound -> {
                                        fallbackEmailDraft = res.draft
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    val pendingFallback = fallbackEmailDraft
    if (pendingFallback != null) {
        EmailDraftFallbackDialog(
            draft = pendingFallback,
            onCopyText = { text ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Correo Taller CMYK", text))
                scope.launch { snackbarHostState.showSnackbar("Texto copiado al portapapeles.") }
            },
            onShare = { draft ->
                EmailDraftHelper.launchGenericShare(context, draft.subject, draft.body)
                fallbackEmailDraft = null
            },
            onDismiss = { fallbackEmailDraft = null }
        )
    }
}
