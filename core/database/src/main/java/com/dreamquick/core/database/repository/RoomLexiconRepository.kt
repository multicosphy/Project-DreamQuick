package com.dreamquick.core.database.repository

import androidx.room.withTransaction
import com.dreamquick.core.common.lexicon.LexiconTextNormalizer
import com.dreamquick.core.database.dao.UserLexiconItemDao
import com.dreamquick.core.database.db.DreamDatabase
import com.dreamquick.core.database.mapper.toEntity
import com.dreamquick.core.database.mapper.toModel
import com.dreamquick.core.domain.repository.LexiconRepository
import com.dreamquick.core.model.lexicon.UserLexiconItem

class RoomLexiconRepository(
    private val database: DreamDatabase,
    private val userLexiconItemDao: UserLexiconItemDao,
) : LexiconRepository {
    override suspend fun add(item: UserLexiconItem) {
        val prepared = prepareItem(item)
        database.withTransaction {
            validateAliasConflicts(prepared)
            userLexiconItemDao.insert(prepared.toEntity())
        }
    }

    override suspend fun update(item: UserLexiconItem) {
        val existing = userLexiconItemDao.getById(item.id)
            ?: error("词条不存在，无法更新。")
        val prepared = prepareItem(
            item = item.copy(createdAt = existing.createdAt),
        )
        database.withTransaction {
            validateAliasConflicts(prepared)
            userLexiconItemDao.update(prepared.toEntity())
        }
    }

    override suspend fun delete(id: String) {
        val existing = userLexiconItemDao.getById(id) ?: return
        userLexiconItemDao.delete(existing)
    }

    override suspend fun getById(id: String): UserLexiconItem? {
        return userLexiconItemDao.getById(id)?.toModel()
    }

    override suspend fun listAll(): List<UserLexiconItem> {
        return userLexiconItemDao.listAll().map { it.toModel() }
    }

    override suspend fun listEnabled(): List<UserLexiconItem> {
        return userLexiconItemDao.listEnabled().map { it.toModel() }
    }

    override suspend fun search(query: String): List<UserLexiconItem> {
        val sanitizedQuery = LexiconTextNormalizer.sanitizeDisplayText(query)
        if (sanitizedQuery.isBlank()) {
            return listAll()
        }
        return userLexiconItemDao.search(sanitizedQuery).map { it.toModel() }
    }

    private suspend fun validateAliasConflicts(item: UserLexiconItem) {
        val incomingKeys = buildList {
            add(item.normalizedPhrase)
            addAll(item.aliases.map(LexiconTextNormalizer::normalizeKey))
        }.filter { it.isNotBlank() }
        check(incomingKeys.size == incomingKeys.toSet().size) {
            "标准词和 alias 归一化后不能重复，请修改后再保存。"
        }
        if (incomingKeys.isEmpty()) return

        val conflictItem = userLexiconItemDao.listAll()
            .map { it.toModel() }
            .firstOrNull { existing ->
                existing.id != item.id && buildList {
                    add(existing.normalizedPhrase)
                    addAll(existing.aliases.map(LexiconTextNormalizer::normalizeKey))
                }.any { key -> key.isNotBlank() && key in incomingKeys }
            }

        check(conflictItem == null) {
            "存在归一化后重复的标准词或 alias，请修改后再保存。"
        }
    }

    private fun prepareItem(item: UserLexiconItem): UserLexiconItem {
        val sanitizedPhrase = LexiconTextNormalizer.sanitizeDisplayText(item.phrase)
        check(sanitizedPhrase.isNotBlank()) {
            "标准词不能为空。"
        }
        return item.copy(
            phrase = sanitizedPhrase,
            normalizedPhrase = LexiconTextNormalizer.normalizeKey(sanitizedPhrase),
            aliases = LexiconTextNormalizer.prepareAliasesForStorage(
                phrase = sanitizedPhrase,
                aliases = item.aliases,
            ),
        )
    }
}
