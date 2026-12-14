package com.swathisdrapeaura.customer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swathisdrapeaura.designsystem.DrapeAuraTheme

private data class Service(val name: String, val description: String, val price: Int)
private val services = listOf(
    Service("Bridal Draping", "Traditional, elegant bridal styling", 1200),
    Service("Madisar Draping", "Authentic and graceful draping", 1500),
    Service("Bridesmaid Draping", "Elegant styles for your special day", 600),
    Service("Pre-pleated Saree Draping", "Ready-to-wear convenience", 500),
    Service("Pressed Pleats", "Neat, long-lasting pleats", 500),
    Service("Fluffy Pleats", "Voluminous and stylish finish", 800)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        setContent { DrapeAuraTheme { CustomerHome() } }
    }
}

@Composable private fun CustomerHome() {
    var selected by remember { mutableStateOf("Home") }
    Scaffold(bottomBar = { NavigationBar { listOf("Home", "Services", "Bookings", "Wishlist", "Profile").forEach {
        NavigationBarItem(selected == it, onClick = { selected = it }, icon = { Text(it.take(1)) }, label = { Text(it) })
    } } }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text("SWATHI’S DRAPE AURA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
            item { Text(if (selected == "Home") "A beautiful drape begins here" else selected, style = MaterialTheme.typography.headlineMedium) }
            item { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Celebrate every occasion", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp)); Text("Saree draping • Pre-pleating • Styling", color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.height(12.dp)); Button(onClick = { selected = "Services" }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) { Text("Explore services", color = MaterialTheme.colorScheme.onSecondary) }
                }
            } }
            item { Text("Our services", style = MaterialTheme.typography.titleLarge) }
            items(services) { service -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Text(service.name, style = MaterialTheme.typography.titleMedium); Text(service.description, style = MaterialTheme.typography.bodySmall) }
                Text("₹${service.price}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            } } }
            item { Text("Booking advance: 20% • UPI payment is verified by our admin before confirmation.", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
