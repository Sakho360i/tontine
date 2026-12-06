package sn.tontine.solidaire.data

// Objets échangés avec l'API (mêmes noms de champs que le JSON du serveur).

data class Utilisateur(val id: Int, val telephone: String, val nom: String)

data class AuthReponse(val token: String, val utilisateur: Utilisateur)

data class InscriptionRequete(val telephone: String, val nom: String, val pin: String)

data class ConnexionRequete(val telephone: String, val pin: String)

data class ProchainTour(val numero: Int, val dateEcheance: String, val beneficiaire: String?)

data class TontineResume(
    val id: Int,
    val nom: String,
    val montant: Int,
    val frequence: String,
    val statut: String,
    val maxMembres: Int,
    val nombreMembres: Int,
    val estAdmin: Boolean,
    val prochainTour: ProchainTour?,
)

data class CreationRequete(val nom: String, val montant: Int, val frequence: String, val maxMembres: Int)

data class CodeRequete(val code: String)

data class DemarrageRequete(val ordre: String, val dateDebut: String? = null)

data class MethodeRequete(val methode: String)

data class Membre(
    val id: Int,
    val nom: String,
    val telephone: String,
    val rang: Int?,
    val estAdmin: Boolean,
    val estMoi: Boolean,
)

data class Beneficiaire(val membreId: Int, val nom: String?)

data class Tour(
    val id: Int,
    val numero: Int,
    val beneficiaire: Beneficiaire,
    val dateEcheance: String,
    val statut: String,
    val referenceVersement: String?,
    val verseLe: String?,
)

data class LigneCotisation(
    val cotisationId: Int?,
    val membreId: Int,
    val nom: String,
    val statut: String,
    val methode: String?,
    val reference: String?,
)

data class TourEnCours(
    val id: Int,
    val numero: Int,
    val beneficiaire: Beneficiaire,
    val dateEcheance: String,
    val statut: String,
    val cotisations: List<LigneCotisation>,
    val nombrePayes: Int,
    val totalCollecte: Int,
)

data class TontineDetail(
    val id: Int,
    val nom: String,
    val montant: Int,
    val frequence: String,
    val maxMembres: Int,
    val codeInvitation: String,
    val statut: String,
    val dateDebut: String?,
    val estAdmin: Boolean,
    val cagnotte: Int,
    val membres: List<Membre>,
    val tours: List<Tour>,
    val tourEnCours: TourEnCours?,
    val maCotisation: LigneCotisation?,
)

data class ErreurApi(val erreur: String?, val code: String?)
