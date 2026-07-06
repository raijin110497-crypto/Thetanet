package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class InventoryRepository(private val inventoryDao: InventoryDao) {

    val allItems: Flow<List<InventoryItem>> = inventoryDao.getAllItems()
    val allLogs: Flow<List<StockLog>> = inventoryDao.getAllLogs()

    fun getItemById(id: Int): Flow<InventoryItem?> {
        return inventoryDao.getItemById(id)
    }

    fun getLogsForItem(itemId: Int): Flow<List<StockLog>> {
        return inventoryDao.getLogsForItem(itemId)
    }

    suspend fun insertItem(item: InventoryItem): Long {
        return inventoryDao.insertItem(item)
    }

    suspend fun updateItem(item: InventoryItem) {
        inventoryDao.updateItem(item)
    }

    suspend fun deleteItem(item: InventoryItem) {
        // First delete associated logs
        inventoryDao.deleteLogsForItem(item.id)
        inventoryDao.deleteItem(item)
    }

    suspend fun deleteItemById(id: Int) {
        inventoryDao.deleteLogsForItem(id)
        inventoryDao.deleteItemById(id)
    }

    suspend fun insertLog(log: StockLog) {
        inventoryDao.insertLog(log)
    }

    suspend fun updateLogLength(logId: Int, length: String) {
        inventoryDao.updateLogLength(logId, length)
    }

    suspend fun prepopulateIfNeeded() {
        // No-op to keep database clean and empty by default
    }

    suspend fun clearAllData() {
        inventoryDao.deleteAllItems()
        inventoryDao.deleteAllLogs()
    }
}
