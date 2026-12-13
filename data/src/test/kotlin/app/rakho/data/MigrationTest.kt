package app.rakho.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Opens every exported schema, migrates it to the latest version and validates the result.
 * Adding schema version N+1 without a migration makes this test fail.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val dbFile: File = ApplicationProvider.getApplicationContext<android.content.Context>().getDatabasePath("migration-test.db")

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation(),
        file = dbFile,
        driver = BundledSQLiteDriver(),
        databaseClass = RakhoDatabase::class,
    )

    @Test
    fun `every exported schema migrates to the current version`() {
        val schemaDir = File("schemas/${RakhoDatabase::class.qualifiedName}")
        val versions = schemaDir.listFiles()!!.map { it.nameWithoutExtension.toInt() }.sorted()
        assertThat(versions.last()).isEqualTo(CURRENT)
        for (v in versions) {
            dbFile.delete()
            helper.createDatabase(v).close()
            helper.runMigrationsAndValidate(CURRENT, RakhoDatabase.MIGRATIONS.toList()).close()
        }
    }

    private companion object {
        const val CURRENT = 1
    }
}
