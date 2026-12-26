package com.example.secureapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.secureapp.data.entity.User

@Dao
interface UserDao {

    /** Upsert: insert-or-replace so updating the same (or a changed) PK works cleanly. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(user: User)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(users: List<User>)

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun findByUsername(username: String): User?

    @Query("SELECT * FROM users")
    suspend fun findAll(): List<User>

    @Query("SELECT COUNT(*) FROM users")
    suspend fun count(): Int

    @Query("DELETE FROM users WHERE username = :username")
    suspend fun deleteByUsername(username: String)

    @Query("DELETE FROM users")
    suspend fun deleteAll()
}
