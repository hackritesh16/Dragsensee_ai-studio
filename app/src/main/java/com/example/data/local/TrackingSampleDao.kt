package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackingSampleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sample: TrackingSampleEntity)

    @Query("SELECT * FROM tracking_samples ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentSamples(limit: Int = 40): Flow<List<TrackingSampleEntity>>

    @Query("SELECT COUNT(*) FROM tracking_samples")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tracking_samples WHERE enemyDetected = 1 AND crosshairDetected = 1")
    fun observeAlignedPairCount(): Flow<Int>

    @Query(
        """
        DELETE FROM tracking_samples
        WHERE id NOT IN (
            SELECT id FROM tracking_samples ORDER BY timestampMs DESC LIMIT :maxKeep
        )
        """
    )
    suspend fun pruneOldSamples(maxKeep: Int = 2000)

    @Query("DELETE FROM tracking_samples")
    suspend fun clearAll()
}
