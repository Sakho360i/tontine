package sn.tontine.solidaire.ui

import java.text.NumberFormat
import java.util.Locale

fun fcfa(montant: Int): String = NumberFormat.getIntegerInstance(Locale.FRANCE).format(montant) + " FCFA"

/** "2027-03-31" -> "31/03/2027" */
fun dateFr(iso: String?): String {
    if (iso == null || iso.length < 10) return "—"
    val (a, m, j) = iso.substring(0, 10).split("-")
    return "$j/$m/$a"
}

fun libelleFrequence(f: String) = if (f == "hebdomadaire") "Chaque semaine" else "Chaque mois"

fun libelleStatutTontine(s: String) = when (s) {
    "ouverte" -> "Inscriptions ouvertes"
    "en_cours" -> "En cours"
    "terminee" -> "Terminée"
    else -> s
}

fun libelleStatutTour(s: String) = when (s) {
    "en_collecte" -> "Collecte en cours"
    "collecte_complete" -> "Prêt à verser"
    "verse" -> "Versé"
    else -> s
}

fun libelleStatutCotisation(s: String) = when (s) {
    "confirmee" -> "Payé"
    "en_attente" -> "En attente"
    "echouee" -> "Échoué"
    "non_payee" -> "Non payé"
    else -> s
}

fun libelleMethode(m: String?) = when (m) {
    "wave" -> "Wave"
    "orange_money" -> "Orange Money"
    "especes" -> "Espèces"
    else -> ""
}

val METHODES = listOf("wave", "orange_money", "especes")
