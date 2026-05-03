package com.dreamquick.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dreamquick.core.database.entity.UserLexiconItemEntity

@Dao
interface UserLexiconItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: UserLexiconItemEntity)

    @Update
    suspend fun update(entity: UserLexiconItemEntity)

    @Delete
    suspend fun delete(entity: UserLexiconItemEntity)

    @Query(
        """
        SELECT * FROM user_lexicon_item
        WHERE id = :id
        LIMIT 1
        """
    )
    suspend fun getById(id: String): UserLexiconItemEntity?

    @Query(
        """
        SELECT * FROM user_lexicon_item
        ORDER BY updated_at DESC, created_at DESC
        """
    )
    suspend fun listAll(): List<UserLexiconItemEntity>

    @Query(
        """
        SELECT * FROM user_lexicon_item
        WHERE enabled = 1
        ORDER BY updated_at DESC, created_at DESC
        """
    )
    suspend fun listEnabled(): List<UserLexiconItemEntity>

    @Query(
        """
        SELECT * FROM user_lexicon_item
        WHERE phrase LIKE '%' || :query || '%'
           OR aliases_text LIKE '%' || :query || '%'
        ORDER BY updated_at DESC, created_at DESC
        """
    )
    suspend fun search(query: String): List<UserLexiconItemEntity>
}
