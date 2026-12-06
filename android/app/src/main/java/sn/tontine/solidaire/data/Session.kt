package sn.tontine.solidaire.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "session")

/** Conserve le jeton de connexion sur le téléphone. */
class Session(private val context: Context) {
    private val cleJeton = stringPreferencesKey("jeton")
    private val cleId = intPreferencesKey("id")
    private val cleNom = stringPreferencesKey("nom")
    private val cleTelephone = stringPreferencesKey("telephone")

    suspend fun lire(): AuthReponse? {
        val p = context.dataStore.data.first()
        val jeton = p[cleJeton] ?: return null
        val utilisateur = Utilisateur(p[cleId] ?: return null, p[cleTelephone] ?: "", p[cleNom] ?: "")
        return AuthReponse(jeton, utilisateur)
    }

    suspend fun enregistrer(auth: AuthReponse) {
        context.dataStore.edit {
            it[cleJeton] = auth.token
            it[cleId] = auth.utilisateur.id
            it[cleNom] = auth.utilisateur.nom
            it[cleTelephone] = auth.utilisateur.telephone
        }
    }

    suspend fun effacer() {
        context.dataStore.edit { it.clear() }
    }
}
