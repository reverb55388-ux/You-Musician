package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores multiple authorized Telegram channels configured by the user.
 * Never stores Telegram Bot Tokens — verification always flows through the HTTPS backend proxy.
 */
@Entity(tableName = "telegram_channels")
data class TelegramChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val channelUrl: String,
    val handle: String = "",
    val isPrivate: Boolean = false,
    val isVerified: Boolean = false,
    val botIsAdmin: Boolean = false,
    val trackCount: Int = 0,
    val lastSyncedAt: String = "",
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
