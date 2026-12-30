package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.ClinicalDisclaimerDialog
import com.example.ui.components.RadLensLogoMark
import com.example.ui.screens.AnalyzeHomeScreen
import com.example.ui.screens.CaseLibraryScreen
import com.example.ui.screens.ConsultChatScreen
import com.example.ui.screens.StudyViewerScreen

const val ROUTE_ANALYZE = "analyze"
const val ROUTE_LIBRARY = "library"
const val ROUTE_CONSULT = "consult"
const val ROUTE_VIEWER = "viewer"

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopDestinations = listOf(
    TopDestination(
        route = ROUTE_ANALYZE,
        labelRes = R.string.nav_analyze,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    TopDestination(
        route = ROUTE_LIBRARY,
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Rounded.Folder,
        unselectedIcon = Icons.Outlined.FolderOpen
    ),
    TopDestination(
        route = ROUTE_CONSULT,
        labelRes = R.string.nav_consult,
        selectedIcon = Icons.Rounded.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadLensApp(viewModel: RadLensViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_ANALYZE
    val isViewerRoute = currentRoute == ROUTE_VIEWER

    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val selectedModality by viewModel.selectedModality.collectAsStateWithLifecycle()
    val clinicalContext by viewModel.clinicalContext.collectAsStateWithLifecycle()
    val pendingBitmap by viewModel.pendingBitmap.collectAsStateWithLifecycle()
    val pendingLabel by viewModel.pendingLabel.collectAsStateWithLifecycle()
    val viewerImagePath by viewModel.viewerImagePath.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val savedCases by viewModel.savedCases.collectAsStateWithLifecycle()
    val studyQaMessages by viewModel.studyQaMessages.collectAsStateWithLifecycle()
    val studyQaBusy by viewModel.studyQaBusy.collectAsStateWithLifecycle()
    val studyQaError by viewModel.studyQaError.collectAsStateWithLifecycle()
    val consultMessages by viewModel.consultMessages.collectAsStateWithLifecycle()
    val consultBusy by viewModel.consultBusy.collectAsStateWithLifecycle()
    val consultError by viewModel.consultError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showDisclaimerDialog by remember { mutableStateOf(false) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    // Camera capture launcher
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUri
        if (success && uri != null) {
            viewModel.onImageSelected(uri)
        }
    }

    var cameraDeniedTrigger by remember { mutableStateOf(0) }
    LaunchedEffect(cameraDeniedTrigger) {
        if (cameraDeniedTrigger > 0) {
            snackbarHostState.showSnackbar(context.getString(R.string.camera_permission_denied))
        }
    }

    val cameraPermLauncherSafe = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = viewModel.createCameraCaptureUri()
            pendingCaptureUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraDeniedTrigger++
        }
    }

    // Keep unused reference avoided — launch using safe launcher
    val launchCamera: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            val uri = viewModel.createCameraCaptureUri()
            pendingCaptureUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermLauncherSafe.launch(Manifest.permission.CAMERA)
        }
    }

    val launchPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val navigateToTop: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(ROUTE_ANALYZE) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (!isViewerRoute) {
                    TopAppBar(
                        title = { RadLensLogoMark() },
                        actions = {
                            IconButton(
                                onClick = { showDisclaimerDialog = true },
                                modifier = Modifier.testTag("top_disclaimer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = stringResource(R.string.info_cd),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleTheme() },
                                modifier = Modifier.testTag("top_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = stringResource(R.string.toggle_theme_cd)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (!isViewerRoute && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTop(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_${dest.route}")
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
                if (!isViewerRoute && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTop(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_ANALYZE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_ANALYZE) {
                        AnalyzeHomeScreen(
                            selectedModality = selectedModality,
                            clinicalContext = clinicalContext,
                            pendingBitmap = pendingBitmap,
                            pendingLabel = pendingLabel,
                            recentCases = savedCases,
                            onSelectModality = viewModel::selectModality,
                            onUpdateContext = viewModel::updateClinicalContext,
                            onImportScan = launchPicker,
                            onCaptureScan = launchCamera,
                            onClearPending = viewModel::clearPendingImage,
                            onRunAnalysis = {
                                viewModel.runAnalysisForPending {
                                    navController.navigate(ROUTE_VIEWER)
                                }
                            },
                            onSelectSample = { sample ->
                                viewModel.analyzeSampleStudy(sample) {
                                    navController.navigate(ROUTE_VIEWER)
                                }
                            },
                            onOpenCase = { item ->
                                viewModel.openSavedCase(item.id) {
                                    navController.navigate(ROUTE_VIEWER)
                                }
                            },
                            onViewAllCases = { navigateToTop(ROUTE_LIBRARY) },
                            onShowDisclaimer = { showDisclaimerDialog = true }
                        )
                    }

                    composable(ROUTE_LIBRARY) {
                        CaseLibraryScreen(
                            cases = savedCases,
                            onOpenCase = { item ->
                                viewModel.openSavedCase(item.id) {
                                    navController.navigate(ROUTE_VIEWER)
                                }
                            },
                            onDeleteCase = { item -> viewModel.deleteCase(item) },
                            onGoToAnalyze = { navigateToTop(ROUTE_ANALYZE) }
                        )
                    }

                    composable(ROUTE_CONSULT) {
                        ConsultChatScreen(
                            messages = consultMessages,
                            isBusy = consultBusy,
                            errorText = consultError,
                            onSendQuestion = viewModel::sendConsultQuestion,
                            onResetChat = viewModel::clearConsultChat
                        )
                    }

                    composable(ROUTE_VIEWER) {
                        StudyViewerScreen(
                            imagePath = viewerImagePath,
                            analysisState = analysisState,
                            qaMessages = studyQaMessages,
                            qaBusy = studyQaBusy,
                            qaError = studyQaError,
                            onBack = { navController.popBackStack() },
                            onRetry = viewModel::retryLastAnalysis,
                            onReanalyze = viewModel::reanalyzeActiveCase,
                            onShare = { item ->
                                val shareText = viewModel.buildFormattedShareReport(item)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "RadLens Report: ${item.title}")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(
                                    Intent.createChooser(sendIntent, context.getString(R.string.action_share_report))
                                )
                            },
                            onDelete = { item ->
                                viewModel.deleteCase(item) {
                                    navController.popBackStack()
                                }
                            },
                            onAskQuestion = viewModel::askAboutActiveStudy,
                            onShowDisclaimer = { showDisclaimerDialog = true }
                        )
                    }
                }
            }
        }
    }

    if (showDisclaimerDialog) {
        ClinicalDisclaimerDialog(onDismiss = { showDisclaimerDialog = false })
    }
}
