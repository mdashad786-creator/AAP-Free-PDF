package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Paint
import android.graphics.Typeface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserEntity
import com.example.i18n.LocalAppStrings
import com.example.security.AccessToken
import com.example.viewmodel.ReaderState

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurePdfViewerScreen(
    readerState: ReaderState,
    user: UserEntity,
    token: AccessToken,
    tokenRemainingSeconds: Long,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onRefreshToken: () -> Unit,
    onClose: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    BackHandler(onBack = onClose)

    // Strictly enforce FLAG_SECURE while viewing any encrypted PDF document
    DisposableEffect(context) {
        val activity = context.findActivity()
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var scale by remember(readerState.currentPage) { mutableFloatStateOf(1f) }
    var offset by remember(readerState.currentPage) { mutableStateOf(Offset.Zero) }

    val watermarkPrimary = remember(user.id, user.fullName, token.tokenId) {
        "${user.fullName} • ID:${user.id.take(8).uppercase()} • ${token.shortCode}"
    }
    val watermarkSecondary = remember(user.email) {
        "${user.email} • READ ONLY"
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0F172A),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("pdf_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.closeReader
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = readerState.note?.title ?: strings.appTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.readerNoDownloadNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF93C5FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    Surface(
                        color = Color(0xFF1E3A8A),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${tokenRemainingSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = Color(0xFF0F172A),
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onPrevPage,
                        enabled = readerState.currentPage > 0 && !readerState.isLoadingPage,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pdf_prev_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                            contentDescription = strings.prevPage
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${strings.pageLabel} ${readerState.currentPage + 1} ${strings.ofLabel} ${readerState.totalPages.coerceAtLeast(1)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("pdf_page_indicator")
                            )
                        }
                        if (scale > 1.05f) {
                            IconButton(
                                onClick = {
                                    scale = 1f
                                    offset = Offset.Zero
                                },
                                modifier = Modifier.testTag("pdf_reset_zoom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CenterFocusStrong,
                                    contentDescription = strings.resetZoom,
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onNextPage,
                        enabled = readerState.currentPage < readerState.totalPages - 1 &&
                            !readerState.isLoadingPage,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pdf_next_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                            contentDescription = strings.nextPage
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1E293B))
                .padding(innerPadding)
                .clipToBounds()
                .pointerInput(readerState.currentPage) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                        scale = nextScale
                        offset = if (nextScale <= 1.01f) {
                            Offset.Zero
                        } else {
                            Offset(
                                x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                y = (offset.y + pan.y).coerceIn(-900f, 900f)
                            )
                        }
                    }
                }
                .pointerInput(readerState.currentPage) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2f
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                readerState.tokenExpired -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = strings.tokenExpiredDialogTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
                }

                readerState.errorMessage != null -> {
                    Text(
                        text = readerState.errorMessage,
                        color = Color(0xFFFCA5A5),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp)
                    )
                }

                readerState.pageBitmap != null -> {
                    val imageBitmap = remember(readerState.pageBitmap) {
                        readerState.pageBitmap.asImageBitmap()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "${strings.pageLabel} ${readerState.currentPage + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                        )
                    }
                }
            }

            // Dynamic Diagonal Watermark Overlay across entire PDF viewport
            if (!readerState.tokenExpired && readerState.pageBitmap != null) {
                WatermarkOverlay(
                    primaryLine = watermarkPrimary,
                    secondaryLine = watermarkSecondary,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Security Status Pill at top-right of canvas
            Surface(
                color = Color(0xBB0F172A),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = strings.readerProtectedBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            if (readerState.isLoadingPage) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
            }
        }
    }

    if (readerState.tokenExpired) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text(strings.tokenExpiredDialogTitle) },
            text = { Text(strings.tokenExpiredDialogBody) },
            confirmButton = {
                Button(
                    onClick = onRefreshToken,
                    modifier = Modifier.testTag("reader_refresh_token_button")
                ) {
                    Text(strings.refreshTokenBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = onClose) {
                    Text(strings.closeReader)
                }
            }
        )
    }
}

@Composable
private fun WatermarkOverlay(
    primaryLine: String,
    secondaryLine: String,
    modifier: Modifier = Modifier
) {
    val primaryPaint = remember {
        Paint().apply {
            color = android.graphics.Color.argb(44, 30, 58, 138)
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
    }
    val secondaryPaint = remember {
        Paint().apply {
            color = android.graphics.Color.argb(36, 15, 23, 42)
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
    }

    Canvas(modifier = modifier) {
        val nativeCanvas = drawContext.canvas.nativeCanvas
        nativeCanvas.save()
        nativeCanvas.rotate(-30f, size.width / 2f, size.height / 2f)

        val stepX = 520f
        val stepY = 250f
        var y = -size.height
        var row = 0
        while (y < size.height * 2f) {
            var x = -size.width + if (row % 2 == 1) 240f else 0f
            while (x < size.width * 2f) {
                nativeCanvas.drawText(primaryLine, x, y, primaryPaint)
                nativeCanvas.drawText(secondaryLine, x + 20f, y + 32f, secondaryPaint)
                x += stepX
            }
            y += stepY
            row++
        }
        nativeCanvas.restore()
    }
}
