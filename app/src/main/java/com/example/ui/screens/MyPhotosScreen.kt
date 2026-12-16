package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.NormalizedFaceBox
import com.example.model.ScanMatchResult
import com.example.model.UiState
import com.example.ui.components.AuroraGlowBackdrop
import com.example.ui.components.AuroraMood
import com.example.ui.components.LuminaPhotoImage
import com.example.ui.theme.LuminaLavenderText
import com.example.ui.theme.LuminaVioletAccent
import com.example.util.ImageStorageUtils
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun MyPhotosScreen(
    matchesState: UiState<List<ScanMatchResult>>,
    onToggleFavorite: (ScanMatchResult) -> Unit,
    onOpenFaceScan: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedEventFilter by remember { mutableStateOf("All") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var sortByConfidence by remember { mutableStateOf(true) }
    var minConfidence by remember { mutableFloatStateOf(50f) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var previewMatch by remember { mutableStateOf<ScanMatchResult?>(null) }

    val allMatches = (matchesState as? UiState.Success)?.data.orEmpty()
    val eventNames = remember(allMatches) {
        listOf("All") + allMatches.map { it.eventTitle }.distinct()
    }
    val filteredMatches = remember(allMatches, selectedEventFilter, favoritesOnly, sortByConfidence, minConfidence) {
        allMatches
            .filter { selectedEventFilter == "All" || it.eventTitle == selectedEventFilter }
            .filter { !favoritesOnly || it.favorited }
            .filter { it.confidence >= minConfidence.roundToInt() }
            .let { list ->
                if (sortByConfidence) list.sortedByDescending { it.confidence }
                else list.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
    }

    if (previewMatch != null) {
        FullScreenMatchPreviewDialog(
            match = previewMatch!!,
            onToggleFavorite = {
                onToggleFavorite(previewMatch!!)
                previewMatch = previewMatch!!.copy(favorited = !previewMatch!!.favorited)
            },
            onDismiss = { previewMatch = null }
        )
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuroraGlowBackdrop(
            mood = AuroraMood.COBALT,
            isDarkTheme = isDarkTheme,
            glowHeight = 300.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Minimal Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "MATCHED COLLECTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = LuminaLavenderText
                    )
                    Text("My Photos", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = "${filteredMatches.size} matched photo(s)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (filteredMatches.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .height(40.dp)
                            .clickable {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedIds = emptySet()
                            }
                            .testTag("toggle_multiselect_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = if (selectionMode) "Done" else "Select",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selectionMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(42.dp)
                ) {
                    IconButton(
                        onClick = { sortByConfidence = !sortByConfidence },
                        modifier = Modifier.testTag("sort_matches_button")
                    ) {
                        Icon(Icons.Filled.Sort, contentDescription = "Toggle sort order", modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // Batch Download Bar when Multi-Select Active
        if (selectionMode) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuminaVioletAccent,
                            contentColor = Color.White
                        ),
                        onClick = {
                            val chosen = filteredMatches.filter { it.id in selectedIds }
                            scope.launch {
                                var saved = 0
                                chosen.forEach { m ->
                                    val bmp = ImageStorageUtils.loadBitmapFromSource(
                                        context, m.drawableKey, m.thumbnailBase64
                                    )
                                    if (bmp != null && ImageStorageUtils.savePhotoToDeviceGallery(
                                            context, bmp, "Lumina_${m.eventTitle}_${m.photoId}"
                                        ).isSuccess
                                    ) {
                                        saved++
                                    }
                                }
                                Toast.makeText(
                                    context,
                                    "Saved $saved photo(s) to Pictures/Lumina",
                                    Toast.LENGTH_SHORT
                                ).show()
                                selectionMode = false
                                selectedIds = emptySet()
                            }
                        },
                        modifier = Modifier.testTag("download_selected_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download")
                    }
                }
            }
        }

        // Event & Favorites Filter Pills
        if (allMatches.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(
                        shape = CircleShape,
                        color = if (favoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (favoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable { favoritesOnly = !favoritesOnly }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                if (favoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                tint = if (favoritesOnly) MaterialTheme.colorScheme.onPrimary else LuminaVioletAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                "Favorites",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (favoritesOnly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                items(eventNames) { name ->
                    val selected = selectedEventFilter == name
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable { selectedEventFilter = name }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Live Similarity Filter Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Min ${minConfidence.roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = LuminaVioletAccent
                )
                Slider(
                    value = minConfidence,
                    onValueChange = { minConfidence = it },
                    valueRange = 40f..90f,
                    colors = SliderDefaults.colors(
                        thumbColor = LuminaVioletAccent,
                        activeTrackColor = LuminaVioletAccent
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (sortByConfidence) "Best Match" else "Newest",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (matchesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LuminaVioletAccent)
                }
            }
            is UiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = matchesState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            is UiState.Success -> {
                if (filteredMatches.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(60.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.FaceRetouchingNatural,
                                            contentDescription = null,
                                            tint = LuminaVioletAccent,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Text("No matched photos yet", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    text = "Scan your face in an event gallery to automatically collect every photo you appear in.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onOpenFaceScan,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("empty_my_photos_scan_button")
                                ) {
                                    Text("Scan My Face")
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 108.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredMatches, key = { it.id }) { match ->
                            val isSelected = match.id in selectedIds
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.88f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .then(
                                        if (isSelected) Modifier.border(3.dp, LuminaVioletAccent, RoundedCornerShape(20.dp))
                                        else Modifier
                                    )
                                    .clickable {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - match.id else selectedIds + match.id
                                        } else {
                                            previewMatch = match
                                        }
                                    }
                                    .testTag("matched_photo_${match.id}")
                            ) {
                                LuminaPhotoImage(
                                    drawableKey = match.drawableKey,
                                    thumbnailBase64 = match.thumbnailBase64,
                                    contentDescription = "${match.eventTitle} photo",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "${match.confidence}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF1A1A1E),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (selectionMode) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isSelected) LuminaVioletAccent else Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(24.dp)
                                    )
                                } else {
                                    IconButton(
                                        onClick = { onToggleFavorite(match) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (match.favorited) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = "Favorite",
                                            tint = if (match.favorited) LuminaVioletAccent else Color.White
                                        )
                                    }
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.56f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                ) {
                                    Text(
                                        text = match.eventTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun FullScreenMatchPreviewDialog(
    match: ScanMatchResult,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showFaceBox by remember { mutableStateOf(true) }
    val faceBox = remember(match.matchedFaceBox) { NormalizedFaceBox.parse(match.matchedFaceBox) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0E12))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 148.dp),
                contentAlignment = Alignment.Center
            ) {
                LuminaPhotoImage(
                    drawableKey = match.drawableKey,
                    thumbnailBase64 = match.thumbnailBase64,
                    contentDescription = match.eventTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                if (showFaceBox && faceBox != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val l = faceBox.left * size.width
                        val t = faceBox.top * size.height
                        val w = (faceBox.right - faceBox.left) * size.width
                        val h = (faceBox.bottom - faceBox.top) * size.height
                        drawRect(
                            color = LuminaVioletAccent,
                            topLeft = Offset(l, t),
                            size = Size(w.coerceAtLeast(32f), h.coerceAtLeast(32f)),
                            style = Stroke(width = 5f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.92f)) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = Color(0xFF1A1A1E))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (faceBox != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (showFaceBox) LuminaVioletAccent else Color.White.copy(alpha = 0.92f),
                            modifier = Modifier
                                .height(40.dp)
                                .clickable { showFaceBox = !showFaceBox }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = "Face Box",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (showFaceBox) Color.White else Color(0xFF1A1A1E)
                                )
                            }
                        }
                    }
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.92f)) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (match.favorited) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (match.favorited) LuminaVioletAccent else Color(0xFF1A1A1E)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text(match.eventTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${match.albumName} • ${match.confidence}% AI Confidence",
                            style = MaterialTheme.typography.labelLarge,
                            color = LuminaVioletAccent
                        )
                    }
                    if (match.matchReason.isNotBlank()) {
                        Text(
                            text = match.matchReason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val bmp = ImageStorageUtils.loadBitmapFromSource(
                                        context, match.drawableKey, match.thumbnailBase64
                                    )
                                    if (bmp != null) {
                                        ImageStorageUtils.shareBitmap(
                                            context, bmp, "Share Event Photo", "Found on Lumina (${match.eventTitle})"
                                        )
                                    }
                                }
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("preview_share_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val bmp = ImageStorageUtils.loadBitmapFromSource(
                                        context, match.drawableKey, match.thumbnailBase64
                                    )
                                    if (bmp != null) {
                                        ImageStorageUtils.savePhotoToDeviceGallery(
                                            context, bmp, "Lumina_${match.photoId}"
                                        ).onSuccess {
                                            Toast.makeText(context, "Saved to Pictures/Lumina", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("preview_download_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download")
                        }
                    }
                }
            }
        }
    }
}
