package com.startinsnow.healthtracker.data.repository

import com.startinsnow.healthtracker.backup.RestoreAction
import com.startinsnow.healthtracker.backup.planRestore
import com.startinsnow.healthtracker.data.db.HealthRecord
import com.startinsnow.healthtracker.data.db.HealthRecordDao
import com.startinsnow.healthtracker.data.db.MeasureContext
import com.startinsnow.healthtracker.data.db.RecordSource
import com.startinsnow.healthtracker.data.db.RecordType
import com.startinsnow.healthtracker.data.db.SyncState
import com.startinsnow.healthtracker.ocr.PhotoStore
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.util.UUID

enum class AddOutcome { ADDED, DUPLICATE, INVALID }

/** 補照片的結果：已補上／附近的紀錄已經有照片（視為重複）／附近沒有紀錄。 */
enum class AttachOutcome { ATTACHED, HAS_PHOTO, NONE }

data class ImportResult(val inserted: Int, val skipped: Int)

data class RestoreResult(val inserted: Int, val updated: Int, val skipped: Int)

class HealthRecordRepository(private val dao: HealthRecordDao, private val db: RoomDatabase? = null) {
    /** 批次寫入合併成單一交易：全有或全無（中途失敗不留半套資料），畫面只重繪一次。 */
    private suspend fun <T> inTransaction(block: suspend () -> T): T = db?.withTransaction { block() } ?: block()

    private companion object {
        const val DUPLICATE_WINDOW_MS = 2 * 60_000L
        const val SAME_MEASUREMENT_MS = 60_000L
    }

    fun observeAll(): Flow<List<HealthRecord>> = dao.observeAll()

    /** 新增手動紀錄；驗證失敗回傳錯誤訊息，成功回傳 null。 */
    suspend fun addManual(
        type: RecordType,
        value: Double?,
        value2: Double?,
        measuredAt: Long,
        note: String,
        source: RecordSource = RecordSource.MANUAL,
        photoPath: String? = null,
        context: MeasureContext? = null,
        now: Long = System.currentTimeMillis(),
    ): String? {
        RecordValidator.validate(type, value, value2)?.let { return it }
        RecordValidator.validateTime(measuredAt, now)?.let { return it }
        dao.upsert(
            HealthRecord(
                id = UUID.randomUUID().toString(),
                type = type,
                value = value!!,
                value2 = if (type == RecordType.BLOOD_PRESSURE) value2 else null,
                measuredAt = measuredAt,
                source = source,
                note = note.trim(),
                syncState = SyncState.PENDING,
                createdAt = now,
                updatedAt = now,
                photoPath = photoPath,
                context = if (type == RecordType.BLOOD_GLUCOSE) context else null,
            )
        )
        return null
    }

    /**
     * 照片的拍攝時間前後 2 分鐘內已經有血糖紀錄、而那筆還沒有照片：把照片掛上去（數值、情境不動），
     * 回傳 ATTACHED。補上照片的紀錄標為待同步、來源改為照片辨識，雲端同步時才會一併上傳照片。
     */
    suspend fun attachPhotoIfNearby(measuredAt: Long, photoPath: String, now: Long = System.currentTimeMillis()): AttachOutcome {
        val near = dao.nearest(RecordType.BLOOD_GLUCOSE, measuredAt - DUPLICATE_WINDOW_MS, measuredAt + DUPLICATE_WINDOW_MS, measuredAt) ?: return AttachOutcome.NONE
        if (near.photoPath != null && java.io.File(near.photoPath).isFile) return AttachOutcome.HAS_PHOTO // 同一時間已有紀錄和照片：不論辨識出的數字，都不再新增
        dao.upsert(
            near.copy(
                photoPath = photoPath, source = RecordSource.OCR,
                updatedAt = maxOf(now, near.updatedAt + 1), syncState = SyncState.PENDING,
            )
        )
        return AttachOutcome.ATTACHED
    }

    /** 批次照片匯入用：數值不合理回 INVALID；±2 分鐘內已有相同數值回 DUPLICATE（不重複寫入）。 */
    suspend fun addFromPhoto(value: Double, measuredAt: Long, photoPath: String, now: Long = System.currentTimeMillis()): AddOutcome {
        if (RecordValidator.validate(RecordType.BLOOD_GLUCOSE, value, null) != null) return AddOutcome.INVALID
        if (RecordValidator.validateTime(measuredAt, now) != null) return AddOutcome.INVALID
        if (dao.countNearby(RecordType.BLOOD_GLUCOSE, value, null, measuredAt - DUPLICATE_WINDOW_MS, measuredAt + DUPLICATE_WINDOW_MS) > 0) {
            return AddOutcome.DUPLICATE
        }
        val err = addManual(RecordType.BLOOD_GLUCOSE, value, null, measuredAt, "", RecordSource.OCR, photoPath, null, now)
        return if (err == null) AddOutcome.ADDED else AddOutcome.INVALID
    }

    /**
     * 修改既有紀錄（數值、測量時間、備註）。類型、來源與照片不變。
     * 更新時間一定比原本大，並標為待同步，雲端與其他裝置才會以這次修改為準。
     */
    suspend fun update(
        id: String,
        value: Double?,
        value2: Double?,
        measuredAt: Long,
        note: String,
        context: MeasureContext? = null,
        now: Long = System.currentTimeMillis(),
    ): String? {
        val existing = dao.get(id) ?: return "找不到這筆紀錄"
        if (existing.deletedAt != null) return "這筆紀錄已被刪除"
        RecordValidator.validate(existing.type, value, value2)?.let { return it }
        RecordValidator.validateTime(measuredAt, now)?.let { return it }
        dao.upsert(
            existing.copy(
                value = value!!,
                value2 = if (existing.type == RecordType.BLOOD_PRESSURE) value2 else null,
                measuredAt = measuredAt,
                note = note.trim(),
                context = if (existing.type == RecordType.BLOOD_GLUCOSE) context else null,
                syncState = SyncState.PENDING,
                updatedAt = maxOf(now, existing.updatedAt + 1),
            )
        )
        return null
    }

    /** 批次匯入（Health Connect／CSV）。id 是確定性的，所以重複匯入、或匯入使用者已刪除的紀錄都不會重複出現。 */
    /**
     * 米家畫面讀取專用：同一類型在同一次量測時間（前後 1 分鐘）已經有紀錄，就不再收。
     * 同一次量測不會有兩個不同的體重；第二筆幾乎一定是畫面變動時的誤讀（例如把 BMI 當體重）。
     */
    suspend fun importMijiaReading(records: List<HealthRecord>): ImportResult {
        return inTransaction {
            var inserted = 0
            for (r in records) {
                val near = dao.nearest(r.type, r.measuredAt - SAME_MEASUREMENT_MS, r.measuredAt + SAME_MEASUREMENT_MS, r.measuredAt)
                if (near == null && dao.insertIgnore(r) != -1L) inserted++
            }
            ImportResult(inserted = inserted, skipped = records.size - inserted)
        }
    }

    suspend fun importRecords(records: List<HealthRecord>): ImportResult {
        return inTransaction {
        var inserted = 0
        for (r in records) {
            // 不同來源（米家畫面、Health Connect、CSV）可能是同一次量測：同類型、同數值、時間差 2 分鐘內視為重複。
            val duplicate = dao.countNearby(r.type, r.value, r.value2, r.measuredAt - DUPLICATE_WINDOW_MS, r.measuredAt + DUPLICATE_WINDOW_MS) > 0
            if (!duplicate && dao.insertIgnore(r) != -1L) inserted++
        }
        ImportResult(inserted = inserted, skipped = records.size - inserted)
        }
    }

    suspend fun allForBackup(): List<HealthRecord> = dao.all()

    /** 還原備份：新增沒有的、較新的覆蓋舊的、其餘略過。還原的資料一律標為待同步。 */
    suspend fun restore(incoming: List<HealthRecord>): RestoreResult {
        return inTransaction {
        var inserted = 0
        var updated = 0
        var skipped = 0
        for (r in incoming) {
            val existing = dao.get(r.id)
            when (planRestore(existing, r)) {
                RestoreAction.INSERT -> { dao.upsert(r); inserted++ }
                RestoreAction.UPDATE -> { dao.upsert(r.copy(photoPath = existing?.photoPath)); updated++ }
                RestoreAction.SKIP -> skipped++
            }
        }
        RestoreResult(inserted, updated, skipped)
        }
    }

    /** 軟刪除並一併刪掉原始照片檔（同步端只需要知道刪除事件，不需要照片）。updatedAt 必須嚴格遞增，避免 LWW 同步忽略刪除。 */
    suspend fun delete(id: String, now: Long = System.currentTimeMillis()) {
        val existing = dao.get(id)
        existing?.photoPath?.let { PhotoStore.delete(it) }
        val updatedAt = maxOf(now, (existing?.updatedAt ?: 0L) + 1)
        dao.softDelete(id, deletedAt = now, updatedAt = updatedAt)
    }
}
