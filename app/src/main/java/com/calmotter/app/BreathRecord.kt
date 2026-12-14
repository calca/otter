package com.calmotter.app

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Un respiro di "Un respiro prima" (specs/breath-before/), per la Cronologia:
 * quando e com'è andata, mai quale app (deciso con l'utente il 2026-12-14).
 * Tabella "breaths", dalla versione 6 del database.
 */
@Entity(tableName = "breaths")
data class BreathRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMs: Long,
    /** Uno di [BreathOutcome]. */
    val outcome: String,
)

/** Com'è finito un respiro: colonna `outcome` di [BreathRecord]. */
object BreathOutcome {
    /** "Lascia stare", indietro, o uscita verso un'altra app o la Home. */
    const val LET_GO = "let_go"
    /** "Apri": l'app si è aperta lo stesso. */
    const val OPENED = "opened"
    /** "Pausa di 10 minuti". */
    const val PAUSED = "paused"
}

@Dao
interface BreathRecordDao {
    @Query("SELECT * FROM breaths ORDER BY timeMs DESC")
    fun getAll(): List<BreathRecord>

    @Insert
    fun insert(record: BreathRecord): Long

    @Query("DELETE FROM breaths")
    fun clear()
}
