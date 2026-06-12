package com.example.ui

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.UserDiscovery
import kotlinx.coroutines.delay

val TextMuted = Color(0xFF8E8E9F)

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
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(650, easing = CubicBezierEasing(0.39f, 1.29f, 0.35f, 0.98f))) + 
                     scaleIn(initialScale = 0.8f, animationSpec = tween(650))) togetherWith 
                    fadeOut(animationSpec = tween(200))
                }, label = "mainTransition"
            ) { targetState ->
                when (targetState) {
                    AppState.SPLASH -> SplashScreen()
                    AppState.LOCKED -> LockedScreen(onAuthenticate)
                    AppState.IDLE, AppState.LISTENING -> ListeningScreen(targetState, viewModel::startListening, viewModel::openHistory, viewModel::openSettings)
                    AppState.MATCHED -> {
                        // Background dashboard while matched
                        ListeningScreen(AppState.IDLE, {}, viewModel::openHistory, viewModel::openSettings)
                    }
                }
            }
            
            // Matched Screen Bottom Sheet Overlay
            if (state == AppState.MATCHED) {
                val match by viewModel.currentMatch.collectAsState()
                match?.let { 
                    MatchedOverlay(it, onDismiss = viewModel::resetToIdle, onSave = viewModel::saveCurrentMatch)
                }
            }
            
            // Full Screen Vault Overlays
            AnimatedVisibility(
                visible = vaultState != VaultState.CLOSED,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                if (vaultState == VaultState.HISTORY) {
                    val filteredHistory by viewModel.filteredHistory.collectAsState()
                    val query by viewModel.searchQuery.collectAsState()
                    HistoryVaultScreen(
                        history = filteredHistory, 
                        query = query, 
                        onQueryChange = viewModel::updateSearchQuery,
                        onDelete = viewModel::deleteHistory, 
                        onClose = viewModel::closeVault
                    )
                } else if (vaultState == VaultState.SETTINGS) {
                    SettingsVaultScreen(onClose = viewModel::closeVault)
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
            animationSpec = tween(1300, easing = FastOutSlowInEasing)
        ) { value, _ -> progress = value }
    }
    
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                        )
                    )
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = "Logo",
                    tint = Color.Black,
                    modifier = Modifier.size(64.dp)
                )
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Text("// AlgoRhythm", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            
            Spacer(modifier = Modifier.height(64.dp))
            
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
fun LockedScreen(onAuthenticate: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp).padding(bottom = 16.dp)
            )
            Text("Identity Vault Locked", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onAuthenticate,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Authenticate Biometrically", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ListeningScreen(state: AppState, onStartListening: () -> Unit, onOpenHistory: () -> Unit, onOpenSettings: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "pulseProgress"
    )

    val targetAmplitude = if (state == AppState.LISTENING) 0.2f else 0.04f
    val amplitude by animateFloatAsState(
        targetValue = targetAmplitude,
        animationSpec = tween(300), label = "currentScale"
    )
    
    // Smoothly calculate scale using the current amplitude and a sine wave based on pulseProgress
    val currentScale = 1f + (kotlin.math.sin(pulseProgress * 2 * Math.PI).toFloat() * amplitude)

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onOpenHistory) {
                Icon(Icons.Default.LibraryMusic, contentDescription = "Vault", tint = Color.White)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = "Security", tint = Color.White)
            }
        }
        
        Spacer(modifier = Modifier.weight(1f))
        
        Box(modifier = Modifier.fillMaxWidth().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .scale(currentScale)
                        .clip(CircleShape)
                        .background(
                            if (state == AppState.LISTENING) Brush.linearGradient(
                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                            ) else Brush.radialGradient(
                                listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), Color.Transparent)
                            )
                        )
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(enabled = state == AppState.IDLE) { onStartListening() }
                        .testTag("capture_token"),
                    contentAlignment = Alignment.Center
                ) {
                    if (state == AppState.LISTENING) {
                        FluidWaveform(isListening = true)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Listen",
                            tint = Color.Black,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(48.dp))
                Text(
                    if (state == AppState.LISTENING) "LISTENING" else "READY TO IDENTIFY",
                    color = if (state == AppState.LISTENING) MaterialTheme.colorScheme.primary else TextMuted,
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp)
                )
            }
        }
    }
}

@Composable
fun FluidWaveform(isListening: Boolean) {
    val infiniteTransition = rememberInfiniteTransition()
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "wavePhase"
    )
    val amplitude by animateFloatAsState(
        targetValue = if (isListening) 24f else 4f, 
        animationSpec = tween(500), label = "waveAmplitude"
    )

    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val width = size.width
        val height = size.height
        val centerY = height / 2

        if (width <= 0 || width.isNaN() || height <= 0 || height.isNaN()) return@Canvas

        val path = androidx.compose.ui.graphics.Path()
        path.moveTo(0f, centerY)

        for (x in 0..width.toInt() step 10) {
            val normalizedX = x / width
            val y = centerY + kotlin.math.sin(normalizedX * 2 * Math.PI.toFloat() + phase).toFloat() * amplitude
            if (x == 0) path.moveTo(x.toFloat(), y) else path.lineTo(x.toFloat(), y)
        }

        drawPath(
            path = path,
            color = Color.Black,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 4.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
        )
    }
}

@Composable
fun MatchedOverlay(match: UserDiscovery, onDismiss: () -> Unit, onSave: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    
    LaunchedEffect(Unit) {
        visible = true
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(500, easing = CubicBezierEasing(0.38f, 1.21f, 0.22f, 1.0f))),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight(0.75f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)) // Glassmorphism container
                    .padding(horizontal = 24.dp)
            ) {
                // Handle
                Box(
                    modifier = Modifier
                        .padding(top = 16.dp, bottom = 24.dp)
                        .size(32.dp, 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.2f))
                        .align(Alignment.CenterHorizontally)
                        .clickable { onDismiss() }
                )
                
                // Track Profile Element
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.Black)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(match.title, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(match.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Confidence Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF2ECC71).copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("${(match.confidence * 100).toInt()}% Match", color = Color(0xFF2ECC71), style = MaterialTheme.typography.labelSmall)
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Narrative
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF202030))
                        .padding(16.dp)
                ) {
                    Text(
                        match.narrativeFlow,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
                
                Spacer(modifier = Modifier.weight(1f))
                
                // Action Buttons
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = onDismiss, 
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Text("Dismiss", color = Color.White)
                    }
                    Button(
                        onClick = onSave, 
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Save To Vault", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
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
    onQueryChange: (String) -> Unit, 
    onDelete: (Int) -> Unit, 
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("YOUR VAULT", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
        }
        
        // Search
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Search Vault...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp)
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color(0xFFE74C3C)).padding(end = 24.dp),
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
                            .height(80.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface) // Glassmorphic base
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.Black)
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.bodyLarge, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsVaultScreen(onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("SECURITY & CACHE", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("BIOMETRIC SECURITY", color = TextMuted, style = MaterialTheme.typography.labelSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Use Android Fingerprint", color = Color.White)
                var useBiometrics by remember { mutableStateOf(true) }
                Switch(
                    checked = useBiometrics, 
                    onCheckedChange = { useBiometrics = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary, checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text("LOCAL ENGINE STORAGE", color = TextMuted, style = MaterialTheme.typography.labelSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)
            ) {
                Text("Model Footprint: 90.4 MB", color = Color.White)
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { /* Clear Cache */ }, 
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE74C3C))
                ) {
                    Text("Clear Cached Weights", color = Color(0xFFE74C3C))
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text("NETWORK SYNCHRONIZATION", color = TextMuted, style = MaterialTheme.typography.labelSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)
            ) {
                Text("Status: Synced locally with SQLite/Room", color = Color.White)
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
                vibrator.vibrate(longArrayOf(0, 40), -1)
            }
        }
    } catch (e: Exception) {
        // Ignored
    }
}
