package com.swathisdrapeaura.app.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swathisdrapeaura.app.ui.theme.AuraPalette

private const val MEDIA_FOLDER_URL =
    "https://github.com/akshaykumar160693-tech/swathis-drape-aura-v2/tree/main/media/images"
private const val MANIFEST_URL =
    "https://github.com/akshaykumar160693-tech/swathis-drape-aura-v2/blob/main/media/media.json"

@Composable
fun MediaManagementScreen() {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Image Management", color = AuraPalette.TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(
            "Update banners and service photos from GitHub. Changes appear in the app without generating or installing a new APK.",
            color = AuraPalette.TextSecondary,
            fontSize = 12.sp
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = AuraPalette.Surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Collections, contentDescription = null, tint = AuraPalette.Champagne)
                    Text("How to update an image", color = AuraPalette.TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                }
                Text("1. Open the media folder in this GitHub repository.", color = AuraPalette.TextSecondary, fontSize = 12.sp)
                Text("2. Add your optimized JPG, PNG or WebP image under media/images/. Use a new filename when replacing an image so cached copies do not linger.", color = AuraPalette.TextSecondary, fontSize = 12.sp)
                Text("3. Open media/media.json and update the matching asset's url. Commit the changes to the main branch.", color = AuraPalette.TextSecondary, fontSize = 12.sp)
                Text("4. The app checks for updated media when it loads the manifest. Marketing photos and the in-app logo are remote-only; offline image areas show a neutral placeholder.", color = AuraPalette.TextSecondary, fontSize = 12.sp)
            }
        }
        Button(
            onClick = { uriHandler.openUri(MEDIA_FOLDER_URL) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AuraPalette.Champagne, contentColor = AuraPalette.OnChampagne)
        ) {
            Icon(Icons.Default.OpenInNew, contentDescription = null)
            Text("Open media folder in GitHub", modifier = Modifier.padding(start = 7.dp))
        }
        OutlinedButton(
            onClick = { uriHandler.openUri(MANIFEST_URL) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Edit media manifest")
        }
        Text(
            "Free setup: images are hosted in the existing public GitHub repository. No Firebase Storage, Blaze upgrade, paid hosting, or API token inside the app is used. Public repository images and their URLs are visible to anyone.",
            color = AuraPalette.TextSecondary,
            fontSize = 10.sp
        )
    }
}
