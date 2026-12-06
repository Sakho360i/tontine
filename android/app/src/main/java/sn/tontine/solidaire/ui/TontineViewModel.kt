package sn.tontine.solidaire.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import sn.tontine.solidaire.BuildConfig
import sn.tontine.solidaire.data.AuthReponse
import sn.tontine.solidaire.data.CodeRequete
import sn.tontine.solidaire.data.ConnexionRequete
import sn.tontine.solidaire.data.CreationRequete
import sn.tontine.solidaire.data.DemarrageRequete
import sn.tontine.solidaire.data.ErreurApi
import sn.tontine.solidaire.data.InscriptionRequete
import sn.tontine.solidaire.data.MethodeRequete
import sn.tontine.solidaire.data.Session
import sn.tontine.solidaire.data.TontineApi
import sn.tontine.solidaire.data.TontineDetail
import sn.tontine.solidaire.data.TontineResume
import sn.tontine.solidaire.data.Utilisateur
import java.io.IOException

class TontineViewModel(application: Application) : AndroidViewModel(application) {

    private val session = Session(application)
    @Volatile private var jeton: String? = null
    private val api = TontineApi.creer(BuildConfig.API_URL) { jeton }

    private val _pret = MutableStateFlow(false)
    val pret: StateFlow<Boolean> = _pret.asStateFlow()

    private val _utilisateur = MutableStateFlow<Utilisateur?>(null)
    val utilisateur: StateFlow<Utilisateur?> = _utilisateur.asStateFlow()

    private val _tontines = MutableStateFlow<List<TontineResume>>(emptyList())
    val tontines: StateFlow<List<TontineResume>> = _tontines.asStateFlow()

    private val _detail = MutableStateFlow<TontineDetail?>(null)
    val detail: StateFlow<TontineDetail?> = _detail.asStateFlow()

    private val _chargement = MutableStateFlow(false)
    val chargement: StateFlow<Boolean> = _chargement.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            session.lire()?.let {
                jeton = it.token
                _utilisateur.value = it.utilisateur
            }
            _pret.value = true
        }
    }

    fun messageVu() {
        _message.value = null
    }

    /** Lance un appel réseau avec indicateur de chargement et messages d'erreur en français. */
    private fun executer(action: suspend () -> Unit) {
        viewModelScope.launch {
            _chargement.value = true
            try {
                action()
            } catch (e: HttpException) {
                if (e.code() == 401 && jeton != null) {
                    deconnexion()
                    _message.value = "Session expirée, reconnectez-vous"
                } else {
                    _message.value = lireErreur(e)
                }
            } catch (e: IOException) {
                _message.value = "Impossible de joindre le serveur. Vérifiez votre connexion internet."
            } catch (e: Exception) {
                _message.value = "Une erreur inattendue est survenue"
            } finally {
                _chargement.value = false
            }
        }
    }

    private fun lireErreur(e: HttpException): String = try {
        val corps = e.response()?.errorBody()?.string()
        Gson().fromJson(corps, ErreurApi::class.java)?.erreur ?: "Erreur ${e.code()}"
    } catch (_: Exception) {
        "Erreur ${e.code()}"
    }

    private suspend fun ouvrirSession(auth: AuthReponse) {
        session.enregistrer(auth)
        jeton = auth.token
        _utilisateur.value = auth.utilisateur
    }

    // ----- Compte -----

    fun connexion(telephone: String, pin: String) = executer {
        ouvrirSession(api.connexion(ConnexionRequete(telephone, pin)))
    }

    fun inscription(telephone: String, nom: String, pin: String) = executer {
        ouvrirSession(api.inscription(InscriptionRequete(telephone, nom, pin)))
    }

    fun deconnexion() {
        viewModelScope.launch {
            session.effacer()
            jeton = null
            _utilisateur.value = null
            _tontines.value = emptyList()
            _detail.value = null
        }
    }

    // ----- Tontines -----

    fun chargerTontines() = executer { _tontines.value = api.mesTontines() }

    fun creer(nom: String, montant: Int, frequence: String, maxMembres: Int, ok: (Int) -> Unit) = executer {
        val t = api.creer(CreationRequete(nom, montant, frequence, maxMembres))
        _detail.value = t
        ok(t.id)
    }

    fun rejoindre(code: String, ok: (Int) -> Unit) = executer {
        val t = api.rejoindre(CodeRequete(code.trim()))
        _detail.value = t
        ok(t.id)
    }

    fun chargerDetail(id: Int) {
        if (_detail.value?.id != id) _detail.value = null
        executer { _detail.value = api.detail(id) }
    }

    fun quitter(id: Int, ok: () -> Unit) = executer {
        val r = api.quitter(id)
        if (!r.isSuccessful) throw HttpException(r)
        _detail.value = null
        ok()
    }

    fun demarrer(id: Int, ordre: String) = executer {
        _detail.value = api.demarrer(id, DemarrageRequete(ordre))
        _message.value = "La tontine a démarré !"
    }

    fun cotiser(id: Int, methode: String) = executer {
        val t = api.cotiser(id, MethodeRequete(methode))
        _detail.value = t
        _message.value = when (t.maCotisation?.statut) {
            "confirmee" -> "Paiement reçu, merci !"
            "en_attente" -> "Paiement enregistré : l'administrateur doit confirmer la réception des espèces."
            "echouee" -> "Le paiement a échoué. Vous pouvez réessayer."
            else -> null
        }
    }

    fun confirmerCotisation(id: Int, cotisationId: Int) = executer {
        _detail.value = api.confirmerCotisation(id, cotisationId)
    }

    fun refuserCotisation(id: Int, cotisationId: Int) = executer {
        _detail.value = api.refuserCotisation(id, cotisationId)
    }

    fun verser(id: Int, tourId: Int, methode: String) = executer {
        _detail.value = api.verser(id, tourId, MethodeRequete(methode))
        _message.value = "Cagnotte versée au bénéficiaire"
    }
}
