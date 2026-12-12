package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.configureAppCheck
import com.example.data.model.AppModule
import com.example.data.repository.BizConsultAiRepository
import com.example.data.repository.BizConsultRepository
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.components.AmbientIceBackground
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.StatusPill
import com.example.ui.screens.ActionPlanScreen
import com.example.ui.screens.AiConsultantScreen
import com.example.ui.screens.BusinessAnalyticsScreen
import com.example.ui.screens.BusinessSimulatorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocumentIntelligenceScreen
import com.example.ui.screens.FinancialManagementScreen
import com.example.ui.screens.ReportCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BizConsultTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // CRITICAL: Configure Firebase App Check FIRST before any Firebase call or Compose ViewModel
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            BizConsultRootApp()
        }
    }
}

@Composable
private fun BizConsultRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        BizConsultTheme(darkTheme = false, reducedMotion = false) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(user.uid) {
            AuthenticatedWorkspaceShell(uid = user.uid)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspaceShell(uid: String) {
    val context = LocalContext.current
    val viewModel: WorkspaceViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = context.applicationContext
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                WorkspaceViewModel(
                    repository = BizConsultRepository(db),
                    aiRepository = BizConsultAiRepository(),
                    currentUserId = uid
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentModule = AppModule.fromRoute(navBackStackEntry?.destination?.route)

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var railExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    fun navigateTo(module: AppModule) {
        navController.navigate(module.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val coreBottomTabs = listOf(
        AppModule.DASHBOARD,
        AppModule.AI_CONSULTANT,
        AppModule.DOCUMENT_INTELLIGENCE,
        AppModule.FINANCIAL_MANAGEMENT
    )

    BizConsultTheme(
        darkTheme = state.profile.darkMode,
        reducedMotion = state.profile.reducedMotion
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
                AmbientIceBackground(modifier = contentModifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1120.dp)
                            .align(Alignment.TopCenter)
                    ) {
                        state.errorMessage?.let { err ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                ErrorBannerCard(
                                    message = err,
                                    onRetry = { viewModel.clearError() }
                                )
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = AppModule.DASHBOARD.route,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(AppModule.DASHBOARD.route) {
                                DashboardScreen(state = state, viewModel = viewModel, onNavigate = ::navigateTo)
                            }
                            composable(AppModule.AI_CONSULTANT.route) {
                                AiConsultantScreen(state = state, viewModel = viewModel, onNavigate = ::navigateTo)
                            }
                            composable(AppModule.DOCUMENT_INTELLIGENCE.route) {
                                DocumentIntelligenceScreen(state = state, viewModel = viewModel)
                            }
                            composable(AppModule.BUSINESS_ANALYTICS.route) {
                                BusinessAnalyticsScreen(state = state, viewModel = viewModel)
                            }
                            composable(AppModule.FINANCIAL_MANAGEMENT.route) {
                                FinancialManagementScreen(state = state, viewModel = viewModel)
                            }
                            composable(AppModule.ACTION_PLAN.route) {
                                ActionPlanScreen(state = state, viewModel = viewModel)
                            }
                            composable(AppModule.BUSINESS_SIMULATOR.route) {
                                BusinessSimulatorScreen(state = state, viewModel = viewModel)
                            }
                            composable(AppModule.REPORT_CENTER.route) {
                                ReportCenterScreen(state = state, viewModel = viewModel)
                            }
                            composable(AppModule.SETTINGS.route) {
                                SettingsScreen(state = state, viewModel = viewModel)
                            }
                        }
                    }
                }
            }

            if (isWideScreen) {
                // Medium & Expanded Layout: Collapsible Sidebar Rail + Main Content
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            IconButton(
                                onClick = { railExpanded = !railExpanded },
                                modifier = Modifier.testTag("toggle_sidebar_rail_btn")
                            ) {
                                Icon(
                                    imageVector = if (railExpanded) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                                    contentDescription = if (railExpanded) "Perkecil Sidebar" else "Perluas Sidebar"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AppModule.entries.forEach { mod ->
                                NavigationRailItem(
                                    selected = currentModule == mod,
                                    onClick = { navigateTo(mod) },
                                    icon = { Icon(iconForModule(mod), contentDescription = mod.label) },
                                    label = if (railExpanded) {
                                        { Text(mod.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    } else null,
                                    modifier = Modifier.testTag("rail_${mod.route}")
                                )
                            }
                        }
                    }
                    Scaffold(
                        modifier = Modifier.weight(1f),
                        topBar = {
                            TopAppBar(
                                title = {
                                    Column {
                                        Text(currentModule.label, style = MaterialTheme.typography.titleLarge)
                                        Text(
                                            state.profile.companyName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                actions = {
                                    Surface(
                                        onClick = {
                                            val next = if (state.profile.activeMode == "UMKM") "FULL" else "UMKM"
                                            viewModel.updateWorkspaceSettings(activeMode = next)
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.padding(end = 10.dp).testTag("topbar_mode_toggle")
                                    ) {
                                        Text(
                                            text = if (state.profile.activeMode == "UMKM") "Mode UMKM" else "Mode Lengkap",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                )
                            )
                        },
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { innerPadding ->
                        mainContent(Modifier.padding(innerPadding))
                    }
                }
            } else {
                // Compact Smartphone Layout: Collapsible Sidebar Drawer + Compact Bottom Bar (4 core tabs + Menu)
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier.widthIn(max = 300.dp),
                            drawerContainerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 16.dp, horizontal = 12.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        "BizConsult AI",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        state.profile.companyName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(
                                            if (state.profile.activeMode == "UMKM") "Mode UMKM" else "Mode Lengkap",
                                            RatioStatus.NEUTRAL
                                        )
                                        StatusPill(state.profile.currencyCode, RatioStatus.GOOD)
                                    }
                                }
                                HorizontalDivider(Modifier.padding(vertical = 10.dp))

                                AppModule.entries.forEach { mod ->
                                    NavigationDrawerItem(
                                        selected = currentModule == mod,
                                        onClick = {
                                            navigateTo(mod)
                                            scope.launch { drawerState.close() }
                                        },
                                        icon = { Icon(iconForModule(mod), contentDescription = null) },
                                        label = { Text(mod.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.padding(vertical = 2.dp).testTag("drawer_${mod.route}")
                                    )
                                }
                            }
                        }
                    }
                ) {
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("topbar_menu_button")
                                    ) {
                                        Icon(Icons.Rounded.Menu, contentDescription = "Buka Menu Modul")
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            currentModule.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            state.profile.companyName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                actions = {
                                    Surface(
                                        onClick = {
                                            val next = if (state.profile.activeMode == "UMKM") "FULL" else "UMKM"
                                            viewModel.updateWorkspaceSettings(activeMode = next)
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.testTag("topbar_mode_toggle")
                                    ) {
                                        Text(
                                            text = if (state.profile.activeMode == "UMKM") "UMKM" else "Lengkap",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { navigateTo(AppModule.SETTINGS) },
                                        modifier = Modifier.testTag("topbar_settings_button")
                                    ) {
                                        Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan")
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                                )
                            )
                        },
                        bottomBar = {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                coreBottomTabs.forEach { mod ->
                                    NavigationBarItem(
                                        selected = currentModule == mod,
                                        onClick = { navigateTo(mod) },
                                        icon = { Icon(iconForModule(mod), contentDescription = mod.shortLabel) },
                                        label = { Text(mod.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("bottom_${mod.route}")
                                    )
                                }
                                NavigationBarItem(
                                    selected = currentModule !in coreBottomTabs,
                                    onClick = { scope.launch { drawerState.open() } },
                                    icon = { Icon(Icons.Rounded.Menu, contentDescription = "Semua Modul") },
                                    label = { Text("Modul", maxLines = 1) },
                                    modifier = Modifier.testTag("bottom_all_modules")
                                )
                            }
                        },
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { innerPadding ->
                        mainContent(Modifier.padding(innerPadding))
                    }
                }
            }
        }
    }
}

private fun iconForModule(module: AppModule): ImageVector = when (module) {
    AppModule.DASHBOARD -> Icons.Rounded.Dashboard
    AppModule.AI_CONSULTANT -> Icons.Rounded.Psychology
    AppModule.DOCUMENT_INTELLIGENCE -> Icons.Rounded.Description
    AppModule.BUSINESS_ANALYTICS -> Icons.Rounded.Analytics
    AppModule.FINANCIAL_MANAGEMENT -> Icons.Rounded.AccountBalanceWallet
    AppModule.ACTION_PLAN -> Icons.Rounded.AssignmentTurnedIn
    AppModule.BUSINESS_SIMULATOR -> Icons.Rounded.Science
    AppModule.REPORT_CENTER -> Icons.Rounded.FileDownload
    AppModule.SETTINGS -> Icons.Rounded.Settings
}
