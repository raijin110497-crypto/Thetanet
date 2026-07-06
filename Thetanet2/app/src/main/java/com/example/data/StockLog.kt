package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stock_logs")
data class StockLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val itemId: Int,
    val itemName: String,
    val changeAmount: Int, // e.g., +5, -3
    val reason: String, // e.g., "Deployment", "Restock", "Audit Adjustment"
    val timestamp: Long = System.currentTimeMillis(),
    val lengthUsed: String = "" // Custom length used for wire/cable withdrawals
)
