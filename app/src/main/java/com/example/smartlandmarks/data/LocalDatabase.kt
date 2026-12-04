package com.example.smartlandmarks.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface LandmarkDao {
    @Query("SELECT * FROM landmarks ORDER BY title") fun observe(): Flow<List<Landmark>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<Landmark>)
    @Query("DELETE FROM landmarks") suspend fun clear()
    @Query("DELETE FROM landmarks WHERE id = :id") suspend fun remove(id: Long)
    @Query("SELECT * FROM trash ORDER BY title") fun observeTrash(): Flow<List<DeletedLandmark>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTrash(item: DeletedLandmark)
    @Query("DELETE FROM trash WHERE id = :id") suspend fun removeTrash(id: Long)
    @Query("DELETE FROM trash WHERE id IN (:activeIds)") suspend fun reconcileTrash(activeIds: List<Long>)
}
@Dao
interface VisitDao {
    @Query("SELECT * FROM visits ORDER BY time DESC") fun observe(): Flow<List<Visit>>
    @Query("SELECT * FROM visits WHERE localId = :id") suspend fun get(id: Long): Visit?
    @Query("SELECT localId FROM visits WHERE status IN ('queued','pending')") suspend fun unfinished(): List<Long>
    @Insert suspend fun insert(visit: Visit): Long
    @Update suspend fun update(visit: Visit)
}
@Database(entities = [Landmark::class, DeletedLandmark::class, Visit::class], version = 1, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun landmarks(): LandmarkDao
    abstract fun visits(): VisitDao
    companion object {
        fun open(context: Context) = Room.databaseBuilder(context.applicationContext,
            LocalDatabase::class.java, "smart-landmarks.db").build()
    }
}
