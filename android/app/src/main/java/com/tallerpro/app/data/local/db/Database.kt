package com.tallerpro.app.data.local.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// Caché local (Room): el catálogo de herramientas y de materiales se puede consultar sin conexión.

@Entity(tableName = "tools")
data class ToolEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val code: String,
    val description: String?,
    val status: String,
    val holderName: String?,
    val dueAtEpochMs: Long?,
)

@Entity(tableName = "materials")
data class MaterialEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val unit: String,
    val stock: Double,
    val minStock: Double,
    val unitCost: Double,
    val lowStock: Boolean,
)

@Dao
interface ToolDao {
    @Query("SELECT * FROM tools ORDER BY name") fun observeAll(): Flow<List<ToolEntity>>
    @Upsert suspend fun upsert(items: List<ToolEntity>)
    @Query("DELETE FROM tools WHERE id = :id") suspend fun delete(id: Int)
    @Query("DELETE FROM tools") suspend fun clear()

    /** Reemplaza todo el catálogo en una transacción: nunca se ve la tabla a medias. */
    @Transaction suspend fun replaceAll(items: List<ToolEntity>) { clear(); upsert(items) }
}

@Dao
interface MaterialDao {
    @Query("SELECT * FROM materials ORDER BY name") fun observeAll(): Flow<List<MaterialEntity>>
    @Upsert suspend fun upsert(items: List<MaterialEntity>)
    @Query("UPDATE materials SET stock = :stock, lowStock = (:stock < minStock) WHERE id = :id") suspend fun updateStock(id: Int, stock: Double)
    @Query("DELETE FROM materials") suspend fun clear()

    @Transaction suspend fun replaceAll(items: List<MaterialEntity>) { clear(); upsert(items) }
}

@Database(entities = [ToolEntity::class, MaterialEntity::class], version = 1, exportSchema = false)
abstract class TallerDatabase : RoomDatabase() {
    abstract fun toolDao(): ToolDao
    abstract fun materialDao(): MaterialDao
}
