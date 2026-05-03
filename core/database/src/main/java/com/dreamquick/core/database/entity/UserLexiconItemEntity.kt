package com.dreamquick.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "user_lexicon_item",
    indices = [
        Index(value = ["normalized_phrase"]),
        Index(value = ["enabled"]),
        Index(value = ["updated_at"]),
    ],
)
data class UserLexiconItemEntity(
    @PrimaryKey
    val id: String,
    val phrase: String,
    @ColumnInfo(name = "normalized_phrase")
    val normalizedPhrase: String,
    @ColumnInfo(name = "aliases_text")
    val aliasesText: String,
    val category: String,
    val enabled: Boolean,
    val weight: Float,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
