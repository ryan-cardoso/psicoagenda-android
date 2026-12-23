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
    PatientEntity::class, AppointmentEntity::class, PaymentEntity::class, ExpenseEntity::class,
    TimeBlockEntity::class, ClinicalNoteEntity::class, ClinicalRevisionEntity::class,
    DocumentEntity::class, WaitlistEntity::class, AuditEventEntity::class,
    MonthlyClosingEntity::class, SyncBaselineEntity::class
], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        // Atualização compatível do banco 1 para 2: NUNCA apagar registros clínicos.
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_baselines ADD COLUMN fingerprint TEXT NOT NULL DEFAULT ''")
            }
        }
        // Banco 2 para 3: acrescenta despesas do consultório sem tocar em outros dados.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `expenses` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, " +
                        "`category` TEXT NOT NULL, `memo` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_date` ON `expenses` (`date`)")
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
                        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                        .build().also { INSTANCE = it }
                } finally { passphrase.fill(0) }
            }
        }
        fun lockAndClose() { synchronized(this) { INSTANCE?.close(); INSTANCE = null; SecureVault.lock() } }
    }
}
