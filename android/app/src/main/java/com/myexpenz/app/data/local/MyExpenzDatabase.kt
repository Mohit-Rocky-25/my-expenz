package com.myexpenz.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        TransactionEntity::class,
        SyncOutboxEntity::class,
        BudgetEntity::class,
        SourceConfigEntity::class,
        CustomAppEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MyExpenzDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun budgetDao(): BudgetDao
    abstract fun sourceConfigDao(): SourceConfigDao
    abstract fun customAppDao(): CustomAppDao

    companion object {
        private const val DB_NAME = "my_expenz_encrypted.db"

        @Volatile
        private var instance: MyExpenzDatabase? = null

        fun getInstance(context: Context): MyExpenzDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(context: Context): MyExpenzDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = KeystoreManager.getOrCreateDatabasePassphrase(context)
            val factory = SupportOpenHelperFactory(passphrase)
            return Room.databaseBuilder(
                context,
                MyExpenzDatabase::class.java,
                DB_NAME,
            )
                .openHelperFactory(factory)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
        }
    }
}
