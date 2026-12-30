package com.xiaomanjun.sleepdownschedule.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

// Each coordinator serializes its own operations. Keep only the latest transaction
// per coordinator, locally in Room and deliberately outside the backup format.
@Entity(tableName = "local_commit_receipts")
data class LocalCommitReceipt(@PrimaryKey val operation: String, val token: String) {
    companion object {
        const val RESTORE = "restore"
        const val REFRESH_REVIEW = "refresh_review"
        val automaticCourseColors = LocalCommitReceipt("automatic_course_colors", "1")

        fun campusExamSyncKey(packId: String, bindingId: String, scheduleId: Int): String =
            "campus_exam_sync:$packId:$bindingId:$scheduleId"
    }
}

@Dao
interface LocalCommitReceiptDao {
    @Query("SELECT token FROM local_commit_receipts WHERE operation = :operation")
    suspend fun lastCommit(operation: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun record(receipt: LocalCommitReceipt)
}
