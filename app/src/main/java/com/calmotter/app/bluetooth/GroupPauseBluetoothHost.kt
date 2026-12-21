package com.calmotter.app.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.calmotter.app.GROUP_PAUSE_PROTOCOL_VERSION
import com.calmotter.app.ignoringErrors
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Lato host della lobby dal vivo (Fase 2, vedi specs/group-pause/design.md):
 * accetta connessioni RFCOMM da uno o più joiner, tiene la lista dei nomi
 * dichiarati via HELLO, e infine trasmette la ricetta finale a tutti prima
 * di chiudere. Istanza singola per visita alla schermata di lobby (creata
 * con `remember { }`, distrutta in `DisposableEffect`'s `onDispose` via
 * [stop]) — non un singleton `getInstance()` come i manager applicativi
 * (SessionManager e simili): questo stato è vivo solo mentre la lobby è a
 * schermo, stesso ciclo di vita del binding camera di `QrScannerView`.
 *
 * Chi chiama [start]/[stop] deve aver già verificato
 * `hasGroupPauseBluetoothPermissions()` — da qui i `@SuppressLint
 * ("MissingPermission")`: senza quel controllo a monte queste chiamate
 * lancerebbero `SecurityException` su Android 12+.
 */
class GroupPauseBluetoothHost(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var serverSocket: BluetoothServerSocket? = null
    private val sockets = mutableListOf<BluetoothSocket>()
    private var originalAdapterName: String? = null

    /** Nomi dichiarati dai partecipanti collegati finora — osservabile direttamente da Compose. */
    val participantNames = mutableStateListOf<String>()

    private var lobbyHostName: String = ""
    private var lobbyDurationMinutes: Int = 0
    private var lobbyActivityId: Int = 0

    /**
     * Aggiorna la durata annunciata ai partecipanti che si collegano da qui
     * in avanti — l'host può cambiarla nella lobby stessa (vedi
     * [GroupPauseBluetoothLobbyHostScreen]) senza dover riavviare
     * [start]/[stop]. Chi si è già collegato prima del cambio ha letto il
     * valore precedente nel proprio `LobbyInfo` (un solo messaggio, subito
     * dopo l'HELLO — vedi `GroupPauseBluetoothProtocol.kt`) e non lo
     * aggiorna: la durata *effettiva* della sessione è comunque quella
     * dell'ultima ricetta trasmessa a fine lobby, questo valore è solo
     * l'anteprima mostrata a chi deve ancora decidere se unirsi.
     */
    fun updateDuration(durationMinutes: Int) {
        updateLobby(durationMinutes, lobbyActivityId)
    }

    /**
     * Aggiorna durata e attività proposta (specs/together-activity/) e le
     * rimanda subito a chi è già collegato, così chi aspetta in lobby vede
     * la proposta cambiare insieme all'host. Un invio fallito su un singolo
     * socket non conta: la ricetta finale, a "Iniziamo", è comunque quella
     * che decide.
     */
    fun updateLobby(durationMinutes: Int, activityId: Int) {
        lobbyDurationMinutes = durationMinutes
        lobbyActivityId = activityId
        if (lobbyHostName.isEmpty()) return
        val line = formatLobbyInfo(lobbyHostName, durationMinutes, activityId)
        val connected = synchronized(sockets) { sockets.toList() }
        if (connected.isEmpty()) return
        scope.launch {
            for (socket in connected) ignoringErrors { writeLine(socket.outputStream, line) }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(lobbyMarkerName: String, hostName: String, durationMinutes: Int, activityId: Int = 0) {
        // Memorizzati perché acceptSocket() gira per ogni partecipante, molto
        // dopo questa chiamata, e deve poterli rispedire a ciascuno.
        lobbyHostName = hostName
        lobbyDurationMinutes = durationMinutes
        lobbyActivityId = activityId
        val adapter = bluetoothAdapterOrNull(context) ?: return
        originalAdapterName = adapter.name
        adapter.name = lobbyMarkerName
        scope.launch {
            try {
                val server = adapter.listenUsingInsecureRfcommWithServiceRecord(
                    lobbyMarkerName,
                    GROUP_PAUSE_SERVICE_UUID,
                )
                serverSocket = server
                while (true) {
                    val socket = server.accept() ?: break
                    acceptSocket(socket)
                }
            } catch (e: IOException) {
                // Socket del server chiuso da stop()/broadcastRecipeAndClose(), o radio
                // spenta a metà — nessun retry automatico: la schermata mostra lo stato
                // corrente tramite `participantNames`, non serve altra segnalazione qui.
            }
        }
    }

    private fun acceptSocket(socket: BluetoothSocket) {
        scope.launch {
            try {
                val line = readLine(socket.inputStream)
                val hello = line?.let(::parseGroupPauseBtMessage) as? GroupPauseBtMessage.Hello
                if (hello == null) {
                    ignoringErrors { socket.close() }
                    return@launch
                }
                // Un'altra versione dell'app: glielo si dice e si chiude,
                // invece di scambiare messaggi che l'altro capirebbe male.
                if (hello.version != GROUP_PAUSE_PROTOCOL_VERSION) {
                    ignoringErrors { writeLine(socket.outputStream, formatVersionMismatch()) }
                    ignoringErrors { socket.close() }
                    return@launch
                }
                synchronized(sockets) { sockets.add(socket) }
                participantNames.add(hello.displayName)
                // Risposta immediata: chi si è appena unito deve sapere di chi
                // è la lobby e per quanto tempo, *prima* che la pausa parta —
                // vedi GroupPauseBtMessage.LobbyInfo. Se la scrittura fallisce
                // il partecipante resta comunque in lista: la ricetta verrà
                // tentata lo stesso a "Avvia", e un errore qui non è una buona
                // ragione per rifiutare qualcuno che si è già collegato.
                ignoringErrors {
                    writeLine(socket.outputStream, formatLobbyInfo(lobbyHostName, lobbyDurationMinutes, lobbyActivityId))
                }
            } catch (e: IOException) {
                // Connessione caduta prima dell'HELLO — nessun partecipante aggiunto.
            }
        }
    }

    /** Invia la ricetta a ogni partecipante collegato, poi chiude tutto — usato una sola volta, a "Avvia". */
    fun broadcastRecipeAndClose(code: String) {
        synchronized(sockets) {
            for (socket in sockets) {
                try {
                    writeLine(socket.outputStream, formatRecipe(code))
                } catch (e: IOException) {
                    // Partecipante già disconnesso — il conto alla rovescia dell'host procede comunque.
                } finally {
                    ignoringErrors { socket.close() }
                }
            }
        }
        stop()
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        ignoringErrors { serverSocket?.close() }
        scope.cancel()
        val adapter = bluetoothAdapterOrNull(context)
        val previousName = originalAdapterName
        if (adapter != null && previousName != null) {
            ignoringErrors { adapter.name = previousName }
        }
    }
}
