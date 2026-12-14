package com.swathisdrapeaura.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swathisdrapeaura.designsystem.DrapeAuraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { DrapeAuraTheme { AdminHome() } } }
}

@Composable private fun AdminHome() {
    var tab by remember { mutableStateOf("Dashboard") }
    Scaffold(bottomBar = { NavigationBar { listOf("Dashboard", "Bookings", "Payments", "Slots", "Services").forEach {
        NavigationBarItem(tab == it, { tab = it }, icon = { Text(it.take(1)) }, label = { Text(it) })
    } } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("SWATHI’S DRAPE AURA", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(tab, style = MaterialTheme.typography.headlineMedium)
            Text("Business management", style = MaterialTheme.typography.bodyMedium)
            if (tab == "Dashboard") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Metric("Today’s bookings", "—", Modifier.weight(1f)); Metric("Pending payments", "—", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Metric("This week revenue", "—", Modifier.weight(1f)); Metric("Customers", "—", Modifier.weight(1f))
                }
                Text("Connect Firebase to load live business data. Admin access must be granted by a trusted operator.")
            } else {
                Text("$tab management workspace", style = MaterialTheme.typography.titleLarge)
                Text("This module is scaffolded for secure Firebase-backed operations. No customer-side status or payment verification is trusted.")
            }
        }
    }
}

@Composable private fun Metric(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) { Column(Modifier.padding(16.dp)) { Text(title, style = MaterialTheme.typography.bodySmall); Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary) } }
}
