package com.nutrilens.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 一条用户记忆。只存本机。
 * category 取值见 [com.nutrilens.engine.MemoryCategory]；status 为 active / archived。
 */
@Entity(tableName = "memory")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val content: String,
    /** 来源："chat" / "scan" / "user" */
    val source: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val mentions: Int = 1,
    val status: String = STATUS_ACTIVE
) {
    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_ARCHIVED = "archived"
    }
}
