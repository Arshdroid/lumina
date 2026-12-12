package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.NormalizedFaceBox
import com.example.model.ScanMatchResult
import com.example.model.UiState
import com.example.ui.components.LuminaPhotoImage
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("My Photos", style = MaterialTheme.typography.headlineLarge)
                Text(
                    text = "${filteredMatches.size} matched photo(s)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (filteredMatches.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        },
                        modifier = Modifier.testTag("toggle_multiselect_button")
                    ) {
                        Text(if (selectionMode) "Done" else "Select")
                    }
                }
                IconButton(
                    onClick = { sortByConfidence = !sortByConfidence },
                    modifier = Modifier.testTag("sort_matches_button")
                ) {
                    Icon(Icons.Filled.Sort, contentDescription = "Toggle sort order")
                }
            }
        }

        // Batch Download Bar when Multi-Select Active
        if (selectionMode) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(
                        enabled = selectedIds.isNotEmpty(),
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

        // Event & Favorites Filter Chips
        if (allMatches.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text("Favorites") },
                        leadingIcon = {
                            Icon(
                                if (favoritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
                items(eventNames) { name ->
                    FilterChip(
                        selected = selectedEventFilter == name,
                        onClick = { selectedEventFilter = name },
                        label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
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
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = minConfidence,
                    onValueChange = { minConfidence = it },
                    valueRange = 40f..90f,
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
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                Icons.Filled.FaceRetouchingNatural,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(52.dp)
                            )
                            Text("No matched photos yet", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Scan your face in an event gallery to automatically collect every photo you appear in.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenFaceScan,
                                modifier = Modifier.testTag("empty_my_photos_scan_button")
                            ) {
                                Text("Scan My Face")
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredMatches, key = { it.id }) { match ->
                            val isSelected = match.id in selectedIds
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.88f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .then(
                                        if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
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
                                    shape = RoundedCornerShape(50),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "${match.confidence}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (selectionMode) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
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
                                            tint = if (match.favorited) MaterialTheme.colorScheme.primary else Color.White
                                        )
                                    }
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.52f),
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
                .background(Color(0xFF0A0D12))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 140.dp),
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
                    val boxColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val l = faceBox.left * size.width
                        val t = faceBox.top * size.height
                        val w = (faceBox.right - faceBox.left) * size.width
                        val h = (faceBox.bottom - faceBox.top) * size.height
                        drawRect(
                            color = boxColor,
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
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = Color.White)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (faceBox != null) {
                        FilterChip(
                            selected = showFaceBox,
                            onClick = { showFaceBox = !showFaceBox },
                            label = { Text("Face Box") }
                        )
                    }
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (match.favorited) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (match.favorited) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(match.eventTitle, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${match.albumName} • ${match.confidence}% AI Confidence",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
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
                            modifier = Modifier
                                .weight(1f)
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
                            modifier = Modifier
                                .weight(1f)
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
