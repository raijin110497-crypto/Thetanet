package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {
    @Query("SELECT * FROM inventory_items ORDER BY name ASC")
    fun getAllItems(): Flow<List<InventoryItem>>

    @Query("SELECT * FROM inventory_items WHERE id = :id")
    fun getItemById(id: Int): Flow<InventoryItem?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: InventoryItem): Long

    @Update
    suspend fun updateItem(item: InventoryItem)

    @Delete
    suspend fun deleteItem(item: InventoryItem)

    @Query("DELETE FROM inventory_items WHERE id = :id")
    suspend fun deleteItemById(id: Int)

    // Stock logs operations
    @Query("SELECT * FROM stock_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<StockLog>>

    @Query("SELECT * FROM stock_logs WHERE itemId = :itemId ORDER BY timestamp DESC")
    fun getLogsForItem(itemId: Int): Flow<List<StockLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: StockLog)

    @Query("DELETE FROM stock_logs WHERE itemId = :itemId")
    suspend fun deleteLogsForItem(itemId: Int)

    @Query("UPDATE stock_logs SET lengthUsed = :length WHERE id = :logId")
    suspend fun updateLogLength(logId: Int, length: String)

    @Query("DELETE FROM inventory_items")
    suspend fun deleteAllItems()

    @Query("DELETE FROM stock_logs")
    suspend fun deleteAllLogs()
}
