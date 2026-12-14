package com.xiaomanjun.sleepdownschedule.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity

@Dao
interface WidgetAppearanceDao {
    @Query("SELECT * FROM widget_appearances ORDER BY variant, appWidgetId")
    fun observeAll(): Flow<List<WidgetAppearanceEntity>>

    @Query("SELECT * FROM widget_appearances ORDER BY variant, appWidgetId")
    suspend fun getAll(): List<WidgetAppearanceEntity>

    @Query("SELECT * FROM widget_appearances WHERE variant=:variant AND appWidgetId=:appWidgetId LIMIT 1")
    suspend fun get(variant: String, appWidgetId: Int): WidgetAppearanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(value: WidgetAppearanceEntity)

    @Query("DELETE FROM widget_appearances WHERE variant=:variant AND appWidgetId=:appWidgetId")
    suspend fun delete(variant: String, appWidgetId: Int)

    @Query("DELETE FROM widget_appearances WHERE variant=:variant AND appWidgetId != 0 AND appWidgetId NOT IN (:activeIds)")
    suspend fun deleteStale(variant: String, activeIds: List<Int>)

    @Query("DELETE FROM widget_appearances")
    suspend fun deleteAll()
}
