package com.example.ui

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.biometric.BiometricAuthManager
import com.example.biometric.UserSessionProfile
import com.example.download.DownloadState
import com.example.model.UserDiscovery
import com.example.telegram.SyncState
import com.example.data.ConfigVault
import kotlinx.coroutines.delay

val CyanAccent = Color(0xFF00F0FF) // Bold Electric Cyan Accent
val SlateDark = Color(0xFF0B111E)  // Dark Obsidian Background Slate
val CardDark = Color(0xFF131D30)   // High-contrast Card Surface
val TextMuted = Color(0xFF8E9EB1)  // Light Grey Muted Text

@Composable
fun AlgoApp(viewModel: AlgoViewModel, onAuthenticate: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val vaultState by viewModel.vaultState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state) {
        if (state == AppState.MATCHED) {
            triggerHapticFeedback(context)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(modifier = Modifier
            .fillMaxSize()
            .padding(padding)) {
            
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(550, easing = CubicBezierEasing(0.39f, 1.25f, 0.35f, 0.98f))) + 
                     scaleIn(initialScale = 0.85f, animationSpec = tween(550))) togetherWith 
                    fadeOut(animationSpec = tween(250))
                }, label = "screenTransition"
            ) { targetState ->
                when (targetState) {
                    AppState.SPLASH -> SplashScreen()
                    AppState.LOCKED -> LockedScreen(onAuthenticate)
                    AppState.IDLE, AppState.LISTENING -> {
                        val activeProfile by viewModel.activeProfile.collectAsState()
                        ListeningScreen(
                            state = targetState,
                            profile = activeProfile,
                            onStartListening = { viewModel.startListening(context) },
                            onOpenHistory = viewModel::openHistory,
                            onOpenSettings = viewModel::openSettings,
                            onOpenTelegram = viewModel::openTelegram
                        )
                    }
                    AppState.MATCHED -> {
                        // Keep backgrounds fluid underneath details overlays
                        val activeProfile by viewModel.activeProfile.collectAsState()
                        ListeningScreen(
                            state = AppState.IDLE,
                            profile = activeProfile,
                            onStartListening = {},
                            onOpenHistory = {},
                            onOpenSettings = {},
                            onOpenTelegram = {}
                        )
                    }
                }
            }

            // Results Details Overlapping Sheet Visuals
            if (state == AppState.MATCHED) {
                val match by viewModel.currentMatch.collectAsState()
                val recommendations by viewModel.recommendations.collectAsState()
                val downloadVal by viewModel.downloadState.collectAsState()
                val playingId by viewModel.playingTrackId.collectAsState()

                match?.let {
                    MatchedOverlay(
                        match = it,
                        recommendations = recommendations,
                        downloadState = downloadVal,
                        playingTrackId = playingId,
                        onDismiss = viewModel::resetToIdle,
                        onSave = viewModel::saveCurrentMatch,
                        onDownload = viewModel::startDownload,
                        onPlayPreview = viewModel::playTrackPreview,
                        onStopPreview = viewModel::stopPlayback
                    )
                }
            }

            // Slide In Vault Overlays
            AnimatedVisibility(
                visible = vaultState != VaultState.CLOSED,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                when (vaultState) {
                    VaultState.HISTORY -> {
                        val filteredHistory by viewModel.filteredHistory.collectAsState()
                        val query by viewModel.searchQuery.collectAsState()
                        val playingId by viewModel.playingTrackId.collectAsState()
                        val downloadVal by viewModel.downloadState.collectAsState()

                        HistoryVaultScreen(
                            history = filteredHistory,
                            query = query,
                            playingTrackId = playingId,
                            downloadState = downloadVal,
                            onQueryChange = viewModel::updateSearchQuery,
                            onDelete = viewModel::deleteHistory,
                            onPlayTrack = viewModel::playTrackPreview,
                            onStopTrack = viewModel::stopPlayback,
                            onDownloadTrack = viewModel::startDownload,
                            onClose = viewModel::closeVault
                        )
                    }
                    VaultState.SETTINGS -> {
                        val activeProfile by viewModel.activeProfile.collectAsState()
                        SettingsVaultScreen(
                            activeProfile = activeProfile,
                            onSwitchProfile = { profileId -> viewModel.switchProfile(profileId, context) },
                            onClose = viewModel::closeVault
                        )
                    }
                    VaultState.TELEGRAM -> {
                        val syncState by viewModel.telegramSyncState.collectAsState()
                        TelegramSyncScreen(
                            syncState = syncState,
                            onRequestLogin = viewModel::requestTelegramPhoneLogin,
                            onSubmitOtp = viewModel::submitTelegramOtp,
                            onBackup = { viewModel.performTelegramBackup(context) },
                            onClose = viewModel::closeVault
                        )
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
fun SplashScreen() {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(1200, easing = FastOutSlowInEasing)
        ) { valVal, _ -> progress = valVal }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(CyanAccent.copy(alpha = 0.3f), Color.Transparent)))
                    .border(BorderStroke(2.dp, CyanAccent), CircleShape)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = "Sonic Identity Core Logo",
                    tint = CyanAccent,
                    modifier = Modifier.size(56.dp)
                )
            }
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = "ALGORHYTHM PRO",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp,
                    color = Color.White
                )
            )
            Text(
                text = "Intelligence Audio Signature Core v2.0",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.sp,
                    color = TextMuted
                ),
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(48.dp))
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(CyanAccent)
                )
            }
        }
    }
}

@Composable
fun LockedScreen(onAuthenticate: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        // Automatically request login workflow on mount
        onAuthenticate()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Cryptographic Lock Indicator",
                tint = CyanAccent,
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Identity Vault Locked",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Text(
                text = "Confirm biometric credential credentials to load user cache containers.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAuthenticate,
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("biometric_verification_btn")
            ) {
                Text("Scan Biometrics", color = Color.Black, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun ListeningScreen(
    state: AppState,
    profile: UserSessionProfile,
    onStartListening: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTelegram: () -> Unit
) {
    val animatedScale by animateFloatAsState(
        targetValue = if (state == AppState.LISTENING) 1.22f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "buttonPulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark)
    ) {
        // App Top Actions Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Profile indicator icon
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(android.graphics.Color.parseColor(profile.colorHex)))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = profile.name.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                color = Color.White,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onOpenHistory) {
                Icon(Icons.Default.LibraryMusic, contentDescription = "Open Historical Vault", tint = Color.White)
            }
            IconButton(onClick = onOpenTelegram) {
                Icon(Icons.Default.CloudSync, contentDescription = "Telegram Backup Service", tint = Color.White)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Active System Preferences", tint = Color.White)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Center visual microphone ring
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 140.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .scale(animatedScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    CyanAccent.copy(alpha = if (state == AppState.LISTENING) 0.35f else 0.12f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(
                            BorderStroke(
                                if (state == AppState.LISTENING) 3.dp else 1.5.dp,
                                if (state == AppState.LISTENING) CyanAccent else Color.White.copy(alpha = 0.3f)
                            ),
                            CircleShape
                        )
                        .clickable(enabled = state == AppState.IDLE) { onStartListening() }
                        .testTag("capture_token"),
                    contentAlignment = Alignment.Center
                ) {
                    if (state == AppState.LISTENING) {
                        FluidWaveform(true)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Trigger Audio Signature Recapture Loop",
                            tint = CyanAccent,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(36.dp))
                Text(
                    text = if (state == AppState.LISTENING) "ANALYZING ACOUSTIC SIGNATURE" else "TAP CORE TO ENGAGE SCANNER",
                    color = if (state == AppState.LISTENING) CyanAccent else TextMuted,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                )
            }
        }
    }
}

@Composable
fun FluidWaveform(isListening: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "visualPhase"
    )

    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val width = size.width
        val height = size.height
        val centerY = height / 2

        if (width <= 0 || height <= 0) return@Canvas

        val path = androidx.compose.ui.graphics.Path()
        path.moveTo(0f, centerY)

        for (x in 0..width.toInt() step 8) {
            val normalizedX = x / width
            // Generate combined harmonic acoustic modeling sine wave
            val y = centerY + kotlin.math.sin(normalizedX * 3.5 * Math.PI.toFloat() + phase).toFloat() * 18f + 
                    kotlin.math.sin(normalizedX * 1.5 * Math.PI.toFloat() - phase * 0.5f).toFloat() * 8f
            path.lineTo(x.toFloat(), y)
        }

        drawPath(
            path = path,
            color = CyanAccent,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 3.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        )
    }
}

@Composable
fun MatchedOverlay(
    match: UserDiscovery,
    recommendations: List<UserDiscovery>,
    downloadState: DownloadState,
    playingTrackId: String?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDownload: (UserDiscovery) -> Unit,
    onPlayPreview: (UserDiscovery) -> Unit,
    onStopPreview: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight(0.88f)
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(CardDark)
                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .padding(24.dp)
        ) {
            // Drag Header handle
            Box(
                modifier = Modifier
                    .size(40.dp, 5.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(Color.White.copy(alpha = 0.2f))
                    .align(Alignment.CenterHorizontally)
                    .clickable { onDismiss() }
            )
            Spacer(modifier = Modifier.height(18.dp))

            // Music ID info block
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(CyanAccent, Color(0xFF9000FF)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.Black, modifier = Modifier.size(32.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = match.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                    Text(
                        text = match.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = CyanAccent,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                // Audio Playback Preview State Toggle Button
                val isPlaying = playingTrackId == match.trackId
                IconButton(
                    onClick = {
                        if (isPlaying) onStopPreview() else onPlayPreview(match)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) CyanAccent else Color.White.copy(alpha = 0.1f))
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Acoustic Stream Playback Trigger",
                        tint = if (isPlaying) Color.Black else Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Sub info: Genre & Match % confidence rating badge
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(match.genre, color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2ECC71).copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("${(match.confidence * 100).toInt()}% Match", color = Color(0xFF2ECC71), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Gemini Narrative Flow Text
            Text("NARRATIVE FLOW ANALYSIS", color = TextMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = match.narrativeFlow,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Download container
            when (downloadState) {
                is DownloadState.Progress -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("DOWNLOADING PRESET DATA", color = CyanAccent, style = MaterialTheme.typography.labelSmall)
                            Text("${downloadState.percentage}%", color = CyanAccent, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { downloadState.percentage / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = CyanAccent,
                            trackColor = Color.White.copy(alpha = 0.1f)
                        )
                    }
                }
                is DownloadState.Success -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2ECC71), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("SAVED OFFLINE: ${downloadState.file.name}", color = Color(0xFF2ECC71), style = MaterialTheme.typography.bodySmall)
                    }
                }
                is DownloadState.Failure -> {
                    Text("Capture failed: ${downloadState.error}", color = Color(0xFFE74C3C), style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    Button(
                        onClick = { onDownload(match) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, CyanAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(40.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Download Stream Audio Session Offline", color = CyanAccent)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // TFLite similarity recommendations carousel block
            Text("HYBRID SIMILAR RECOMENDATIONS", color = TextMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(recommendations) { rec ->
                    Column(
                        modifier = Modifier
                            .width(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.04f))
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(rec.title, maxLines = 1, fontWeight = FontWeight.Bold, color = Color.White, style = MaterialTheme.typography.bodySmall)
                        Text(rec.artist, maxLines = 1, color = CyanAccent, style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${(rec.confidence * 100).toInt()}% match", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = onDismiss,
                     modifier = Modifier
                         .weight(1f)
                         .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Text("Dismiss", color = Color.White)
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
                ) {
                    Text("Save to Vault", color = Color.Black, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryVaultScreen(
    history: List<UserDiscovery>,
    query: String,
    playingTrackId: String?,
    downloadState: DownloadState,
    onQueryChange: (String) -> Unit,
    onDelete: (Int) -> Unit,
    onPlayTrack: (UserDiscovery) -> Unit,
    onStopTrack: () -> Unit,
    onDownloadTrack: (UserDiscovery) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark)
    ) {
        // Simple top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "HISTORICAL IDENTITIES",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            )
        }

        // Search Inputs
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Filter Vault Catalog...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardDark,
                unfocusedContainerColor = CardDark,
                focusedBorderColor = CyanAccent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = TextMuted, modifier = Modifier.size(64.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("No records resolved.", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Scan music audio clips on the home dashboard to register matches securely in SQLite tables.", color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(history, key = { it.id }) { track ->
                    SwipeToDismissBox(
                        state = rememberSwipeToDismissBoxState(
                            confirmValueChange = {
                                if (it == SwipeToDismissBoxValue.EndToStart) {
                                    onDelete(track.id)
                                    true
                                } else false
                            }
                        ),
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFE74C3C))
                                    .padding(end = 24.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.White)
                            }
                        },
                        enableDismissFromStartToEnd = false
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardDark)
                                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.04f)), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brush.linearGradient(listOf(CyanAccent, Color(0xFF9000FF)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.Black)
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                Text(track.artist, color = CyanAccent, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            }

                            // Dynamic playing controls inside history lists
                            val isPlaying = playingTrackId == track.trackId
                            IconButton(onClick = {
                                if (isPlaying) onStopTrack() else onPlayTrack(track)
                            }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isPlaying) CyanAccent else Color.White
                                )
                            }
                            IconButton(onClick = { onDownloadTrack(track) }) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsVaultScreen(
    activeProfile: UserSessionProfile,
    onSwitchProfile: (Int) -> Unit,
    onClose: () -> Unit
) {
    var isVaultExpanded by remember { mutableStateOf(false) }
    var geminiKey by remember { mutableStateOf(ConfigVault.getGeminiApiKey()) }
    var botToken by remember { mutableStateOf(ConfigVault.getTelegramBotToken()) }
    var chatId by remember { mutableStateOf(ConfigVault.getTelegramChatId()) }
    var apiId by remember { mutableStateOf(ConfigVault.getTelegramApiId()) }
    var apiHash by remember { mutableStateOf(ConfigVault.getTelegramApiHash()) }

    var showGeminiKey by remember { mutableStateOf(false) }
    var showBotToken by remember { mutableStateOf(false) }
    var showApiHash by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "SYSTEM SETTINGS",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Multi-Profile Active Container Switcher
            Text("SWITCH SESSION PROFILE", color = TextMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))

            BiometricAuthManager.sessionProfiles.forEach { profile ->
                val isActive = profile.id == activeProfile.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isActive) Color.White.copy(alpha = 0.08f) else CardDark)
                        .border(
                            BorderStroke(
                                1.dp,
                                if (isActive) CyanAccent else Color.Transparent
                            ),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onSwitchProfile(profile.id) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(profile.colorHex)))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(profile.description, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    if (isActive) {
                        Icon(Icons.Default.Check, contentDescription = "Active Profile", tint = CyanAccent)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("ENGINE CACHE", color = TextMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardDark)
                    .padding(14.dp)
            ) {
                Text("Preloaded Weights: OpenL3 & LightFM TFLite (90.4MB)", color = Color.White)
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { /* Simulated clean cache step */ },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, Color(0xFFE74C3C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Invalidate Local Models weights Cache", color = Color(0xFFE74C3C))
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Expandable Credentials Vault Section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isVaultExpanded = !isVaultExpanded }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isVaultExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = CyanAccent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "API CREDENTIALS VAULT",
                    color = CyanAccent,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))

            AnimatedVisibility(visible = isVaultExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardDark)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Manage your API keys and sync credentials locally. Enter them below to override system defaults.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        label = { Text("Gemini API Key", color = TextMuted) },
                        visualTransformation = if (showGeminiKey) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                Icon(
                                    imageVector = if (showGeminiKey) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle key display",
                                    tint = CyanAccent
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateDark,
                            unfocusedContainerColor = SlateDark,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("gemini_key_input")
                    )

                    OutlinedTextField(
                        value = botToken,
                        onValueChange = { botToken = it },
                        label = { Text("Telegram Bot Token", color = TextMuted) },
                        visualTransformation = if (showBotToken) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showBotToken = !showBotToken }) {
                                Icon(
                                    imageVector = if (showBotToken) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle token display",
                                    tint = CyanAccent
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateDark,
                            unfocusedContainerColor = SlateDark,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("telegram_bot_token_input")
                    )

                    OutlinedTextField(
                        value = chatId,
                        onValueChange = { chatId = it },
                        label = { Text("Telegram Chat ID", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateDark,
                            unfocusedContainerColor = SlateDark,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("telegram_chat_id_input")
                    )

                    OutlinedTextField(
                        value = apiId,
                        onValueChange = { apiId = it },
                        label = { Text("Telegram API ID", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateDark,
                            unfocusedContainerColor = SlateDark,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("telegram_api_id_input")
                    )

                    OutlinedTextField(
                        value = apiHash,
                        onValueChange = { apiHash = it },
                        label = { Text("Telegram API Hash", color = TextMuted) },
                        visualTransformation = if (showApiHash) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiHash = !showApiHash }) {
                                Icon(
                                    imageVector = if (showApiHash) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle API hash display",
                                    tint = CyanAccent
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateDark,
                            unfocusedContainerColor = SlateDark,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("telegram_api_hash_input")
                    )

                    Button(
                        onClick = {
                            ConfigVault.saveCredentials(
                                geminiKey = geminiKey,
                                botToken = botToken,
                                chatId = chatId,
                                apiId = apiId,
                                apiHash = apiHash
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                    ) {
                        Text("Save Credentials to Vault", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun TelegramSyncScreen(
    syncState: SyncState,
    onRequestLogin: (String) -> Unit,
    onSubmitOtp: (String) -> Unit,
    onBackup: () -> Unit,
    onClose: () -> Unit
) {
    var phoneNumber by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "TELEGRAM SYNC GATEWAY",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text("TELEGRAM STATE CLOUD SYNC", color = TextMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))

            when (syncState) {
                is SyncState.Unconnected, SyncState.RequiringNumber -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardDark)
                            .padding(16.dp)
                    ) {
                        Text("Connect your standard Telegram mobile credentials to enable background database uploads to your private storage group.", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it },
                            placeholder = { Text("Phone index (e.g. +14155552671)", color = TextMuted) },
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { if (phoneNumber.isNotBlank()) onRequestLogin(phoneNumber) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Request Gateway OTP Code", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                is SyncState.RequiringOtp, is SyncState.Verifying -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardDark)
                            .padding(16.dp)
                    ) {
                        Text("OTP Code verification. Check your active Telegram client and enter the 5-digit security access code.", color = Color.White)
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it },
                            placeholder = { Text("Enter OTP Code", color = TextMuted) },
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { if (otpCode.isNotBlank()) onSubmitOtp(otpCode) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                            enabled = syncState !is SyncState.Verifying,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (syncState is SyncState.Verifying) "Verifying Securites..." else "Confirm OTP Connection", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                is SyncState.Connected, is SyncState.Syncing -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardDark)
                            .padding(16.dp)
                    ) {
                        Text("CONNECTION STATUS: SYNC ACTIVE", color = Color(0xFF2ECC71), fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Your profile is synchronized with EasyTDLib private cloud tunnels. You can backup SQLite table states seamlessly below.", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        
                        Spacer(modifier = Modifier.height(14.dp))

                        if (syncState is SyncState.Syncing) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Compressing and transmitting tables...", color = CyanAccent, style = MaterialTheme.typography.labelSmall)
                                    Text("${syncState.progress}%", color = CyanAccent, style = MaterialTheme.typography.labelSmall)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { syncState.progress / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CyanAccent
                                )
                            }
                        } else {
                            Button(
                                onClick = onBackup,
                                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null, tint = Color.Black)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Zip Database & Backup to Telegram", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(20.dp))
                    
                    // Display Visual simulated TDLib registration QR Code block
                    Text("PAIR NEW TELEGRAM CLIENT (QR CODE)", color = TextMuted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardDark)
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(64.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Scan details to link TDLib Desktop", color = Color.White, style = MaterialTheme.typography.bodySmall)
                            Text("Click to regenerate session tokens", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

fun triggerHapticFeedback(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            val vibrator = vibratorManager.defaultVibrator
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 45), -1)
            }
        }
    } catch (e: Exception) {
        // Ignored gracefully on older SDKs
    }
}
