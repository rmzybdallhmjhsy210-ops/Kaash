package com.tikcachekeeper.ui

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tikcachekeeper.ui.components.AccessibilityTrackerCard
import com.tikcachekeeper.ui.components.SettingsBottomSheet
import com.tikcachekeeper.ui.components.SetupGuideSheet
import com.tikcachekeeper.ui.components.UnifiedAccessAndScanCard
import com.tikcachekeeper.ui.components.VideoCard
import com.tikcachekeeper.ui.components.VideoPlayerDialog
import com.tikcachekeeper.ui.viewmodel.MainViewModel
import com.tikcachekeeper.ui.viewmodel.UiEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val unwatched by viewModel.unwatchedVideos.collectAsStateWithLifecycle()
    val watchedToday by viewModel.watchedTodayVideos.collectAsStateWithLifecycle()
    val unwatchedCount by viewModel.unwatchedCount.collectAsStateWithLifecycle()
    val watchedCount by viewModel.watchedTodayCount.collectAsStateWithLifecycle()
    val skippedCount by viewModel.skippedCount.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsStateWithLifecycle()
    val hasMediaPermission by viewModel.hasMediaPermission.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val lastScanReport by viewModel.lastScanReport.collectAsStateWithLifecycle()
    val activeVideo by viewModel.activeVideo.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMediaPermissionResult(granted)
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        viewModel.onSafFolderSelected(treeUri)
    }

    fun launchCacheFolderPicker() {
        val initialUri = runCatching {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Android/data/com.zhiliaoapp.musically/cache"
            )
        }.getOrNull()
        safFolderLauncher.launch(initialUri)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.text)
                }
                is UiEvent.ShowUndoDelete -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "تم حذف الفيديو من الخزنة",
                        actionLabel = "تراجع",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDelete(event.stagedVideo)
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "TikCacheKeeper",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "الإعدادات والحذف التلقائي"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnifiedAccessAndScanCard(
                    shizukuStatus = shizukuStatus,
                    hasMediaPermission = hasMediaPermission,
                    hasSafFolder = !settings.safTreeUri.isNullOrBlank(),
                    isScanning = isScanning,
                    lastReport = lastScanReport,
                    onScanNow = { viewModel.scanCacheNow(silentIfEmpty = false) },
                    onRequestMediaPermission = {
                        mediaPermissionLauncher.launch(viewModel.requiredMediaPermission())
                    },
                    onPickCacheFolder = ::launchCacheFolderPicker,
                    onRequestShizukuPermission = viewModel::requestShizukuPermission,
                    onOpenShizuku = viewModel::openShizukuApp,
                    onOpenGuide = { showGuide = true }
                )

                AccessibilityTrackerCard(
                    enabled = accessibilityEnabled,
                    watchThresholdSeconds = settings.watchThresholdSeconds,
                    onOpenSettings = viewModel::openAccessibilitySettings
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("فيديوهات لم تشاهدها ($unwatchedCount)") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("فيديوهات شاهدتها اليوم ($watchedCount)") }
                )
            }

            val currentList = if (selectedTab == 0) unwatched else watchedToday

            if (currentList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (selectedTab == 0) {
                                "لا توجد فيديوهات غير مشاهدة حالياً"
                            } else {
                                "لم يتم تسجيل فيديوهات مشاهدة اليوم بعد"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "تصفح تيك توك قليلاً ثم اضغط «فحص كاش تيك توك الآن». إذا لم يظهر شيء، اضغط «دليل مبسط» بالأعلى.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(currentList, key = { it.id }) { video ->
                        VideoCard(
                            video = video,
                            onPlay = { viewModel.playVideo(video) },
                            onSavePermanent = { viewModel.savePermanently(video) },
                            onDelete = { viewModel.deleteWithUndo(video) },
                            onMoveTab = { viewModel.toggleWatchStatus(video) }
                        )
                    }
                }
            }
        }
    }

    activeVideo?.let { playing ->
        VideoPlayerDialog(
            video = playing,
            onDismiss = viewModel::closePlayer,
            onSavePermanent = { viewModel.savePermanently(playing) }
        )
    }

    if (showGuide) {
        SetupGuideSheet(
            onPickCacheFolder = ::launchCacheFolderPicker,
            onOpenShizuku = viewModel::openShizukuApp,
            onDismiss = { showGuide = false }
        )
    }

    if (showSettings) {
        SettingsBottomSheet(
            settings = settings,
            skippedCount = skippedCount,
            onSelectRetentionDays = viewModel::updateRetentionDays,
            onSelectWatchThreshold = viewModel::updateWatchThresholdSeconds,
            onRunCleanupNow = viewModel::runManualCleanupNow,
            onDismiss = { showSettings = false }
        )
    }
}
