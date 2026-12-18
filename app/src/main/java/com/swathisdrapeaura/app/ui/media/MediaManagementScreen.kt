package com.swathisdrapeaura.app.ui.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.swathisdrapeaura.app.R
import com.swathisdrapeaura.app.data.remote.FirebaseMediaRepositoryProvider
import com.swathisdrapeaura.app.domain.model.MediaAsset
import com.swathisdrapeaura.app.domain.model.MediaCollection
import com.swathisdrapeaura.app.ui.theme.AuraPalette
import kotlinx.coroutines.launch
import java.text.DecimalFormat

@Composable
fun MediaManagementScreen() {
    val context = LocalContext.current
    val repository = remember(context) { FirebaseMediaRepositoryProvider.get(context) }
    val scope = rememberCoroutineScope()
    var selectedCollection by remember { mutableStateOf(MediaCollection.BANNERS) }
    var assets by remember { mutableStateOf<List<MediaAsset>>(emptyList()) }
    var adminEmail by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var assetId by remember { mutableStateOf("banner_1") }
    var title by remember { mutableStateOf("Homepage banner 1") }
    var sortOrder by remember { mutableStateOf("1") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var isAdmin by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedUri = uri
        if (uri != null) status = "Image selected. Preview it before publishing."
    }

    suspend fun refreshAssets() {
        if (repository != null && isAdmin) {
            assets = repository.listAssetsForAdmin(selectedCollection)
        }
    }

    LaunchedEffect(repository) {
        if (repository != null) {
            isAdmin = repository.isCurrentUserAdmin()
            if (isAdmin) {
                adminEmail = repository.currentUserEmail().orEmpty()
                runCatching { assets = repository.listAssetsForAdmin(selectedCollection) }
                    .onFailure { status = it.message ?: "Could not load media." }
            }
        }
    }
    LaunchedEffect(selectedCollection, isAdmin) {
        if (repository != null && isAdmin) {
            runCatching { assets = repository.listAssetsForAdmin(selectedCollection) }
                .onFailure { status = it.message ?: "Could not load media." }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Media Management", color = AuraPalette.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(
            "Publish banners, service photos, gallery work and promotional images without releasing a new APK.",
            color = AuraPalette.TextSecondary,
            fontSize = 12.sp
        )

        if (repository == null) {
            MediaNotice(
                icon = Icons.Default.CloudOff,
                title = "Firebase configuration is not available in this build",
                detail = "Add the Android app's google-services.json to app/ (it is intentionally excluded from Git). Remote media remains disabled and all bundled images continue to work."
            )
        } else if (!isAdmin) {
            MediaNotice(
                icon = Icons.Default.CloudOff,
                title = "Owner Admin sign-in required",
                detail = "Use the Firebase Authentication account whose server-issued custom claim is role = admin. The demo workspace switch alone cannot upload or publish media."
            )
            MediaField(email, { email = it }, "Admin email")
            MediaField(password, { password = it }, "Password", password = true)
            Button(
                onClick = {
                    scope.launch {
                        isBusy = true
                        status = ""
                        runCatching { repository.signInAdmin(email, password) }
                            .onSuccess {
                                adminEmail = it
                                password = ""
                                isAdmin = true
                                status = "Verified Owner Admin session."
                            }
                            .onFailure {
                                status = it.message ?: "Admin sign-in failed."
                            }
                        isBusy = false
                    }
                },
                enabled = !isBusy && email.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuraPalette.Champagne,
                    contentColor = AuraPalette.OnChampagne
                )
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), color = AuraPalette.OnChampagne, strokeWidth = 2.dp)
                else Text("Sign in as Owner Admin")
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CloudDone, contentDescription = null, tint = AuraPalette.Success)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Verified Owner Admin", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(adminEmail, color = AuraPalette.TextSecondary, fontSize = 10.sp)
                }
                TextButton(onClick = {
                    scope.launch {
                        repository.signOut()
                        isAdmin = false
                        adminEmail = ""
                        assets = emptyList()
                        status = "Signed out."
                    }
                }) {
                    Icon(Icons.Default.Logout, contentDescription = null, tint = AuraPalette.AccentRose)
                    Text("Sign out", color = AuraPalette.AccentRose)
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MediaCollection.entries.forEach { collection ->
                    FilterChip(
                        selected = selectedCollection == collection,
                        onClick = {
                            selectedCollection = collection
                            val firstId = when (collection) {
                                MediaCollection.BANNERS -> "banner_1"
                                MediaCollection.SERVICES -> "bridal_draping"
                                MediaCollection.GALLERY -> "bridal_draping"
                                MediaCollection.OFFERS -> "offer_campaign"
                            }
                            assetId = firstId
                            title = collection.displayName
                            sortOrder = "1"
                        },
                        label = { Text(collection.displayName, fontSize = 10.sp) }
                    )
                }
            }

            MediaField(assetId, { assetId = it }, "Asset ID (e.g. banner_1)")
            MediaField(title, { title = it }, "Display title")
            MediaField(sortOrder, { sortOrder = it.filter(Char::isDigit) }, "Display order", numeric = true)

            OutlinedButton(
                onClick = { imagePicker.launch("image/*") },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, AuraPalette.Champagne)
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = AuraPalette.Champagne)
                Text(if (selectedUri == null) "Choose image from device" else "Choose a different image", color = AuraPalette.Champagne)
            }

            selectedUri?.let { uri ->
                AsyncImage(
                    model = uri,
                    contentDescription = "Selected image preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp))
                )
            }

            Button(
                onClick = {
                    val uri = selectedUri
                    val order = sortOrder.toIntOrNull()
                    if (uri == null || order == null) {
                        status = "Select an image and enter a valid display order."
                    } else {
                        scope.launch {
                            isBusy = true
                            status = "Uploading image…"
                            runCatching {
                                repository.uploadAndPublish(
                                    context = context,
                                    uri = uri,
                                    collection = selectedCollection,
                                    assetId = assetId.trim(),
                                    title = title,
                                    sortOrder = order
                                )
                            }.onSuccess {
                                selectedUri = null
                                status = "Image uploaded and published. Customer screens can now load it."
                                runCatching { refreshAssets() }
                            }.onFailure {
                                status = it.message ?: "Image upload failed. The currently published image was retained."
                            }
                            isBusy = false
                        }
                    }
                },
                enabled = !isBusy && selectedUri != null && assetId.isNotBlank() && title.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuraPalette.Champagne,
                    contentColor = AuraPalette.OnChampagne
                )
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), color = AuraPalette.OnChampagne, strokeWidth = 2.dp)
                else Text("Upload and publish")
            }

            Text("Published assets", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            if (assets.isEmpty()) {
                Text("No cloud images are published in this collection yet. Local fallback images remain active.", color = AuraPalette.TextSecondary, fontSize = 11.sp)
            }
            assets.forEachIndexed { index, asset ->
                MediaAssetRow(
                    asset = asset,
                    onTogglePublished = {
                        scope.launch {
                            runCatching {
                                repository.setPublished(selectedCollection, asset.id, !asset.published)
                                refreshAssets()
                            }.onFailure { status = it.message ?: "Could not update publishing status." }
                        }
                    },
                    onMove = { direction ->
                        scope.launch {
                            val reordered = assets.toMutableList()
                            val target = index + direction
                            if (target in reordered.indices) {
                                val current = reordered[index]
                                reordered[index] = reordered[target]
                                reordered[target] = current
                                val orderedIds = reordered.map { it.id }
                                runCatching {
                                    repository.setDisplayOrder(selectedCollection, orderedIds)
                                    refreshAssets()
                                }.onFailure { status = it.message ?: "Could not reorder images." }
                            }
                        }
                    },
                    allowReorder = selectedCollection == MediaCollection.BANNERS,
                    canMoveUp = index > 0,
                    canMoveDown = index < assets.lastIndex
                )
            }
        }

        if (status.isNotBlank()) {
            Text(status, color = AuraPalette.Champagne, fontSize = 11.sp)
        }
        Text(
            "Uploads accept JPG, PNG and WebP up to 12 MB. A new version is uploaded before Firestore is updated, so a failed publish will not replace the previous customer image.",
            color = AuraPalette.TextSecondary,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun MediaNotice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AuraPalette.Surface),
        border = BorderStroke(1.dp, AuraPalette.Border),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = AuraPalette.Champagne)
            Column(Modifier.padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(detail, color = AuraPalette.TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun MediaField(value: String, onValue: (String) -> Unit, label: String, numeric: Boolean = false, password: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AuraPalette.Champagne,
            focusedLabelColor = AuraPalette.Champagne,
            unfocusedBorderColor = AuraPalette.Border,
            unfocusedLabelColor = AuraPalette.TextSecondary,
            cursorColor = AuraPalette.Champagne,
            focusedTextColor = AuraPalette.TextPrimary,
            unfocusedTextColor = AuraPalette.TextPrimary,
            focusedContainerColor = AuraPalette.SurfaceRaised,
            unfocusedContainerColor = AuraPalette.SurfaceRaised
        )
    )
}

@Composable
private fun MediaAssetRow(
    asset: MediaAsset,
    onTogglePublished: () -> Unit,
    onMove: (Int) -> Unit,
    allowReorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AuraPalette.Surface),
        border = BorderStroke(1.dp, AuraPalette.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = asset.downloadUrl,
                contentDescription = asset.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(66.dp).clip(RoundedCornerShape(10.dp))
            )
            Column(Modifier.weight(1f).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(asset.title, color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text("${asset.id} · ${DecimalFormat("#,##0.0").format(asset.sizeBytes / (1024.0 * 1024.0))} MB", color = AuraPalette.TextSecondary, fontSize = 9.sp)
                Text(if (asset.published) "Published · v${asset.version}" else "Hidden · v${asset.version}", color = AuraPalette.Champagne, fontSize = 9.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (allowReorder) {
                    IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", tint = AuraPalette.Champagne)
                    }
                    IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", tint = AuraPalette.Champagne)
                    }
                }
                TextButton(onClick = onTogglePublished) {
                    Text(if (asset.published) "Hide" else "Publish", color = AuraPalette.AccentRose, fontSize = 9.sp)
                }
            }
        }
    }
}
