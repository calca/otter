package com.calmotter.app

import android.content.Context

/**
 * Persiste la cronologia delle sessioni tramite Room (tabella "sessions").
 * Le sessioni sono ordinate dalla più recente.
 */
class SessionHistoryManager internal constructor(context: Context) {

    private val dao = CalmOtterDatabase.getInstance(context).sessionRecordDao()
    private val breathDao = CalmOtterDatabase.getInstance(context).breathRecordDao()

    fun getAll(): List<SessionRecord> = dao.getAll()

    /** Inserisce la sessione e ne restituisce l'id. */
    fun add(record: SessionRecord): Long = dao.insert(record)

    /** Aggiorna una riga già scritta: il giro di onde cresce un'onda alla volta. */
    fun update(record: SessionRecord) = dao.update(record)

    fun byId(id: Long): SessionRecord? = dao.byId(id)

    /** Salva la risposta del momento di chiusura (specs/closing-moment/). */
    fun saveReflection(id: Long, mood: Int?, note: String) = dao.updateReflection(id, mood, note)

    /** I respiri di "Un respiro prima", dal più recente (tabella "breaths"). */
    fun breaths(): List<BreathRecord> = breathDao.getAll()

    fun addBreath(outcome: String, at: Long = System.currentTimeMillis()) {
        breathDao.insert(BreathRecord(timeMs = at, outcome = outcome))
    }

    /** "Cancella cronologia": pause e respiri. */
    fun clear() {
        dao.clear()
        breathDao.clear()
    }


    companion object {
        /** L'istanza dell'app: vive in [AppGraph], una per Application (vedi CalmOtterApplication). */
        fun getInstance(context: Context): SessionHistoryManager = context.appGraph.sessionHistoryManager
    }
}
