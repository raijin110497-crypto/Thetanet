package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import android.net.Uri
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppDatabase
import com.example.data.InventoryItem
import com.example.data.InventoryRepository
import com.example.data.StockLog
import com.example.ui.InventoryViewModel
import com.example.ui.InventoryViewModelFactory
import com.example.ui.theme.MyApplicationTheme
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var isDarkMode by remember { mutableStateOf(true) }
            MyApplicationTheme(darkTheme = isDarkMode) {
                val context = LocalContext.current
                val db = remember { AppDatabase.getDatabase(context) }
                val repository = remember { InventoryRepository(db.inventoryDao()) }
                val inventoryViewModel: InventoryViewModel = viewModel(
                    factory = InventoryViewModelFactory(repository)
                )

                InventoryApp(
                    viewModel = inventoryViewModel,
                    isDarkMode = isDarkMode,
                    onToggleTheme = { isDarkMode = it }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryApp(
    viewModel: InventoryViewModel,
    isDarkMode: Boolean,
    onToggleTheme: (Boolean) -> Unit
) {
    val items by viewModel.filteredItems.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedStatus by viewModel.selectedStatus.collectAsStateWithLifecycle()
    val allItems by viewModel.allItems.collectAsStateWithLifecycle()
    val allLogs by viewModel.allLogs.collectAsStateWithLifecycle()

    val context = LocalContext.current

    // Launcher to save CSV items
    val saveInventoryCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val csvContent = generateInventoryCsv(allItems)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csvContent.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Inventory exported successfully!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Launcher to save CSV logs
    val saveLogsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val csvContent = generateLogsCsv(allLogs)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csvContent.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Ledger history exported successfully!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Launcher to save DB backup
    val saveDbBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            val success = exportDatabase(context, uri)
            if (success) {
                Toast.makeText(context, "Database backup exported successfully!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Backup export failed!", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Launcher to load DB backup
    val loadDbBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val success = importDatabase(context, uri)
            if (success) {
                Toast.makeText(context, "Database backup imported successfully! Recreating...", Toast.LENGTH_SHORT).show()
                (context as? android.app.Activity)?.recreate()
            } else {
                Toast.makeText(context, "Backup import failed! Make sure it is a valid backup file.", Toast.LENGTH_LONG).show()
            }
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var itemToEdit by remember { mutableStateOf<InventoryItem?>(null) }
    var selectedItemForDetails by remember { mutableStateOf<InventoryItem?>(null) }
    var showClearAllConfirmation by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) } // 0: Dashboard, 1: Cable Tracker, 2: Settings

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { 
                        itemToEdit = null
                        showAddDialog = true 
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .testTag("add_item_fab")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add supply item")
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                modifier = Modifier.testTag("bottom_nav_bar")
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(imageVector = Icons.Default.Inventory, contentDescription = "Dashboard") },
                    label = { Text("Dashboard") },
                    modifier = Modifier.testTag("tab_dashboard")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(imageVector = Icons.Default.SettingsEthernet, contentDescription = "Cable Tracker") },
                    label = { Text("Cable Tracker") },
                    modifier = Modifier.testTag("tab_cable_tracker")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    modifier = Modifier.testTag("tab_settings")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Sleek Branded Header with Gradient Brush and Theme Toggle
            HeaderSection(
                isDarkMode = isDarkMode,
                onToggleTheme = onToggleTheme,
                onClearAllClick = { showClearAllConfirmation = true }
            )

            if (selectedTab == 0) {
                // Dashboard Statistics
                StatsSection(
                    totalItems = stats.totalItems,
                    lowStockCount = stats.lowStockCount,
                    outOfStockCount = stats.outOfStockCount,
                    onSelectStatus = { viewModel.setSelectedStatus(it) },
                    currentSelectedStatus = selectedStatus
                )

                // Search and Filters Section (No Categories)
                FilterSection(
                    searchQuery = searchQuery,
                    onSearchChange = { viewModel.setSearchQuery(it) },
                    selectedStatus = selectedStatus,
                    onStatusChange = { viewModel.setSelectedStatus(it) }
                )

                // Dynamic Alerts Header for low supplies
                if (stats.lowStockCount > 0 || stats.outOfStockCount > 0) {
                    LowStockAlertBanner(
                        lowCount = stats.lowStockCount,
                        outCount = stats.outOfStockCount
                    )
                }

                // Scrollable List of Internet Supplies
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                
                Box(modifier = Modifier.weight(1f)) {
                    if (items.isEmpty()) {
                        EmptyStateView(
                            hasQuery = searchQuery.isNotEmpty() || selectedStatus != "All",
                            onClearFilters = {
                                viewModel.setSearchQuery("")
                                viewModel.setSelectedStatus("All")
                            }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(items, key = { it.id }) { item ->
                                InventoryItemCard(
                                    item = item,
                                    onClick = { selectedItemForDetails = item }
                                )
                            }
                        }
                    }
                }
            } else if (selectedTab == 1) {
                Box(modifier = Modifier.weight(1f)) {
                    CableTrackerScreen(
                        allItems = allItems,
                        allLogs = allLogs,
                        viewModel = viewModel,
                        innerPadding = innerPadding
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    SettingsScreen(
                        allItems = allItems,
                        allLogs = allLogs,
                        onExportInventory = { saveInventoryCsvLauncher.launch("inventory_export.csv") },
                        onExportLogs = { saveLogsCsvLauncher.launch("transaction_ledger_export.csv") },
                        onExportDb = { saveDbBackupLauncher.launch("netstock_backup.db") },
                        onImportDb = { loadDbBackupLauncher.launch(arrayOf("application/octet-stream", "*/*")) }
                    )
                }
            }
        }
    }

    // Modal Dialog / Bottom Sheet for Adding & Editing Item
    if (showAddDialog || itemToEdit != null) {
        AddEditItemDialog(
            item = itemToEdit,
            viewModel = viewModel,
            onDismiss = {
                showAddDialog = false
                itemToEdit = null
            }
        )
    }

    if (showClearAllConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirmation = false },
            title = { Text("Clear All Data") },
            text = { Text("Are you sure you want to permanently delete all inventory items and stock logs? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllData()
                        showClearAllConfirmation = false
                    },
                    modifier = Modifier.testTag("confirm_clear_all_button")
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Modal Bottom Sheet for Item Details, Stock Logs, and Quick Adjustments
    selectedItemForDetails?.let { item ->
        // Observe current up-to-date item from stream
        val allItemsStream by viewModel.allItems.collectAsStateWithLifecycle()
        val currentItem = allItemsStream.find { it.id == item.id } ?: item

        ItemDetailsSheet(
            item = currentItem,
            viewModel = viewModel,
            onDismiss = { selectedItemForDetails = null },
            onEditClick = {
                selectedItemForDetails = null
                itemToEdit = currentItem
            }
        )
    }
}

@Composable
fun HeaderSection(
    isDarkMode: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onClearAllClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary)
            .padding(vertical = 14.dp, horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = "Router Logo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column {
                    Text(
                        text = "Thetanet",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        text = "Inventory System",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Clear All Button
                IconButton(
                    onClick = onClearAllClick,
                    modifier = Modifier
                        .size(34.dp)
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.15f), CircleShape)
                        .testTag("clear_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear All Data",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Darkmode and Lightmode pill function
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                // Light mode pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (!isDarkMode) MaterialTheme.colorScheme.onPrimary else Color.Transparent)
                        .clickable { onToggleTheme(false) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LightMode,
                            contentDescription = "Light Mode",
                            tint = if (!isDarkMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Light",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isDarkMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                        )
                    }
                }

                // Dark mode pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isDarkMode) MaterialTheme.colorScheme.onPrimary else Color.Transparent)
                        .clickable { onToggleTheme(true) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DarkMode,
                            contentDescription = "Dark Mode",
                            tint = if (isDarkMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Dark",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDarkMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
fun StatsSection(
    totalItems: Int,
    lowStockCount: Int,
    outOfStockCount: Int,
    onSelectStatus: (String) -> Unit,
    currentSelectedStatus: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Total Card
        StatCard(
            title = "Total Supplies",
            value = totalItems.toString(),
            icon = Icons.Default.Inventory,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            isSelected = currentSelectedStatus == "All",
            onClick = { onSelectStatus("All") },
            modifier = Modifier.weight(1f)
        )

        // Low Stock Card
        val lowColor = if (lowStockCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
        val lowBg = if (lowStockCount > 0) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        StatCard(
            title = "Low Supply",
            value = lowStockCount.toString(),
            icon = Icons.Default.Warning,
            containerColor = lowBg,
            contentColor = lowColor,
            isSelected = currentSelectedStatus == "Low Stock",
            onClick = { onSelectStatus("Low Stock") },
            modifier = Modifier.weight(1f)
        )

        // Out of Stock Card
        val outColor = if (outOfStockCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        val outBg = if (outOfStockCount > 0) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        StatCard(
            title = "Out of Stock",
            value = outOfStockCount.toString(),
            icon = Icons.Default.Error,
            containerColor = outBg,
            contentColor = outColor,
            isSelected = currentSelectedStatus == "Out of Stock",
            onClick = { onSelectStatus("Out of Stock") },
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderStroke = if (isSelected) {
        CardDefaults.outlinedCardBorder().copy(width = 2.dp, brush = SolidColor(MaterialTheme.colorScheme.primary))
    } else {
        null
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        border = borderStroke,
        modifier = modifier
            .height(84.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor.copy(alpha = 0.75f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = contentColor.copy(alpha = 0.8f)
                )
            }
            Text(
                text = value,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor,
                lineHeight = 28.sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSection(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedStatus: String,
    onStatusChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Search TextField
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search supply name, location, or model...", fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Icon") },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_bar")
        )
    }
}

@Composable
fun LowStockAlertBanner(lowCount: Int, outCount: Int) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.NotificationImportant,
                contentDescription = "Supply Alert",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                val alertText = buildString {
                    if (outCount > 0) {
                        append("$outCount item${if (outCount > 1) "s are" else " is"} OUT OF STOCK! ")
                    }
                    if (lowCount > 0) {
                        append("$lowCount supply item${if (lowCount > 1) "s are" else " is"} critically low.")
                    }
                }
                Text(
                    text = "SUPPLY LEVEL WARNING",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = alertText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
fun InventoryItemCard(
    item: InventoryItem,
    onClick: () -> Unit
) {
    ElevatedCard(
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("item_card_${item.id}"),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Elegant unified Representative Icon Box
            Box(
                modifier = Modifier
                    .size(46.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Inventory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Main Info
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.modelNumber.isNotEmpty()) {
                        Text(
                            text = item.modelNumber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    if (item.location.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = item.location,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    // Category Badge
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val catIcon = when (item.category) {
                                "Routers" -> Icons.Default.Router
                                "Cables" -> Icons.Default.SettingsEthernet
                                "Switches" -> Icons.Default.Hub
                                "Connectors" -> Icons.Default.Power
                                "Tools" -> Icons.Default.Build
                                else -> Icons.Default.Category
                            }
                            Icon(
                                imageVector = catIcon,
                                contentDescription = null,
                                modifier = Modifier.size(10.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = item.category,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Cable/FOC Size/Length Badge
                    if (item.cableLength.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Straighten,
                                    contentDescription = null,
                                    modifier = Modifier.size(10.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = item.cableLength,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    // Router Condition Badge
                    if (item.category == "Routers" && item.routerCondition.isNotEmpty()) {
                        val condColor = when (item.routerCondition) {
                            "New" -> Color(0xFF008B5E) // Brand Green
                            "Old" -> Color(0xFF7A8580) // Grey
                            "Recondition" -> Color(0xFF0288D1) // Blue
                            "Damaged" -> Color(0xFFD32F2F) // Red
                            "Reject" -> Color(0xFFE65100) // Orange
                            else -> MaterialTheme.colorScheme.secondary
                        }
                        Box(
                            modifier = Modifier
                                .background(condColor.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.routerCondition.uppercase(),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = condColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Stock level visualizer
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.quantity.toString(),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (item.isOutOfStock) {
                            MaterialTheme.colorScheme.error
                        } else if (item.isLowStock) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = item.unit,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.alignByBaseline()
                    )
                }

                if (item.isOutOfStock) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "OUT OF STOCK",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                } else if (item.isLowStock) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "LOW SUPPLY",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(hasQuery: Boolean, onClearFilters: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Elegant image illustration generated previously
            Image(
                painter = painterResource(id = R.drawable.img_empty_inventory),
                contentDescription = "Empty Inventory Shelf",
                modifier = Modifier
                    .size(200.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )

            Text(
                text = if (hasQuery) "No supplies match your filters" else "No supplies in warehouse yet",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = if (hasQuery) {
                    "Try revising your search text or status filter options."
                } else {
                    "Get started by adding your first batch of networking supplies!"
                },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            if (hasQuery) {
                Button(
                    onClick = onClearFilters,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Clear All Filters", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditItemDialog(
    item: InventoryItem?,
    viewModel: InventoryViewModel,
    onDismiss: () -> Unit
) {
    val isEdit = item != null
    
    var name by remember { mutableStateOf(item?.name ?: "") }
    var modelNumber by remember { mutableStateOf(item?.modelNumber ?: "") }
    var category by remember { mutableStateOf(item?.category ?: "Other") }
    var cableLength by remember { mutableStateOf(item?.cableLength ?: "") }
    var routerCondition by remember { mutableStateOf(item?.routerCondition ?: "") }
    var quantityStr by remember { mutableStateOf(item?.quantity?.toString() ?: "") }
    var thresholdStr by remember { mutableStateOf(item?.lowStockThreshold?.toString() ?: "5") }
    var unit by remember { mutableStateOf(item?.unit ?: "pcs") }
    var location by remember { mutableStateOf(item?.location ?: "") }
    var notes by remember { mutableStateOf(item?.notes ?: "") }

    var nameError by remember { mutableStateOf(false) }
    var quantityError by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .wrapContentHeight()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isEdit) "Edit Inventory Item" else "Add Internet Supply Item",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                HorizontalDivider()

                // Form Inputs
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = it.isBlank()
                    },
                    label = { Text("Item Name * (e.g. Cat6 RJ45 Crimp Connectors)") },
                    isError = nameError,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_name")
                )

                OutlinedTextField(
                    value = modelNumber,
                    onValueChange = { modelNumber = it },
                    label = { Text("Model / Part #") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_model")
                )

                // Category Dropdown Selection
                var categoryExpanded by remember { mutableStateOf(false) }
                val categories = listOf("Routers", "Cables", "Switches", "Connectors", "Tools", "Other")
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Item Category *") },
                        trailingIcon = {
                            IconButton(onClick = { categoryExpanded = true }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Category")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { categoryExpanded = true }
                    )
                    DropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false },
                        modifier = Modifier.fillMaxWidth(0.95f)
                    ) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    category = cat
                                    categoryExpanded = false
                                    if (cat == "Routers" && routerCondition.isEmpty()) {
                                        routerCondition = "New"
                                    }
                                }
                            )
                        }
                    }
                }

                // Conditional size or length of wire/patch cord/splitter/fiber optic cable or FOC
                val isCableOrFoc = category == "Cables" || category == "Connectors" || category == "Other" ||
                        name.contains("cable", ignoreCase = true) || name.contains("foc", ignoreCase = true) ||
                        name.contains("splitter", ignoreCase = true) || name.contains("cord", ignoreCase = true) ||
                        name.contains("wire", ignoreCase = true)

                if (isCableOrFoc) {
                    OutlinedTextField(
                        value = cableLength,
                        onValueChange = { cableLength = it },
                        label = { Text("Size / Length (e.g., 3m, 100ft, 1:2 Splitter, FOC 2 Core)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_cable_length")
                    )
                }

                // Router category / condition options
                if (category == "Routers") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Router Category / Condition",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val conditions = listOf("New", "Old", "Recondition", "Damaged", "Reject")
                            conditions.forEach { cond ->
                                val isSelected = routerCondition == cond
                                val bg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                val tc = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .clickable { routerCondition = cond }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cond,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tc
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = quantityStr,
                        onValueChange = {
                            quantityStr = it
                            quantityError = it.toIntOrNull() == null
                        },
                        label = { Text("Initial Stock *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = quantityError,
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_quantity")
                    )

                    OutlinedTextField(
                        value = thresholdStr,
                        onValueChange = { thresholdStr = it },
                        label = { Text("Min Alert Lvl") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.0f)
                            .testTag("input_threshold")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Stock Unit (e.g., pcs, box)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_unit")
                    )

                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Storage Loc. (e.g. Shelf B-4)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("input_location")
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes & Description") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            nameError = name.isBlank()
                            val qty = quantityStr.toIntOrNull()
                            quantityError = qty == null

                            if (!nameError && !quantityError && qty != null) {
                                val thresh = thresholdStr.toIntOrNull() ?: 5
                                if (isEdit) {
                                    viewModel.editItem(
                                        itemId = item!!.id,
                                        name = name,
                                        category = category,
                                        quantity = qty,
                                        lowStockThreshold = thresh,
                                        unit = unit,
                                        location = location,
                                        modelNumber = modelNumber,
                                        notes = notes,
                                        cableLength = cableLength,
                                        routerCondition = routerCondition
                                    )
                                } else {
                                    viewModel.addItem(
                                        name = name,
                                        category = category,
                                        quantity = qty,
                                        lowStockThreshold = thresh,
                                        unit = unit,
                                        location = location,
                                        modelNumber = modelNumber,
                                        notes = notes,
                                        cableLength = cableLength,
                                        routerCondition = routerCondition
                                    )
                                }
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("save_button")
                    ) {
                        Text(if (isEdit) "Save Changes" else "Add Item")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailsSheet(
    item: InventoryItem,
    viewModel: InventoryViewModel,
    onDismiss: () -> Unit,
    onEditClick: () -> Unit
) {
    val logs by viewModel.getLogsForItem(item.id).collectAsStateWithLifecycle(initialValue = emptyList())
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Quick adjustment states
    var isAdjustingStock by remember { mutableStateOf(false) }
    var adjustAmount by remember { mutableStateOf("") }
    var selectedReason by remember { mutableStateOf("Manual Adjustment") }
    var adjustError by remember { mutableStateOf(false) }
    var pendingQuantityChange by remember(item.id) { mutableStateOf(0) }

    val isCable = item.category == "Cables" || item.cableLength.isNotEmpty() ||
                  item.name.contains("cable", ignoreCase = true) || item.name.contains("foc", ignoreCase = true) ||
                  item.name.contains("splitter", ignoreCase = true) || item.name.contains("cord", ignoreCase = true) ||
                  item.name.contains("wire", ignoreCase = true)
    var quickLengthUsedInput by remember { mutableStateOf("") }
    var detailedLengthUsedInput by remember { mutableStateOf("") }
    var logToEditLength by remember { mutableStateOf<StockLog?>(null) }
    var editLengthValue by remember { mutableStateOf("") }

    val focusManager = LocalFocusManager.current
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sheet Title & Basic Indicators
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = item.name,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Model: ${item.modelNumber.ifEmpty { "N/A" }} • Location: ${item.location.ifEmpty { "Unspecified" }}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_details_button")
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close details")
                }
            }

            HorizontalDivider()

            // Stock Details Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Stock Card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.isOutOfStock) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                        } else if (item.isLowStock) {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("STOCK LEVEL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        if (pendingQuantityChange != 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text("${item.quantity}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${item.quantity + pendingQuantityChange} ${item.unit}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (pendingQuantityChange > 0) Color(0xFF81C784) else MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            Text("${item.quantity} ${item.unit}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                // Alert Threshold Card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("ALERT THRESHOLD", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("≤ ${item.lowStockThreshold} ${item.unit}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Specs / Location Row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("Category: ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(150.dp))
                    Text(item.category, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }
                if (item.cableLength.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Size / Length: ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(150.dp))
                        Text(item.cableLength, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (item.category == "Routers" && item.routerCondition.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Router Condition: ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(150.dp))
                        Text(item.routerCondition, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("Warehouse Location: ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(150.dp))
                    Text(item.location.ifEmpty { "Not specified" }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("Last Stock Audit: ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(150.dp))
                    val date = Date(item.lastUpdated)
                    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    Text(sdf.format(date), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                if (item.notes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Description / Notes:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.notes, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 2.dp))
                }
            }

            // Quick Stock Adjustments Form
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick Stock Adjustments",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Increment / Decrement Fast Action row
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (item.quantity + pendingQuantityChange > 0) {
                                    pendingQuantityChange--
                                }
                            },
                            enabled = (item.quantity + pendingQuantityChange > 0),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("quick_decrement_button")
                        ) {
                            Text("-1 Unit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                pendingQuantityChange++
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("quick_increment_button")
                        ) {
                            Text("+1 Unit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (pendingQuantityChange != 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Pending Quick Change",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "New level: ${item.quantity + pendingQuantityChange} ${item.unit} (${if (pendingQuantityChange > 0) "+$pendingQuantityChange" else pendingQuantityChange})",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        pendingQuantityChange = 0
                                        quickLengthUsedInput = ""
                                    },
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Discard", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = {
                                        viewModel.adjustStock(
                                            item = item,
                                            changeAmount = pendingQuantityChange,
                                            reason = if (pendingQuantityChange > 0) "Quick Restock (+$pendingQuantityChange)" else "Quick Deployment ($pendingQuantityChange)",
                                            lengthUsed = if (pendingQuantityChange < 0) quickLengthUsedInput else ""
                                        )
                                        pendingQuantityChange = 0
                                        quickLengthUsedInput = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .testTag("save_quick_adjustment_button")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (pendingQuantityChange < 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = quickLengthUsedInput,
                                onValueChange = { quickLengthUsedInput = it },
                                label = { Text(if (isCable) "Length Used (e.g., 20m, 50ft)" else "Pieces Used (e.g., 5 pcs)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Detailed Adjust Form
                if (!isAdjustingStock) {
                    TextButton(
                        onClick = { isAdjustingStock = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Advanced Stock Level Adjustment & Audit", fontSize = 13.sp)
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = adjustAmount,
                                onValueChange = {
                                    adjustAmount = it
                                    adjustError = it.toIntOrNull() == null
                                },
                                label = { Text("Adjustment qty (e.g. 10 or -3)") },
                                isError = adjustError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )

                            // Predefined Reason selector
                            var reasonExpanded by remember { mutableStateOf(false) }
                            val reasons = listOf("Monthly Restock", "New Installation", "Field Maintenance", "Faulty Replacement", "Physical Audit Correct")
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = selectedReason,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Reason") },
                                    trailingIcon = {
                                        IconButton(onClick = { reasonExpanded = true }) {
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                        }
                                    },
                                    modifier = Modifier.clickable { reasonExpanded = true }
                                )
                                DropdownMenu(
                                    expanded = reasonExpanded,
                                    onDismissRequest = { reasonExpanded = false }
                                ) {
                                    reasons.forEach { res ->
                                        DropdownMenuItem(
                                            text = { Text(res) },
                                            onClick = {
                                                selectedReason = res
                                                reasonExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if ((adjustAmount.toIntOrNull() ?: 0) < 0) {
                            OutlinedTextField(
                                value = detailedLengthUsedInput,
                                onValueChange = { detailedLengthUsedInput = it },
                                label = { Text(if (isCable) "Length Used (e.g., 25m, 100ft)" else "Pieces Used (e.g., 5 pcs)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { 
                                isAdjustingStock = false 
                                detailedLengthUsedInput = ""
                            }) {
                                Text("Cancel")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val amount = adjustAmount.toIntOrNull()
                                    if (amount != null) {
                                        viewModel.adjustStock(
                                            item = item, 
                                            changeAmount = amount, 
                                            reason = selectedReason, 
                                            lengthUsed = if (amount < 0) detailedLengthUsedInput else ""
                                        )
                                        adjustAmount = ""
                                        detailedLengthUsedInput = ""
                                        isAdjustingStock = false
                                        adjustError = false
                                    } else {
                                        adjustError = true
                                    }
                                }
                            ) {
                                Text("Apply Change")
                            }
                        }
                    }
                }
            }

            // Historical Logs / Ledger Section
            Text(
                text = "Transaction History & Ledger",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )

            if (logs.isEmpty()) {
                Text(
                    text = "No stock transactions recorded.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(logs) { log ->
                            StockLogItemRow(
                                log = log,
                                onEditLength = {
                                    logToEditLength = it
                                    editLengthValue = it.lengthUsed
                                }
                            )
                        }
                    }
                }
            }

            if (logToEditLength != null) {
                val currentLog = logToEditLength!!
                val isLogCable = currentLog.itemName.contains("cable", ignoreCase = true) ||
                                 currentLog.itemName.contains("foc", ignoreCase = true) ||
                                 currentLog.itemName.contains("splitter", ignoreCase = true) ||
                                 currentLog.itemName.contains("cord", ignoreCase = true) ||
                                 currentLog.itemName.contains("wire", ignoreCase = true)
                AlertDialog(
                    onDismissRequest = { logToEditLength = null },
                    title = { Text(if (isLogCable) "Edit Length Used" else "Edit Pieces Used") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (isLogCable) "Specify the exact length of wire/cable used for this withdrawal record."
                                else "Specify the exact number of pieces used for this withdrawal record.",
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = editLengthValue,
                                onValueChange = { editLengthValue = it },
                                label = { Text(if (isLogCable) "Length Used (e.g., 25m, 100ft)" else "Pieces Used (e.g., 5 pcs, 10 units)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                logToEditLength?.let { log ->
                                    viewModel.updateLogLength(log.id, editLengthValue)
                                }
                                logToEditLength = null
                            }
                        ) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { logToEditLength = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            // Edit & Delete Action Panel
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("edit_item_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Modify Details")
                }

                Button(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_item_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove Supply")
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove Supply Item?") },
            text = { Text("Are you absolutely sure you want to delete '${item.name}' and all of its associated stock history records? This process is irreversible.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteItem(item)
                        showDeleteConfirm = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun StockLogItemRow(
    log: StockLog,
    onEditLength: ((StockLog) -> Unit)? = null
) {
    val isIncrease = log.changeAmount >= 0
    val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
    val formattedDate = sdf.format(Date(log.timestamp))

    val logIsCable = log.itemName.contains("cable", ignoreCase = true) || 
                     log.itemName.contains("foc", ignoreCase = true) || 
                     log.itemName.contains("splitter", ignoreCase = true) || 
                     log.itemName.contains("cord", ignoreCase = true) || 
                     log.itemName.contains("wire", ignoreCase = true)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Increment vs Decrement Indicator Arrow
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isIncrease) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isIncrease) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                contentDescription = null,
                tint = if (isIncrease) Color(0xFF2E7D32) else Color(0xFFC62828),
                modifier = Modifier.size(16.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = log.reason,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formattedDate,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                if (log.lengthUsed.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (logIsCable) "Length: ${log.lengthUsed}" else "Pcs: ${log.lengthUsed}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isIncrease && onEditLength != null) {
                IconButton(
                    onClick = { onEditLength(log) },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (logIsCable) "Edit length used" else "Edit pieces used",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Text(
                text = if (isIncrease) "+${log.changeAmount}" else "${log.changeAmount}",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isIncrease) Color(0xFF2E7D32) else Color(0xFFC62828)
            )
        }
    }
}

// Data class to store parsed length
data class ParsedLength(val value: Double, val unit: String)

fun parseCableLength(lengthStr: String): ParsedLength? {
    try {
        if (lengthStr.isBlank()) return null
        val regex = """([\d.]+)""".toRegex()
        val match = regex.find(lengthStr) ?: return null
        val numericVal = match.value.toDoubleOrNull() ?: return null
        
        // Extract unit from the rest of the string
        val afterNum = lengthStr.substring(match.range.last + 1).trim()
        val unit = afterNum.takeWhile { it.isLetter() }.lowercase()
        val finalUnit = if (unit.isEmpty()) "m" else unit
        return ParsedLength(numericVal, finalUnit)
    } catch (e: Exception) {
        return null
    }
}

@Composable
fun CableTrackerSection(
    allItems: List<InventoryItem>,
    allLogs: List<StockLog>
) {
    var isExpanded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) } // 0: In Stock, 1: Withdrawals

    // Filter cable items
    val cableItems = allItems.filter { item ->
        item.category == "Cables" || item.cableLength.isNotEmpty() ||
        item.name.contains("cable", ignoreCase = true) || item.name.contains("foc", ignoreCase = true) ||
        item.name.contains("splitter", ignoreCase = true) || item.name.contains("cord", ignoreCase = true) ||
        item.name.contains("wire", ignoreCase = true)
    }

    // Filter cable withdrawal logs (withdrawals from stock)
    val cableLogs = allLogs.filter { log ->
        val matchingItem = allItems.find { it.id == log.itemId }
        val isCable = matchingItem != null && (
            matchingItem.category == "Cables" || matchingItem.cableLength.isNotEmpty() ||
            matchingItem.name.contains("cable", ignoreCase = true) || matchingItem.name.contains("foc", ignoreCase = true) ||
            matchingItem.name.contains("splitter", ignoreCase = true) || matchingItem.name.contains("cord", ignoreCase = true) ||
            matchingItem.name.contains("wire", ignoreCase = true)
        ) || log.itemName.contains("cable", ignoreCase = true) || log.itemName.contains("foc", ignoreCase = true) ||
             log.itemName.contains("splitter", ignoreCase = true) || log.itemName.contains("cord", ignoreCase = true) ||
             log.itemName.contains("wire", ignoreCase = true)
        isCable && log.changeAmount < 0
    }

    // Summary strings for collapsed state
    val totalInStockString = cableItems.mapNotNull { item ->
        val parsed = parseCableLength(item.cableLength)
        if (parsed != null) parsed.value * item.quantity to parsed.unit else null
    }.groupBy { it.second }
     .map { (unit, list) -> "${list.sumOf { it.first }.toInt()}$unit" }
     .joinToString(", ")
     .ifEmpty { "0m" }

    val totalWithdrawnString = cableLogs.mapNotNull { log ->
        val matchingItem = allItems.find { it.id == log.itemId }
        val parsed = parseCableLength(matchingItem?.cableLength ?: "")
        if (parsed != null) {
            val qty = kotlin.math.abs(log.changeAmount)
            qty * parsed.value to parsed.unit
        } else null
    }.groupBy { it.second }
     .map { (unit, list) -> "${list.sumOf { it.first }.toInt()}$unit" }
     .joinToString(", ")
     .ifEmpty { "0m" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("cable_tracker_card"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header Row (Clickable to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsEthernet,
                        contentDescription = "Cable Tracker",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Cable & FOC Wire Tracker",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isExpanded) {
                        // Small preview of current totals
                        Text(
                            text = "Stock: $totalInStockString | Out: $totalWithdrawnString",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(12.dp))

                // Segmented Tab Switched
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (activeTab == 0) MaterialTheme.colorScheme.secondary else Color.Transparent)
                            .clickable { activeTab = 0 }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "In Stock ($totalInStockString)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeTab == 0) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (activeTab == 1) MaterialTheme.colorScheme.secondary else Color.Transparent)
                            .clickable { activeTab = 1 }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Withdrawn ($totalWithdrawnString)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeTab == 1) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tab Content List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeTab == 0) {
                        if (cableItems.isEmpty()) {
                            Text(
                                text = "No cable or wire items currently in stock.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            cableItems.forEach { item ->
                                val parsed = parseCableLength(item.cableLength)
                                val totalLenStr = if (parsed != null) {
                                    "${(parsed.value * item.quantity).toInt()}${parsed.unit}"
                                } else {
                                    "Unspecified length"
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Qty: ${item.quantity} ${item.unit} | Unit length: ${item.cableLength.ifEmpty { "N/A" }}",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = totalLenStr,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        if (cableLogs.isEmpty()) {
                            Text(
                                text = "No records of cable withdrawals yet.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                            cableLogs.forEach { log ->
                                val matchingItem = allItems.find { it.id == log.itemId }
                                val parsed = parseCableLength(matchingItem?.cableLength ?: "")
                                val withdrawnQty = kotlin.math.abs(log.changeAmount)
                                val totalWithdrawnLenStr = if (parsed != null) {
                                    "${(parsed.value * withdrawnQty).toInt()}${parsed.unit}"
                                } else {
                                    "$withdrawnQty unit(s)"
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = log.itemName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Withdrawn: $withdrawnQty unit(s) (${log.reason})",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = sdf.format(Date(log.timestamp)),
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "-$totalWithdrawnLenStr",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.error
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
fun CableTrackerScreen(
    allItems: List<InventoryItem>,
    allLogs: List<StockLog>,
    viewModel: InventoryViewModel,
    innerPadding: PaddingValues
) {
    var activeTab by remember { mutableStateOf(0) } // 0: Cable Stock, 1: Withdrawal History
    var logToEditLength by remember { mutableStateOf<StockLog?>(null) }
    var editLengthValue by remember { mutableStateOf("") }

    // Filter cable items
    val cableItems = allItems.filter { item ->
        item.category == "Cables" || item.cableLength.isNotEmpty() ||
        item.name.contains("cable", ignoreCase = true) || item.name.contains("foc", ignoreCase = true) ||
        item.name.contains("splitter", ignoreCase = true) || item.name.contains("cord", ignoreCase = true) ||
        item.name.contains("wire", ignoreCase = true)
    }

    // Filter cable logs (withdrawals of cables)
    val cableLogs = allLogs.filter { log ->
        val matchingItem = allItems.find { it.id == log.itemId }
        val isCable = matchingItem != null && (
            matchingItem.category == "Cables" || matchingItem.cableLength.isNotEmpty() ||
            matchingItem.name.contains("cable", ignoreCase = true) || matchingItem.name.contains("foc", ignoreCase = true) ||
            matchingItem.name.contains("splitter", ignoreCase = true) || matchingItem.name.contains("cord", ignoreCase = true) ||
            matchingItem.name.contains("wire", ignoreCase = true)
        ) || log.itemName.contains("cable", ignoreCase = true) || log.itemName.contains("foc", ignoreCase = true) ||
             log.itemName.contains("splitter", ignoreCase = true) || log.itemName.contains("cord", ignoreCase = true) ||
             log.itemName.contains("wire", ignoreCase = true)
        isCable && log.changeAmount < 0
    }

    // Summary strings
    val totalInStockString = cableItems.mapNotNull { item ->
        val parsed = parseCableLength(item.cableLength)
        if (parsed != null) parsed.value * item.quantity to parsed.unit else null
    }.groupBy { it.second }
     .map { (unit, list) -> "${list.sumOf { it.first }.toInt()}$unit" }
     .joinToString(", ")
     .ifEmpty { "0m" }

    val totalWithdrawnString = cableLogs.mapNotNull { log ->
        val matchingItem = allItems.find { it.id == log.itemId }
        val parsed = parseCableLength(matchingItem?.cableLength ?: "")
        if (parsed != null) {
            val qty = kotlin.math.abs(log.changeAmount)
            qty * parsed.value to parsed.unit
        } else if (log.lengthUsed.isNotEmpty()) {
            val parsedLog = parseCableLength(log.lengthUsed)
            if (parsedLog != null) parsedLog.value to parsedLog.unit else null
        } else null
    }.groupBy { it.second }
     .map { (unit, list) -> "${list.sumOf { it.first }.toInt()}$unit" }
     .joinToString(", ")
     .ifEmpty { "0m" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section Title
        Text(
            text = "Cable & FOC Wire Tracker",
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Stats Overview Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Total in Stock", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(totalInStockString, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Total Withdrawn", fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(totalWithdrawnString, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Segmented Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (activeTab == 0) MaterialTheme.colorScheme.secondary else Color.Transparent)
                    .clickable { activeTab = 0 }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Cable Stock (${cableItems.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activeTab == 0) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (activeTab == 1) MaterialTheme.colorScheme.secondary else Color.Transparent)
                    .clickable { activeTab = 1 }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Withdrawals (${cableLogs.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activeTab == 1) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Content
        if (activeTab == 0) {
            if (cableItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No Cable/Wire supplies found in stock.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cableItems.forEach { item ->
                        val parsed = parseCableLength(item.cableLength)
                        val totalLenStr = if (parsed != null) {
                            "${(parsed.value * item.quantity).toInt()}${parsed.unit}"
                        } else {
                            "Unspecified"
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "Qty: ${item.quantity} ${item.unit} | Unit Length: ${item.cableLength.ifEmpty { "N/A" }}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.location.isNotEmpty()) {
                                        Text("Loc: ${item.location}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        totalLenStr,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (cableLogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No recent cable withdrawals recorded.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cableLogs.forEach { log ->
                        val matchingItem = allItems.find { it.id == log.itemId }
                        val parsed = parseCableLength(matchingItem?.cableLength ?: "")
                        val withdrawnQty = kotlin.math.abs(log.changeAmount)
                        val totalWithdrawnLenStr = if (log.lengthUsed.isNotEmpty()) {
                            log.lengthUsed
                        } else if (parsed != null) {
                            "${(parsed.value * withdrawnQty).toInt()}${parsed.unit}"
                        } else {
                            "$withdrawnQty unit(s)"
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.itemName, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("Withdrawn: $withdrawnQty unit(s) (${log.reason})", fontSize = 11.sp)
                                    Text(sdf.format(Date(log.timestamp)), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                                    
                                    if (log.lengthUsed.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                "Length Used: ${log.lengthUsed}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            logToEditLength = log
                                            editLengthValue = log.lengthUsed.ifEmpty {
                                                if (parsed != null) "${(parsed.value * withdrawnQty).toInt()}${parsed.unit}" else ""
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit length used",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "-$totalWithdrawnLenStr",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.error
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

    if (logToEditLength != null) {
        AlertDialog(
            onDismissRequest = { logToEditLength = null },
            title = { Text("Edit Length Used") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Specify the exact length of wire/cable used for this withdrawal record.", fontSize = 13.sp)
                    OutlinedTextField(
                        value = editLengthValue,
                        onValueChange = { editLengthValue = it },
                        label = { Text("Length Used (e.g., 25m, 100ft)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        logToEditLength?.let { log ->
                            viewModel.updateLogLength(log.id, editLengthValue)
                        }
                        logToEditLength = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { logToEditLength = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

fun generateInventoryCsv(items: List<InventoryItem>): String {
    val sb = StringBuilder()
    sb.append("ID,Name,Category,Quantity,Unit,Location,Low Stock Threshold,Model Number,Router Condition,Notes,Cable Length,Last Updated\n")
    for (item in items) {
        val notesEscaped = item.notes.replace("\"", "\"\"")
        val nameEscaped = item.name.replace("\"", "\"\"")
        val categoryEscaped = item.category.replace("\"", "\"\"")
        val locationEscaped = item.location.replace("\"", "\"\"")
        val modelEscaped = item.modelNumber.replace("\"", "\"\"")
        val conditionEscaped = item.routerCondition.replace("\"", "\"\"")
        sb.append("${item.id},")
          .append("\"$nameEscaped\",")
          .append("\"$categoryEscaped\",")
          .append("${item.quantity},")
          .append("\"${item.unit}\",")
          .append("\"$locationEscaped\",")
          .append("${item.lowStockThreshold},")
          .append("\"$modelEscaped\",")
          .append("\"$conditionEscaped\",")
          .append("\"$notesEscaped\",")
          .append("\"${item.cableLength}\",")
          .append("${item.lastUpdated}\n")
    }
    return sb.toString()
}

fun generateLogsCsv(logs: List<StockLog>): String {
    val sb = StringBuilder()
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    sb.append("Log ID,Item ID,Item Name,Change Amount,Reason,Timestamp,Formatted Date,Detail/Length/Pcs Used\n")
    for (log in logs) {
        val nameEscaped = log.itemName.replace("\"", "\"\"")
        val reasonEscaped = log.reason.replace("\"", "\"\"")
        val lengthEscaped = log.lengthUsed.replace("\"", "\"\"")
        val dateStr = sdf.format(Date(log.timestamp))
        sb.append("${log.id},")
          .append("${log.itemId},")
          .append("\"$nameEscaped\",")
          .append("${log.changeAmount},")
          .append("\"$reasonEscaped\",")
          .append("${log.timestamp},")
          .append("\"$dateStr\",")
          .append("\"$lengthEscaped\"\n")
    }
    return sb.toString()
}

fun exportDatabase(context: Context, destUri: Uri): Boolean {
    return try {
        // Force full checkpoint
        val db = AppDatabase.getDatabase(context)
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        
        val dbFile = context.getDatabasePath("netstock_database")
        if (dbFile.exists()) {
            context.contentResolver.openOutputStream(destUri)?.use { outStream ->
                java.io.FileInputStream(dbFile).use { inStream ->
                    inStream.copyTo(outStream)
                }
            }
            true
        } else {
            false
        }
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

fun importDatabase(context: Context, srcUri: Uri): Boolean {
    return try {
        // First close the active database to release all file locks
        val db = AppDatabase.getDatabase(context)
        db.close()
        
        val dbFile = context.getDatabasePath("netstock_database")
        val dbShm = context.getDatabasePath("netstock_database-shm")
        val dbWal = context.getDatabasePath("netstock_database-wal")
        
        // Delete existing SHM and WAL files to avoid corrupting the imported DB state
        if (dbShm.exists()) dbShm.delete()
        if (dbWal.exists()) dbWal.delete()
        
        // Copy the backup file to the database location
        context.contentResolver.openInputStream(srcUri)?.use { inStream ->
            java.io.FileOutputStream(dbFile).use { outStream ->
                inStream?.copyTo(outStream)
            }
        }
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

@Composable
fun SettingsScreen(
    allItems: List<InventoryItem>,
    allLogs: List<StockLog>,
    onExportInventory: () -> Unit,
    onExportLogs: () -> Unit,
    onExportDb: () -> Unit,
    onImportDb: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Page Title
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = "Backup & Export Settings",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Stats summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Total Supplies", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${allItems.size} items", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .width(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Column {
                    Text("Transaction Records", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${allLogs.size} logs", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        // Section 1: CSV Export
        Text(
            text = "Excel & CSV Export",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Export active supply stock levels or historic transaction ledgers to Excel-compatible CSV files.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportInventory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_inventory_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Supplies", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onExportLogs,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_logs_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(imageVector = Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Ledger", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Section 2: Database backup & restore
        Text(
            text = "Database Backup & Restore",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Backup your entire local database file (including all supplies, quantities, categories, custom cable lengths, and ledger history) to a secure backup file. You can restore this backup anytime.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportDb,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_db_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(imageVector = Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup DB", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onImportDb,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_db_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(imageVector = Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore DB", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Warning",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "WARNING: Restoring a database file will completely overwrite your current supply stock level and historical ledger records with the backup data.",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}



