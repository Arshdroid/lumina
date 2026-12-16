package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.EventVisibility
import com.example.model.PhotoEvent
import com.example.model.UiState
import com.example.ui.components.AuroraGlowBackdrop
import com.example.ui.components.AuroraMood
import com.example.ui.components.AuroraTopBar
import com.example.ui.components.LuminaBrandRow
import com.example.ui.components.LuminaPhotoImage
import com.example.ui.theme.LuminaLavenderText
import com.example.ui.theme.LuminaVioletAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    currentUserId: String,
    userName: String,
    isDarkTheme: Boolean,
    organizerEventsState: UiState<List<PhotoEvent>>,
    unlockedEventsState: UiState<List<PhotoEvent>>,
    onToggleTheme: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenFaceScan: (String?) -> Unit,
    onOpenStudio: () -> Unit,
    onOpenEventDetail: (String) -> Unit,
    onJoinByCode: (String) -> Unit,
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
    ) -> Unit
) {
    var codeOrSearchInput by remember { mutableStateOf("") }
    var showJoinCodeDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showQuickMenuSheet by remember { mutableStateOf(false) }
    var qrPreviewEvent by remember { mutableStateOf<PhotoEvent?>(null) }

    val organizerEvents = (organizerEventsState as? UiState.Success)?.data.orEmpty()
    val unlockedEvents = (unlockedEventsState as? UiState.Success)?.data.orEmpty()
    val myGalleries = remember(organizerEvents, unlockedEvents) {
        (organizerEvents + unlockedEvents).distinctBy { it.id }
    }
    val filteredGalleries = remember(myGalleries, codeOrSearchInput) {
        val q = codeOrSearchInput.trim().lowercase()
        if (q.isBlank()) myGalleries
        else myGalleries.filter {
            it.title.lowercase().contains(q) ||
                it.eventCode.lowercase().contains(q) ||
                it.location.lowercase().contains(q)
        }
    }

    val isLoading = organizerEventsState is UiState.Loading && unlockedEventsState is UiState.Loading
    val firstName = remember(userName) {
        userName.trim().split(" ").firstOrNull { it.isNotBlank() } ?: "there"
    }

    if (showQuickMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuickMenuSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LuminaBrandRow(
                    label = "Lumina Menu",
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                QuickMenuRow(
                    icon = Icons.Filled.FaceRetouchingNatural,
                    title = "Scan My Face",
                    subtitle = "Find every event photo you appear in",
                    onClick = {
                        showQuickMenuSheet = false
                        onOpenFaceScan(myGalleries.firstOrNull()?.id)
                    }
                )
                QuickMenuRow(
                    icon = Icons.Filled.QrCodeScanner,
                    title = "Scan Event QR",
                    subtitle = "Unlock a gallery with camera",
                    onClick = {
                        showQuickMenuSheet = false
                        onOpenQrScanner()
                    }
                )
                QuickMenuRow(
                    icon = Icons.Filled.Key,
                    title = "Enter Invite Code",
                    subtitle = "Join a private or invite-only gallery",
                    onClick = {
                        showQuickMenuSheet = false
                        showJoinCodeDialog = true
                    }
                )
                QuickMenuRow(
                    icon = Icons.Filled.Add,
                    title = "Create Gallery",
                    subtitle = "Host photos and share an invite QR",
                    onClick = {
                        showQuickMenuSheet = false
                        showCreateDialog = true
                    }
                )
                QuickMenuRow(
                    icon = Icons.Filled.Shield,
                    title = "Privacy & Biometrics",
                    subtitle = "Match threshold, auto-delete selfie, account",
                    onClick = {
                        showQuickMenuSheet = false
                        onOpenPrivacySettings()
                    }
                )
                QuickMenuRow(
                    icon = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    title = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Aurora",
                    subtitle = "Adjust visual appearance",
                    testTag = "theme_toggle_button",
                    onClick = {
                        showQuickMenuSheet = false
                        onToggleTheme()
                    }
                )
            }
        }
    }

    if (showJoinCodeDialog) {
        JoinByInviteCodeDialog(
            onDismiss = { showJoinCodeDialog = false },
            onJoin = { code ->
                showJoinCodeDialog = false
                onJoinByCode(code)
            }
        )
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

    qrPreviewEvent?.let { ev ->
        EventQrCodeDialog(event = ev, onDismiss = { qrPreviewEvent = null })
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Purple top-edge aurora glow melting into pitch OLED black (reference left phone)
        AuroraGlowBackdrop(
            mood = AuroraMood.PURPLE,
            isDarkTheme = isDarkTheme,
            glowHeight = 430.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Minimal Transparent Header over Aurora Glow (Menu left + Avatar right)
            item {
                AuroraTopBar(
                    userName = userName,
                    leadingIcon = Icons.Filled.Menu,
                    leadingContentDescription = "Open quick menu",
                    leadingTestTag = "home_menu_button",
                    profileTestTag = "privacy_settings_button",
                    isDarkTheme = isDarkTheme,
                    onLeadingClick = { showQuickMenuSheet = true },
                    onProfileClick = onOpenPrivacySettings
                )
            }

            // Reference Greeting Copy: "Hello <Name>" (lavender tint) + "Ready to find your photos?"
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .padding(top = 6.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val nameHighlightColor = if (isDarkTheme) LuminaLavenderText else LuminaVioletAccent
                    Text(
                        text = buildAnnotatedString {
                            append("Hello ")
                            withStyle(SpanStyle(color = nameHighlightColor)) {
                                append(firstName)
                            }
                            append("\nFind your photos?")
                        },
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 31.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (isDarkTheme) Color.White else MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Brand Row ("Lumina AI" matching "Proxima A*" placement)
            item {
                LuminaBrandRow(
                    label = "Lumina AI",
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
            }

            // Signature Asymmetric Bento Grid matching left reference screen
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Left Tall Bento Card: Scan My Face
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1.06f)
                            .fillMaxHeight()
                            .clickable { onOpenFaceScan(myGalleries.firstOrNull()?.id) }
                            .testTag("home_scan_face_button")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Scan my face across\nall your event\ngalleries",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 22.sp
                            )
                            Spacer(Modifier.height(18.dp))
                            BentoCircleBadge(
                                icon = Icons.Filled.FaceRetouchingNatural,
                                contentDescription = "Scan My Face"
                            )
                        }
                    }

                    // Right Stacked Column: Create Gallery card + 3-icon horizontal quick bar
                    Column(
                        modifier = Modifier
                            .weight(0.94f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clickable { showCreateDialog = true }
                                .testTag("pill_create_gallery")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Create a\nnew gallery",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 22.sp
                                )
                                Spacer(Modifier.height(12.dp))
                                BentoCircleBadge(
                                    icon = Icons.Filled.Add,
                                    contentDescription = "Create Gallery"
                                )
                            }
                        }

                        // Compact 3-Icon Quick Action Bar ([Upload/Studio | Camera/Face | QR])
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onOpenStudio,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_quick_studio")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FileUpload,
                                        contentDescription = "Upload in Studio",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenFaceScan(myGalleries.firstOrNull()?.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = "Camera Face Scan",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenQrScanner,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("home_scan_qr_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.QrCodeScanner,
                                        contentDescription = "Scan event QR code",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Full-Width Dark Prompt / Invite Code Input Box
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (codeOrSearchInput.isEmpty()) {
                                Text(
                                    text = "Enter invite code or search galleries...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = codeOrSearchInput,
                                onValueChange = { codeOrSearchInput = it },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        val code = codeOrSearchInput.trim()
                                        if (code.length >= 4) {
                                            codeOrSearchInput = ""
                                            onJoinByCode(code)
                                        }
                                    }
                                ),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(LuminaLavenderText),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_events_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { showJoinCodeDialog = true }
                                        .testTag("pill_enter_code")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Key,
                                            contentDescription = null,
                                            tint = LuminaLavenderText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Invite Code",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onOpenQrScanner)
                                        .testTag("pill_scan_qr")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.QrCodeScanner,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Scan QR",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            val trimmed = codeOrSearchInput.trim()
                            if (trimmed.length >= 4) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            codeOrSearchInput = ""
                                            onJoinByCode(trimmed)
                                        }
                                        .testTag("unlock_event_code_button")
                                ) {
                                    Text(
                                        text = "Join",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Your Galleries Header (only user-created & joined galleries)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Galleries",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = "${filteredGalleries.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = LuminaVioletAccent)
                    }
                }
            } else if (filteredGalleries.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoLibrary,
                                        contentDescription = null,
                                        tint = LuminaLavenderText,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (codeOrSearchInput.isNotBlank()) "No matching gallery"
                                else "No galleries yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (codeOrSearchInput.isNotBlank())
                                    "Tap Join to add yourself with an invite code, or scan a QR."
                                else "Create your own gallery or join an event using an invite code or QR.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showJoinCodeDialog = true },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("empty_join_code_button")
                                ) {
                                    Text("Join Code")
                                }
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("empty_create_gallery_button")
                                ) {
                                    Text("Create")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredGalleries, key = { it.id }) { event ->
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        CleanGalleryRowCard(
                            event = event,
                            isHost = event.organizerId == currentUserId,
                            onOpen = { onOpenEventDetail(event.id) },
                            onShowQr = { qrPreviewEvent = event }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoCircleBadge(
    icon: ImageVector,
    contentDescription: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun QuickMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BentoCircleBadge(icon = icon, contentDescription = title)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CleanGalleryRowCard(
    event: PhotoEvent,
    isHost: Boolean,
    onOpen: () -> Unit,
    onShowQr: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("event_card_${event.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LuminaPhotoImage(
                drawableKey = event.coverKey.ifBlank { "img_event_gala" },
                contentDescription = event.title,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isHost) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (isHost) "Host" else "Joined",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isHost) LuminaLavenderText else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = event.eventCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${event.photoCount} photos • ${event.eventDate}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onShowQr,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = "Share QR",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ArrowOutward,
                            contentDescription = "Open gallery",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinByInviteCodeDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Join with Invite Code", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Enter the gallery code shared by the event host to unlock and access all photos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Invite Code") },
                    placeholder = { Text("e.g. LUM-4829") },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_invite_code_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onJoin(code) },
                        enabled = code.trim().length >= 4,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("dialog_join_confirm_button")
                    ) {
                        Text("Join Gallery")
                    }
                }
            }
        }
    }
}
