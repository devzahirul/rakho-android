package app.rakho.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * Local database. Schema changes must bump [version], add a migration in [MIGRATIONS] and a
 * test in RakhoDatabaseMigrationTest; exported schemas in data/schemas are reviewed in PRs.
 * Destructive fallback is never enabled: a failed migration must not erase drafts.
 */
@Database(
    entities = [ProjectEntity::class, RevisionEntity::class, SourceEntity::class, ExportJobEntity::class, SectionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class RakhoDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    abstract fun revisions(): RevisionDao
    abstract fun sources(): SourceDao
    abstract fun exports(): ExportDao

    companion object {
        const val NAME = "rakho.db"

        /** Upgrades between released schema versions, in order. */
        val MIGRATIONS: Array<androidx.room.migration.Migration> = emptyArray()

        /**
         * Uses the bundled SQLite build so every device, and the JVM tests, run the same
         * SQLite version and behaviour regardless of the vendor's system library.
         */
        fun build(builder: RoomDatabase.Builder<RakhoDatabase>): RakhoDatabase = builder
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addMigrations(*MIGRATIONS)
            .build()

        fun open(context: Context): RakhoDatabase =
            build(Room.databaseBuilder(context, RakhoDatabase::class.java, NAME))
    }
}
