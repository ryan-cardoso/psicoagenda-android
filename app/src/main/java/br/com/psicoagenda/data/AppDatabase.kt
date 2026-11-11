package br.com.psicoagenda.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import br.com.psicoagenda.security.SecureVault
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [
    PatientEntity::class, AppointmentEntity::class, PaymentEntity::class, TimeBlockEntity::class,
    ClinicalNoteEntity::class, ClinicalRevisionEntity::class, DocumentEntity::class, WaitlistEntity::class,
    AuditEventEntity::class, MonthlyClosingEntity::class, SyncBaselineEntity::class
], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        // Atualização compatível do banco 1 para 2: NUNCA apagar registros clínicos.
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_baselines ADD COLUMN fingerprint TEXT NOT NULL DEFAULT ''")
            }
        }
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: run {
                System.loadLibrary("sqlcipher")
                val passphrase = SecureVault.sessionPassphrase()
                try {
                    Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "psicoagenda.db")
                        .openHelperFactory(SupportOpenHelperFactory(passphrase.clone(), null, false))
                        .addMigrations(MIGRATION_1_2)
                        .build().also { INSTANCE = it }
                } finally { passphrase.fill(0) }
            }
        }
        fun lockAndClose() { synchronized(this) { INSTANCE?.close(); INSTANCE = null; SecureVault.lock() } }
    }
}
