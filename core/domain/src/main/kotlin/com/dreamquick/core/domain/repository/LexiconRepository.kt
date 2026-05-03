package com.dreamquick.core.domain.repository

import com.dreamquick.core.model.lexicon.UserLexiconItem

interface LexiconRepository {
    suspend fun add(item: UserLexiconItem)

    suspend fun update(item: UserLexiconItem)

    suspend fun delete(id: String)

    suspend fun getById(id: String): UserLexiconItem?

    suspend fun listAll(): List<UserLexiconItem>

    suspend fun listEnabled(): List<UserLexiconItem>

    suspend fun search(query: String): List<UserLexiconItem>
}
