package com.swathisdrapeaura.app.ui.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swathisdrapeaura.app.SupabaseAdminAuth
import com.swathisdrapeaura.app.data.remote.SupabaseMediaRepository
import com.swathisdrapeaura.app.data.remote.SupabaseMediaSession
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import com.swathisdrapeaura.app.ui.theme.AuraPalette
import kotlinx.coroutines.launch

@Composable
fun MediaManagementScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(SupabaseAdminAuth.mediaSessionOrNull()) }
    var assets by remember { mutableStateOf<List<MediaAsset>>(emptyList()) }
    var selectedCollection by remember { mutableStateOf(MediaCollection.BANNERS) }
    var title by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var assetToDelete by remember { mutableStateOf<MediaAsset?>(null) }

    fun refreshAssets(activeSession: SupabaseMediaSession) {
        if (busy) return
        scope.launch {
            busy = true
            try {
                check(SupabaseMediaRepository.isMediaAdmin(activeSession)) {
                    "This signed-in account is not on the media Admin allowlist."
                }
                assets = SupabaseMediaRepository.loadAdminAssets(activeSession)
                message = "Media list refreshed."
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                message = error.message ?: "Unable to load media. Check Admin access and SQL setup."
            } finally {
                busy = false
            }
        }
    }

    fun moveAsset(asset: MediaAsset, direction: Int) {
        if (busy) return
        val activeSession = session ?: return
        val group = assets.filter { it.collection == asset.collection }.sortedBy { it.sortOrder }
        val currentPosition = group.indexOfFirst { it.id == asset.id }
        val targetPosition = currentPosition + direction
        if (currentPosition < 0 || targetPosition !in group.indices) return

        val reordered = group.toMutableList().apply {
            val moving = removeAt(currentPosition)
            add(targetPosition, moving)
        }
        val expectedOrder = reordered.map { it.id }
        scope.launch {
            busy = true
            runCatching {
                SupabaseMediaRepository.reorderCollection(activeSession, asset.collection, expectedOrder)
                val refreshed = SupabaseMediaRepository.loadAdminAssets(activeSession)
                val actualOrder = refreshed
                    .filter { it.collection == asset.collection }
                    .sortedBy { it.sortOrder }
                    .map { it.id }
                check(actualOrder == expectedOrder) {
                    "The server did not return the requested order. Refresh and try again."
                }
                refreshed
            }.onSuccess {
                assets = it
                message = "Display priority updated."
            }.onFailure { error ->
                message = error.message ?: "Unable to update display priority."
                runCatching { SupabaseMediaRepository.loadAdminAssets(activeSession) }
                    .onSuccess { assets = it }
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        session?.let { refreshAssets(it) }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val activeSession = session
        if (uri != null && activeSession != null) {
            scope.launch {
                busy = true
                runCatching {
                    val mimeType = context.contentResolver.getType(uri)?.lowercase()
                        ?: error("Unable to identify this image type.")
                    val extension = when (mimeType) {
                        "image/jpeg" -> "jpg"
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        else -> error("Please choose a JPG, PNG or WebP image.")
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Unable to read the selected image.")
                    val nextOrder = (assets.filter { it.collection == selectedCollection }
                        .maxOfOrNull { it.sortOrder } ?: 0) + 1
                    SupabaseMediaRepository.uploadImage(
                        session = activeSession,
                        collection = selectedCollection,
                        title = title,
                        sortOrder = nextOrder,
                        bytes = bytes,
                        mimeType = mimeType,
                        extension = extension
                    )
                    assets = SupabaseMediaRepository.loadAdminAssets(activeSession)
                    title = ""
                    "Image uploaded and published."
                }.onSuccess { message = it }
                    .onFailure { message = it.message ?: "Image upload failed." }
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text("Image Management", color = AuraPalette.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(
            "Manage banners, offers and other public images here. Published changes are loaded by the customer app without an APK update or GitHub push.",
            color = AuraPalette.TextSecondary,
            fontSize = 12.sp
        )

        if (session == null) {
            Card(colors = CardDefaults.cardColors(containerColor = AuraPalette.Surface), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Admin sign-in required", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Open media management from the Owner Admin workspace after signing in through My Account. Media management uses that same Supabase session and Admin allowlist.", color = AuraPalette.TextSecondary, fontSize = 11.sp)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Signed in with Owner Admin session", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Supabase Auth · media_admins allowlist", color = AuraPalette.TextSecondary, fontSize = 11.sp)
                }
                MediaTextActionButton(
                    text = "Refresh",
                    onClick = { session?.let(::refreshAssets) },
                    enabled = !busy
                )
            }

            Card(colors = CardDefaults.cardColors(containerColor = AuraPalette.Surface), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add a new image", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Maximum 8 MB. JPG, PNG and WebP are supported.", color = AuraPalette.TextSecondary, fontSize = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Collection", color = AuraPalette.TextSecondary, fontSize = 12.sp)
                        MediaTextActionButton(
                            text = selectedCollection.displayName,
                            onClick = {
                                val next = MediaCollection.entries
                                selectedCollection = next[(next.indexOf(selectedCollection) + 1) % next.size]
                            },
                            enabled = !busy
                        )
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Image title") }
                    )
                    MediaPrimaryActionButton(
                        onClick = { imagePicker.launch("image/*") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null)
                        Text("Choose image and publish", modifier = Modifier.padding(start = 7.dp))
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Published and draft media", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                MediaTextActionButton(
                    onClick = { session?.let(::refreshAssets) },
                    enabled = !busy
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh media", tint = AuraPalette.Champagne)
                }
            }

            if (assets.isEmpty()) {
                Text("No media records found. Run the Supabase setup SQL and add your admin account if this is a new project.", color = AuraPalette.TextSecondary, fontSize = 12.sp)
            } else {
                assets.forEach { asset ->
                    val group = assets.filter { it.collection == asset.collection }.sortedBy { it.sortOrder }
                    val position = group.indexOfFirst { it.id == asset.id }
                    Card(colors = CardDefaults.cardColors(containerColor = AuraPalette.Surface), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(asset.title, color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text("${asset.collection.displayName} · Order ${asset.sortOrder} · ${if (asset.published) "Published" else "Hidden"}", color = AuraPalette.TextSecondary, fontSize = 10.sp)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                MediaOutlinedActionButton(
                                    onClick = { moveAsset(asset, -1) },
                                    enabled = !busy && position > 0,
                                    content = { Icon(Icons.Default.ArrowUpward, contentDescription = "Move up") }
                                )
                                MediaOutlinedActionButton(
                                    onClick = { moveAsset(asset, 1) },
                                    enabled = !busy && position < group.lastIndex,
                                    content = { Icon(Icons.Default.ArrowDownward, contentDescription = "Move down") }
                                )
                                MediaOutlinedActionButton(
                                    onClick = {
                                        val active = session ?: return@MediaOutlinedActionButton
                                        scope.launch {
                                            busy = true
                                            runCatching {
                                                SupabaseMediaRepository.setPublished(active, asset, !asset.published)
                                                SupabaseMediaRepository.loadAdminAssets(active)
                                            }.onSuccess { assets = it; message = if (asset.published) "Image hidden from customers." else "Image published." }
                                                .onFailure { message = it.message ?: "Unable to change publish status." }
                                            busy = false
                                        }
                                    },
                                    enabled = !busy,
                                    content = { Text(if (asset.published) "Hide" else "Publish") }
                                )
                                IconButton(onClick = { assetToDelete = asset }, enabled = !busy) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete image", tint = AuraPalette.AccentRose)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(color = AuraPalette.Champagne, modifier = Modifier.height(20.dp))
            Text("Please wait…", color = AuraPalette.TextSecondary, fontSize = 11.sp)
        }
        if (message.isNotBlank()) Text(message, color = AuraPalette.TextSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
    }

    assetToDelete?.let { selected ->
        AlertDialog(
            onDismissRequest = { assetToDelete = null },
            title = { Text("Delete this image?") },
            text = { Text("'${selected.title}' will be removed from the customer app and Storage if it was uploaded there.") },
            confirmButton = {
                MediaTextActionButton(
                    text = "Delete",
                    onClick = {
                        val active = session
                        assetToDelete = null
                        if (active != null && !busy) scope.launch {
                            busy = true
                            runCatching {
                                SupabaseMediaRepository.deleteAsset(active, selected)
                                SupabaseMediaRepository.loadAdminAssets(active)
                            }.onSuccess { assets = it; message = "Image deleted." }
                                .onFailure { message = it.message ?: "Unable to delete image." }
                            busy = false
                        }
                    },
                    enabled = !busy
                ) { Text("Delete", color = AuraPalette.AccentRose) }
            },
            dismissButton = {
                MediaTextActionButton(
                    text = "Cancel",
                    onClick = { assetToDelete = null },
                    enabled = !busy
                )
            }
        )
    }
}

@Composable
private fun MediaPrimaryActionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "mediaPrimaryPress"
    )
    val surface by animateColorAsState(
        targetValue = if (pressed && enabled) AuraPalette.Champagne.copy(alpha = .82f) else AuraPalette.Champagne,
        animationSpec = tween(100),
        label = "mediaPrimaryPressColor"
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(16.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 1.dp),
        colors = ButtonDefaults.buttonColors(containerColor = surface, contentColor = AuraPalette.OnChampagne),
        content = content
    )
}

@Composable
private fun MediaOutlinedActionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "mediaOutlinedPress"
    )
    val surface by animateColorAsState(
        targetValue = if (pressed && enabled) AuraPalette.Champagne.copy(alpha = .13f) else Color.Transparent,
        animationSpec = tween(100),
        label = "mediaOutlinedPressColor"
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, AuraPalette.Champagne),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = surface, contentColor = AuraPalette.Champagne),
        content = content
    )
}

@Composable
private fun MediaTextActionButton(
    text: String? = null,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (text != null) Text(text, color = AuraPalette.Champagne)
    }
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "mediaTextPress"
    )
    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        content = content
    )
}
