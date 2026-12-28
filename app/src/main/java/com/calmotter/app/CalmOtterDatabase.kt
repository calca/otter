package com.calmotter.app

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// exportSchema = true (TODO.md "1.4"): prima non lasciava alcuna traccia
// verificabile dello schema effettivo di ciascuna versione — un'entità
// cambiata senza bump di versione o senza la migrazione giusta non veniva
// segnalata da nessuna parte finché non si rompeva su un device reale con
// dati vecchi. Da ora KSP scrive uno snapshot JSON per versione in
// app/schemas/ (vedi `room.schemaLocation` in app/build.gradle.kts),
// committato: cambiare un'entità senza aggiornare versione+migrazione fa
// fallire la build al prossimo giro. Le versioni 1 e 2 restano senza
// snapshot — non sono mai state esportate quando questa opzione era ancora
// `false`, e non sono ricostruibili a ritroso da qui: quello che si può
// verificare ora in avanti a ogni nuova versione parte da questa.
@Database(entities = [SessionRecord::class, BreathRecord::class], version = 7, exportSchema = true)
abstract class CalmOtterDatabase : RoomDatabase() {
    abstract fun sessionRecordDao(): SessionRecordDao
    abstract fun breathRecordDao(): BreathRecordDao

    companion object {
        // v1 → v2: aggiunge SessionRecord.isGroupSession (specs/group-pause/).
        // DEFAULT 0 dà `false` a tutte le righe già esistenti — nessuna
        // sessione registrata prima di questa versione era di gruppo, quindi
        // è anche il valore corretto, non solo un placeholder.
        //
        // `internal`, non `private`: CalmOtterDatabaseMigrationTest le
        // esercita direttamente contro un file .db seminato a mano con lo
        // schema v1 (vedi TODO.md "1.4" — niente snapshot JSON storico da
        // cui generare questo test con MigrationTestHelper, quindi si passa
        // dalla stessa Room.databaseBuilder() + addMigrations() usata in
        // produzione, che valida comunque lo schema risultante alla stessa
        // maniera).
        @VisibleForTesting
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN isGroupSession INTEGER NOT NULL DEFAULT 0")
            }
        }

        // v2 → v3: aggiunge SessionRecord.companions. DEFAULT '' è il valore
        // corretto e non un ripiego: nessuna riga precedente poteva conoscere
        // i nomi dei partecipanti, perché non viaggiavano oltre la lobby.
        @VisibleForTesting
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN companions TEXT NOT NULL DEFAULT ''")
            }
        }

        // v3 → v4: quattro colonne in una migrazione sola, perché nate insieme
        // (specs/closing-moment/design.md, "Shared migration"):
        // - activityId: l'attività proposta in una pausa di gruppo, 0 = nessuna;
        // - mood/note: il momento di chiusura, null/"" = nessuna risposta;
        // - endReason: come è finita la pausa. Le righe precedenti sanno solo
        //   se è finita da sé o no, quindi diventano "natural" o "password":
        //   l'unico altro modo di uscire prima (il rilascio NFC) era raro e
        //   non distinguibile a posteriori.
        @VisibleForTesting
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN activityId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sessions ADD COLUMN mood INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sessions ADD COLUMN endReason TEXT NOT NULL DEFAULT 'unknown'")
                db.execSQL(
                    "UPDATE sessions SET endReason = " +
                        "CASE WHEN completedNaturally = 1 THEN 'natural' ELSE 'password' END"
                )
            }
        }

        // Versione 5 (specs/breath-before/): origin, da dove è partita la
        // pausa. Le righe precedenti non lo sanno e restano vuote: nessuna
        // poteva essere nata da "Un respiro prima".
        @VisibleForTesting
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN origin TEXT NOT NULL DEFAULT ''")
            }
        }

        // Versione 6 (specs/breath-before/): i respiri in Cronologia, una
        // tabella nuova e vuota. Nessun respiro precedente era registrato.
        @VisibleForTesting
        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `breaths` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timeMs` INTEGER NOT NULL, `outcome` TEXT NOT NULL)"
                )
            }
        }

        // Versione 7 (specs/waves/): i giri di onde. Le righe precedenti non lo erano: 0.
        @VisibleForTesting
        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN waves INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sessions ADD COLUMN wavesDone INTEGER NOT NULL DEFAULT 0")
            }
        }

        @VisibleForTesting
        internal val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)

        /** L'istanza dell'app: vive in [AppGraph], una per Application (vedi CalmOtterApplication). */
        fun getInstance(context: Context): CalmOtterDatabase = context.appGraph.database

        internal fun create(context: Context): CalmOtterDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CalmOtterDatabase::class.java,
                "calm_otter.db"
            )
                // Dataset locale piccolo (poche sessioni al giorno) e chiamato
                // in modo sincrono da BroadcastReceiver senza coroutine scope:
                // query sul main thread accettabili qui.
                .allowMainThreadQueries()
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}
