package com.calmotter.app

import android.content.Intent
import android.content.pm.PackageManager
import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import com.calmotter.app.ui.screens.AllowedAppsScreen
import com.calmotter.app.ui.screens.AppItem
import com.calmotter.app.ui.screens.ProfileDeleteDialog
import com.calmotter.app.ui.screens.ProfileNameDialog
import com.calmotter.app.ui.theme.CalmOtterTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lista di app extra consentite durante una pausa, oltre al telefono.
 *
 * Il dialer di default non compare in questa lista (vedi [loadApps]):
 * resta sempre raggiungibile indipendentemente da questa whitelist (vedi
 * AllowedAppLaunchItems.kt/AppBlockerAccessibilityService), quindi
 * mostrarlo con una checkbox deselezionabile sarebbe fuorviante — sembrerebbe
 * un'app che l'utente deve ricordarsi di abilitare.
 *
 * La pagina di un profilo ([EXTRA_PROFILE_ID]), aperta dal bivio
 * [ProfilesActivity]: suono, regola e app. Il nome e l'eliminazione (non
 * per lo Standard) sono icone nell'ActionBar.
 *
 * Raggiungibile solo dopo verifica password in Impostazioni.
 * Le modifiche vengono salvate immediatamente al toggle di ogni riga,
 * senza bisogno di un pulsante Salva esplicito.
 *
 * Il caricamento delle app (icone incluse, convertite qui in Bitmap — vedi
 * AppItem in AllowedAppsScreen.kt) avviene su un thread IO per non
 * bloccare la UI — su telefoni con molte app può richiedere qualche
 * secondo.
 */
class AllowedAppsActivity : BaseActivity() {

    override val themeVariant = ThemeVariant.WITH_ACTION_BAR

    private lateinit var allowedAppsManager: AllowedAppsManager

    private var isLoading by mutableStateOf(true)
    private var profile by mutableStateOf<AllowedAppsProfile?>(null)
    private var editingProfileId = AllowedAppsManager.DEFAULT_PROFILE_ID
    private var renaming by mutableStateOf(false)
    private var confirmingDelete by mutableStateOf(false)
    private var allApps by mutableStateOf<List<AppItem>>(emptyList())
    private var loadJob: Job? = null

    // Lo stato a schermo sopravvive a una ricreazione dell'Activity (tema
    // scuro, dimensione del testo, lingua; su tablet anche la rotazione, che
    // da targetSdk 36 ignora screenOrientation): senza, si richiudeva.
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_RENAMING, renaming)
        outState.putBoolean(STATE_CONFIRMING_DELETE, confirmingDelete)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        allowedAppsManager = AllowedAppsManager.getInstance(applicationContext)
        editingProfileId = intent.getIntExtra(EXTRA_PROFILE_ID, AllowedAppsManager.DEFAULT_PROFILE_ID)
        // Un profilo che non c'è più (eliminato altrove): niente da mostrare.
        if (allowedAppsManager.profiles().none { it.id == editingProfileId }) { finish(); return }
        reloadProfile()
        renaming = savedInstanceState?.getBoolean(STATE_RENAMING) ?: false
        confirmingDelete = savedInstanceState?.getBoolean(STATE_CONFIRMING_DELETE) ?: false

        setContent {
            CalmOtterTheme(appTheme = ThemeManager.getTheme(this)) {
                AllowedAppsScreen(
                    isLoading = isLoading,
                    apps = allApps,
                    onToggle = ::toggleApp,
                    onRefresh = { refreshApps(showConfirmation = true) },
                    profile = profile,
                    onChangeMode = { mode ->
                        allowedAppsManager.setMode(editingProfileId, mode)
                        reloadProfile()
                    },
                    onChangeSound = { sound ->
                        allowedAppsManager.setSound(editingProfileId, sound)
                        reloadProfile()
                    },
                )
                val current = profile
                if (renaming && current != null) {
                    ProfileNameDialog(
                        initial = current.name,
                        title = getString(R.string.allowed_profile_edit_title),
                        onDismiss = { renaming = false },
                        onConfirm = { name ->
                            allowedAppsManager.renameProfile(editingProfileId, name)
                            renaming = false
                            reloadProfile()
                        },
                    )
                }
                if (confirmingDelete && current != null) {
                    ProfileDeleteDialog(
                        name = current.name,
                        onDismiss = { confirmingDelete = false },
                        onConfirm = {
                            allowedAppsManager.deleteProfile(editingProfileId)
                            finish()
                        },
                    )
                }
            }
        }

        refreshApps(showConfirmation = false)
    }

    // Due icone sempre in vista, come in Cronologia: sono le sole azioni
    // della pagina. Lo Standard non si rinomina né si elimina.
    @SuppressLint("AlwaysShowAction")
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (profile?.isDefault == false) {
            menu.add(0, MENU_RENAME, 0, getString(R.string.allowed_profile_edit_title))
                .setIcon(R.drawable.ic_profile_edit)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            menu.add(0, MENU_DELETE, 1, getString(R.string.allowed_profile_delete_action))
                .setIcon(R.drawable.ic_history_delete)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> { finish(); true }
        MENU_RENAME -> { renaming = true; true }
        MENU_DELETE -> { confirmingDelete = true; true }
        else -> super.onOptionsItemSelected(item)
    }

    private fun reloadProfile() {
        profile = allowedAppsManager.profile(editingProfileId)
        updateTitle()
    }

    /**
     * Ricarica l'elenco delle app dal PackageManager (thread IO, come il
     * caricamento iniziale). Chiamata sia da onCreate() sia dal
     * pull-to-refresh in AllowedAppsScreen — un'app installata o
     * disinstallata mentre questa schermata era già aperta non
     * comparirebbe/scomparirebbe altrimenti finché non la si riapre.
     * [showConfirmation] evita un Toast ridondante al primissimo caricamento.
     */
    private fun refreshApps(showConfirmation: Boolean) {
        loadJob?.cancel()
        isLoading = true
        loadJob = lifecycleScope.launch {
            val allowed = allowedAppsManager.packagesFor(editingProfileId)
            val apps = withContext(Dispatchers.IO) { loadApps(allowed) }

            allApps = apps
            isLoading = false
            if (showConfirmation) {
                Toast.makeText(this@AllowedAppsActivity, R.string.allowed_apps_saved, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Salvataggio immediato ad ogni toggle, e aggiornamento della lista in
     * memoria (nuova lista con l'item copiato/aggiornato, dato che AppItem è
     * immutabile) così la riga si ridisegna con lo stato corretto.
     *
     * Tetto di [AllowedAppsManager.MAX_ALLOWED_APPS]: tentare di aggiungerne
     * una in più non fa nulla (a parte il Toast) invece di accettarla e
     * troncare altrove — così l'elenco mostrato qui resta sempre coerente
     * con quello che finisce effettivamente in whitelist. Il tetto vale solo
     * in modalità allowlist: in blocklist non ha senso limitare quante app
     * si possono vietare.
     */
    private fun toggleApp(item: AppItem) {
        val newIsAllowed = !item.isAllowed

        val current = allowedAppsManager.packagesFor(editingProfileId).toMutableSet()
        if (newIsAllowed) {
            val mode = allowedAppsManager.profile(editingProfileId).mode
            if (mode == AllowedAppsMode.ALLOWLIST && current.size >= AllowedAppsManager.MAX_ALLOWED_APPS) {
                Toast.makeText(
                    this,
                    resources.getQuantityString(
                        R.plurals.allowed_apps_limit_reached,
                        AllowedAppsManager.MAX_ALLOWED_APPS,
                        AllowedAppsManager.MAX_ALLOWED_APPS,
                    ),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            current.add(item.packageName)
        } else {
            current.remove(item.packageName)
        }
        allowedAppsManager.setPackages(editingProfileId, current)

        allApps = allApps.map {
            if (it.packageName == item.packageName) it.copy(isAllowed = newIsAllowed) else it
        }
    }

    private fun updateTitle() {
        // Il nome del profilo: la regola (restano / bloccate) la dice la
        // pagina, sopra la lista.
        supportActionBar?.title = profile?.name ?: getString(R.string.manage_allowed_apps)
    }

    // ── Caricamento app ───────────────────────────────────────────────────

    private fun loadApps(allowed: Set<String>): List<AppItem> {
        // Il dialer di default è sempre consentito (vedi
        // AllowedAppLaunchItems.kt/AppBlockerAccessibilityService), a parte
        // dal tetto di MAX_ALLOWED_APPS: mostrarlo qui con una checkbox
        // vuota farebbe pensare all'utente che vada selezionato esplicitamente
        // per restare raggiungibile durante la pausa, il che non è vero.
        return loadLauncherApps(this, allowed, excluded = setOfNotNull(dialerPackageName(this)))
    }

    companion object {
        const val EXTRA_PROFILE_ID = "profile_id"
        private const val STATE_RENAMING = "renaming"
        private const val STATE_CONFIRMING_DELETE = "confirming_delete"
        private const val MENU_RENAME = 1
        private const val MENU_DELETE = 2
    }
}

/**
 * Le app con un'icona nel launcher, quelle in [selected] in cima, poi per
 * nome. Usata dai profili e da "Un respiro prima" (BreathBeforeAppsActivity).
 * Da chiamare su un thread IO: icone comprese, può richiedere qualche secondo.
 *
 * Calm Otter stessa è sempre esclusa, per entrambi i flavor e non solo
 * quello in esecuzione: `channel` (vedi CLAUDE.md) esiste apposta perché
 * beta e stable stiano installate fianco a fianco sullo stesso dispositivo,
 * quindi filtrare solo `packageName` lasciava passare l'ALTRO flavor come se
 * fosse un'app qualunque (segnalato: "nella lista deve essere escluso Calm
 * Otter, è sempre abilitato come il phone" — visto proprio con beta e
 * stable installate insieme). `removeSuffix(".beta")` funziona per
 * entrambe le direzioni: da beta risale a "com.calmotter.app" e filtra i
 * due applicationId; da stable non ha nulla da togliere e filtra la coppia
 * comunque.
 */
internal fun loadLauncherApps(context: android.content.Context, selected: Set<String>, excluded: Set<String>): List<AppItem> {
    val packageManager = context.packageManager
    val ownBasePackage = context.packageName.removeSuffix(".beta")
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packageManager
        .queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { it.activityInfo }
        .filter {
            it.packageName != ownBasePackage &&
                it.packageName != "$ownBasePackage.beta" &&
                it.packageName !in excluded
        }
        .distinctBy { it.packageName }
        .sortedWith(compareBy(
            { it.packageName !in selected }, // scelte in cima
            { it.loadLabel(packageManager).toString().lowercase() }
        ))
        .map { info ->
            AppItem(
                label       = info.loadLabel(packageManager).toString(),
                packageName = info.packageName,
                icon        = info.loadIcon(packageManager).toBitmap(),
                isAllowed   = info.packageName in selected
            )
        }
}
