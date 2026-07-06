package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "inventory_items")
data class InventoryItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val category: String,
    val quantity: Int,
    val lowStockThreshold: Int,
    val unit: String = "pcs",
    val location: String = "",
    val modelNumber: String = "",
    val notes: String = "",
    val cableLength: String = "",
    val routerCondition: String = "",
    val lastUpdated: Long = System.currentTimeMillis()
) {
    val isLowStock: Boolean
        get() = quantity <= lowStockThreshold && quantity > 0

    val isOutOfStock: Boolean
        get() = quantity <= 0
}
