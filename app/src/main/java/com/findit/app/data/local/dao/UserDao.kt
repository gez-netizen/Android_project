package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.findit.app.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeById(userId: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getById(userId: String): UserEntity?

    @Query("SELECT * FROM users WHERE email = :normalizedEmail LIMIT 1")
    suspend fun getByEmail(normalizedEmail: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: UserEntity): Long

    @Query(
        "UPDATE users SET fullName = :fullName, email = :email, updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :userId",
    )
    suspend fun updateProfile(
        userId: String,
        fullName: String,
        email: String,
        updatedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE users SET passwordHash = :passwordHash, updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :userId",
    )
    suspend fun updatePasswordHash(
        userId: String,
        passwordHash: String,
        updatedAtEpochMillis: Long,
    ): Int

    @Query("SELECT id FROM users WHERE passwordHash != ''")
    suspend fun getLocalOnlyUserIds(): List<String>

    @Query("DELETE FROM users WHERE id = :userId AND passwordHash = ''")
    suspend fun deleteCloudUserMirror(userId: String): Int

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteById(userId: String): Int

    @Query("UPDATE users SET email = :email, updatedAtEpochMillis = :updatedAtEpochMillis WHERE id = :userId")
    suspend fun updateEmailDirect(userId: String, email: String, updatedAtEpochMillis: Long): Int
}
