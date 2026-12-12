package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.model.EventPhoto
import com.example.model.EventVisibility
import com.example.model.PhotoEvent
import com.example.model.UiState
import com.example.ui.components.LuminaPhotoImage
import com.example.ui.theme.LuminaVioletAccent
import com.example.viewmodel.UploadProgressState

@Composable
fun StudioScreen(
    organizerEventsState: UiState<List<PhotoEvent>>,
    selectedEventPhotosState: UiState<List<EventPhoto>>,
    uploadProgress: UploadProgressState,
    onSelectEventForInspect: (String) -> Unit,
    onCreateEvent: (
        title: String,
        description: String,
        date: String,
        location: String,
        code: String,
        visibility: EventVisibility,
        albums: String,
        allowDownloads: Boolean,
        coverKey: String
    ) -> Unit,
    onUploadPhotos: (event: PhotoEvent, albumName: String, uris: List<Uri>) -> Unit,
    onUpdateEventSettings: (event: PhotoEvent, visibility: EventVisibility, allowDownloads: Boolean, newAlbum: String?) -> Unit,
    onDeletePhoto: (event: PhotoEvent, photo: EventPhoto) -> Unit,
    onDeleteEvent: (event: PhotoEvent) -> Unit
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var qrEvent by remember { mutableStateOf<PhotoEvent?>(null) }
    var settingsEvent by remember { mutableStateOf<PhotoEvent?>(null) }
    var managePhotosEvent by remember { mutableStateOf<PhotoEvent?>(null) }

    var pendingUploadEvent by remember { mutableStateOf<PhotoEvent?>(null) }
    var pendingUploadAlbum by remember { mutableStateOf("Highlights") }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        val target = pendingUploadEvent
        if (target != null && uris.isNotEmpty()) {
            onUploadPhotos(target, pendingUploadAlbum, uris)
        }
    }

    if (showCreateDialog) {
        CreateEventDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, desc, date, loc, code, vis, albums, dl, cover ->
                showCreateDialog = false
                onCreateEvent(title, desc, date, loc, code, vis, albums, dl, cover)
            }
        )
    }

    qrEvent?.let { ev ->
        EventQrCodeDialog(event = ev, onDismiss = { qrEvent = null })
    }

    settingsEvent?.let { ev ->
        EventPermissionsDialog(
            event = ev,
            onSave = { vis, dl, newAlbum ->
                settingsEvent = null
                onUpdateEventSettings(ev, vis, dl, newAlbum)
            },
            onDelete = {
                settingsEvent = null
                onDeleteEvent(ev)
            },
            onDismiss = { settingsEvent = null }
        )
    }

    managePhotosEvent?.let { ev ->
        val photos = (selectedEventPhotosState as? UiState.Success)?.data.orEmpty()
        ManageEventPhotosDialog(
            event = ev,
            photos = photos,
            onDeletePhoto = { photo -> onDeletePhoto(ev, photo) },
            onDismiss = { managePhotosEvent = null }
        )
    }

    val events = (organizerEventsState as? UiState.Success)?.data.orEmpty()
    val totalPhotos = events.sumOf { it.photoCount }
    val totalFaces = events.sumOf { it.facesDetectedCount }
    val totalScans = events.sumOf { it.matchRequestsCount }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                shape = CircleShape,
                containerColor = LuminaVioletAccent,
                contentColor = Color.White,
                modifier = Modifier.testTag("studio_create_event_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create Event")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "PHOTOGRAPHER STUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = LuminaVioletAccent
                    )
                    Text("Manage Galleries", style = MaterialTheme.typography.headlineLarge)
                }
            }

            // Analytics Summary Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioMetricCard("Events", events.size.toString(), Modifier.weight(1f))
                    StudioMetricCard("Photos", totalPhotos.toString(), Modifier.weight(1f))
                    StudioMetricCard("Faces", totalFaces.toString(), Modifier.weight(1f))
                    StudioMetricCard("Scans", totalScans.toString(), Modifier.weight(1f))
                }
            }

            // Live Upload & Background AI Indexing Progress
            if (uploadProgress.isRunning) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = uploadProgress.currentLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "${uploadProgress.completed}/${uploadProgress.total}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LuminaVioletAccent
                                )
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (uploadProgress.total > 0)
                                        uploadProgress.completed.toFloat() / uploadProgress.total
                                    else 0f
                                },
                                color = LuminaVioletAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                            )
                        }
                    }
                }
            }

            when (organizerEventsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = LuminaVioletAccent)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = organizerEventsState.message,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (events.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Filled.Collections,
                                                contentDescription = null,
                                                tint = LuminaVioletAccent,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                    Text("Create Your First Event Gallery", style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        text = "Upload batches of event photos, auto-index every face, and share a printable QR code.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Create Event")
                                    }
                                }
                            }
                        }
                    } else {
                        items(events, key = { it.id }) { event ->
                            StudioEventCard(
                                event = event,
                                onUploadClick = { album ->
                                    pendingUploadEvent = event
                                    pendingUploadAlbum = album
                                    multiPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onQrClick = { qrEvent = event },
                                onSettingsClick = { settingsEvent = event },
                                onManagePhotosClick = {
                                    onSelectEventForInspect(event.id)
                                    managePhotosEvent = event
                                }
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun StudioMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StudioEventCard(
    event: PhotoEvent,
    onUploadClick: (albumName: String) -> Unit,
    onQrClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onManagePhotosClick: () -> Unit
) {
    var selectedAlbum by remember(event.albums) {
        mutableStateOf(event.albums.firstOrNull() ?: "Highlights")
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_event_${event.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LuminaPhotoImage(
                    drawableKey = event.coverKey.ifBlank { "img_event_wedding" },
                    contentDescription = event.title,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${event.visibilityMode.label} • ${event.eventCode} • ${event.photoCount} photos • ${event.facesDetectedCount} faces",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (event.albums.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(event.albums) { album ->
                        val selected = selectedAlbum == album
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .height(34.dp)
                                .clickable { selectedAlbum = album }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = album,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onUploadClick(selectedAlbum) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("studio_upload_${event.id}")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upload")
                }
                OutlinedButton(
                    onClick = onManagePhotosClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_photos_${event.id}")
                ) {
                    Icon(Icons.Filled.Collections, contentDescription = "Photos", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = onQrClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_qr_${event.id}")
                ) {
                    Icon(Icons.Filled.QrCode2, contentDescription = "QR", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = onSettingsClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_settings_${event.id}")
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = "Permissions", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun CreateEventDialog(
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        description: String,
        date: String,
        location: String,
        code: String,
        visibility: EventVisibility,
        albums: String,
        allowDownloads: Boolean,
        coverKey: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("Dec 20, 2026") }
    var location by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("LUM-${(1000..9999).random()}") }
    var visibility by remember { mutableStateOf(EventVisibility.PUBLIC) }
    var albums by remember { mutableStateOf("Ceremony, Reception, Portraits") }
    var allowDownloads by remember { mutableStateOf(true) }
    var coverKey by remember { mutableStateOf("img_event_wedding") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("New Event Gallery", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("create_event_title_input")
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Event Share Code") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = albums,
                    onValueChange = { albums = it },
                    label = { Text("Albums (comma separated)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Visibility", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EventVisibility.entries.forEach { vis ->
                        FilterChip(
                            selected = visibility == vis,
                            onClick = { visibility = vis },
                            label = { Text(vis.label) }
                        )
                    }
                }

                Text("Cover Theme", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "img_event_wedding" to "Wedding",
                        "img_event_concert" to "Concert",
                        "img_event_gala" to "Gala"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = coverKey == key,
                            onClick = { coverKey = key },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow visitor downloads", style = MaterialTheme.typography.titleMedium)
                    Switch(checked = allowDownloads, onCheckedChange = { allowDownloads = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onCreate(
                                title, description, date, location, code,
                                visibility, albums, allowDownloads, coverKey
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("create_event_confirm_button")
                    ) {
                        Text("Create")
                    }
                }
            }
        }
    }
}

@Composable
private fun EventPermissionsDialog(
    event: PhotoEvent,
    onSave: (EventVisibility, Boolean, String?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var visibility by remember { mutableStateOf(event.visibilityMode) }
    var allowDownloads by remember { mutableStateOf(event.allowDownloads) }
    var newAlbum by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${event.title}?") },
            text = { Text("This deletes the gallery and all indexed photo records permanently.") },
            confirmButton = {
                Button(onClick = onDelete, shape = CircleShape) { Text("Delete Event") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Gallery Permissions", style = MaterialTheme.typography.headlineSmall)
                Text(event.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EventVisibility.entries.forEach { vis ->
                        FilterChip(
                            selected = visibility == vis,
                            onClick = { visibility = vis },
                            label = { Text(vis.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow downloads", style = MaterialTheme.typography.titleMedium)
                    Switch(checked = allowDownloads, onCheckedChange = { allowDownloads = it })
                }
                OutlinedTextField(
                    value = newAlbum,
                    onValueChange = { newAlbum = it },
                    label = { Text("Add album (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete Event", color = MaterialTheme.colorScheme.error)
                    }
                    Row {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(
                            onClick = { onSave(visibility, allowDownloads, newAlbum.takeIf { it.isNotBlank() }) },
                            shape = CircleShape
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageEventPhotosDialog(
    event: PhotoEvent,
    photos: List<EventPhoto>,
    onDeletePhoto: (EventPhoto) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(event.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${photos.size} photograph(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }

                if (photos.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No photographs uploaded yet.")
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(photos, key = { it.id }) { photo ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                            ) {
                                LuminaPhotoImage(
                                    drawableKey = photo.drawableKey,
                                    thumbnailBase64 = photo.thumbnailBase64,
                                    localFileName = photo.localFileName,
                                    contentDescription = photo.caption,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(32.dp)
                                        .clickable { onDeletePhoto(photo) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete photo",
                                            tint = Color(0xFF1A1A1E),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Face, contentDescription = null, tint = Color(0xFF1A1A1E), modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("${photo.faceCount}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF1A1A1E))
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
