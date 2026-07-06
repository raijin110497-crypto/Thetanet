package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.InventoryItem
import com.example.data.InventoryRepository
import com.example.data.StockLog
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class InventoryViewModel(private val repository: InventoryRepository) : ViewModel() {

    // Filter states
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _selectedStatus = MutableStateFlow("All")
    val selectedStatus: StateFlow<String> = _selectedStatus.asStateFlow()

    // Load items
    init {
        viewModelScope.launch {
            repository.prepopulateIfNeeded()
        }
    }

    val allItems: StateFlow<List<InventoryItem>> = repository.allItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allLogs: StateFlow<List<StockLog>> = repository.allLogs
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Filtered Items Flow
    val filteredItems: StateFlow<List<InventoryItem>> = combine(
        repository.allItems,
        _searchQuery,
        _selectedCategory,
        _selectedStatus
    ) { items, query, category, status ->
        items.filter { item ->
            // Search query matches name, model number, or location
            val matchesQuery = query.isBlank() || 
                    item.name.contains(query, ignoreCase = true) ||
                    item.modelNumber.contains(query, ignoreCase = true) ||
                    item.location.contains(query, ignoreCase = true)

            // Category filter matches
            val matchesCategory = category == "All" || item.category.equals(category, ignoreCase = true)

            // Status filter matches
            val matchesStatus = when (status) {
                "All" -> true
                "Low Stock" -> item.isLowStock
                "Out of Stock" -> item.isOutOfStock
                "Healthy" -> !item.isLowStock && !item.isOutOfStock
                else -> true
            }

            matchesQuery && matchesCategory && matchesStatus
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Stats computation
    val stats: StateFlow<InventoryStats> = repository.allItems.map { items ->
        val totalItems = items.size
        val totalQuantity = items.sumOf { it.quantity }
        val lowStockCount = items.count { it.isLowStock }
        val outOfStockCount = items.count { it.isOutOfStock }
        InventoryStats(totalItems, totalQuantity, lowStockCount, outOfStockCount)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InventoryStats()
    )

    // Setters for filters
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedCategory(category: String) {
        _selectedCategory.value = category
    }

    fun setSelectedStatus(status: String) {
        _selectedStatus.value = status
    }

    // Insert Item with automatic log creation
    fun addItem(
        name: String,
        category: String,
        quantity: Int,
        lowStockThreshold: Int,
        unit: String,
        location: String,
        modelNumber: String,
        notes: String,
        cableLength: String = "",
        routerCondition: String = ""
    ) {
        viewModelScope.launch {
            val item = InventoryItem(
                name = name,
                category = category,
                quantity = quantity,
                lowStockThreshold = lowStockThreshold,
                unit = unit,
                location = location,
                modelNumber = modelNumber,
                notes = notes,
                cableLength = cableLength,
                routerCondition = routerCondition,
                lastUpdated = System.currentTimeMillis()
            )
            val newId = repository.insertItem(item)
            repository.insertLog(
                StockLog(
                    itemId = newId.toInt(),
                    itemName = name,
                    changeAmount = quantity,
                    reason = "Item Created (Initial Stock)"
                )
            )
        }
    }

    // Edit Item with automatic log generation if stock changed
    fun editItem(
        itemId: Int,
        name: String,
        category: String,
        quantity: Int,
        lowStockThreshold: Int,
        unit: String,
        location: String,
        modelNumber: String,
        notes: String,
        cableLength: String = "",
        routerCondition: String = ""
    ) {
        viewModelScope.launch {
            // Find current item to check for stock difference
            val currentItems = repository.allItems.first()
            val existingItem = currentItems.find { it.id == itemId }
            
            val item = InventoryItem(
                id = itemId,
                name = name,
                category = category,
                quantity = quantity,
                lowStockThreshold = lowStockThreshold,
                unit = unit,
                location = location,
                modelNumber = modelNumber,
                notes = notes,
                cableLength = cableLength,
                routerCondition = routerCondition,
                lastUpdated = System.currentTimeMillis()
            )
            repository.updateItem(item)

            if (existingItem != null && existingItem.quantity != quantity) {
                val difference = quantity - existingItem.quantity
                val reason = if (difference > 0) "Manual Adjustment Increase" else "Manual Adjustment Decrease"
                repository.insertLog(
                    StockLog(
                        itemId = itemId,
                        itemName = name,
                        changeAmount = difference,
                        reason = reason
                    )
                )
            }
        }
    }

    // Quick Increment or Decrement of Stock
    fun adjustStock(item: InventoryItem, changeAmount: Int, reason: String, lengthUsed: String = "") {
        viewModelScope.launch {
            val newQuantity = (item.quantity + changeAmount).coerceAtLeast(0)
            if (newQuantity == item.quantity) return@launch // no change

            val updatedItem = item.copy(
                quantity = newQuantity,
                lastUpdated = System.currentTimeMillis()
            )
            repository.updateItem(updatedItem)
            repository.insertLog(
                StockLog(
                    itemId = item.id,
                    itemName = item.name,
                    changeAmount = changeAmount,
                    reason = reason,
                    lengthUsed = lengthUsed
                )
            )
        }
    }

    // Update custom length used for a withdrawal log
    fun updateLogLength(logId: Int, length: String) {
        viewModelScope.launch {
            repository.updateLogLength(logId, length)
        }
    }

    // Delete item and its logs
    fun deleteItem(item: InventoryItem) {
        viewModelScope.launch {
            repository.deleteItem(item)
        }
    }

    // Clear all items and logs
    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
        }
    }

    // Fetch logs specifically for an item
    fun getLogsForItem(itemId: Int): Flow<List<StockLog>> {
        return repository.getLogsForItem(itemId)
    }
}

data class InventoryStats(
    val totalItems: Int = 0,
    val totalQuantity: Int = 0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0
)

class InventoryViewModelFactory(private val repository: InventoryRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(InventoryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return InventoryViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
