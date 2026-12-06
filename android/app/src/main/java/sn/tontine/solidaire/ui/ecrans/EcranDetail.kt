package sn.tontine.solidaire.ui.ecrans

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sn.tontine.solidaire.data.LigneCotisation
import sn.tontine.solidaire.data.TontineDetail
import sn.tontine.solidaire.data.Tour
import sn.tontine.solidaire.ui.METHODES
import sn.tontine.solidaire.ui.TontineViewModel
import sn.tontine.solidaire.ui.dateFr
import sn.tontine.solidaire.ui.fcfa
import sn.tontine.solidaire.ui.libelleFrequence
import sn.tontine.solidaire.ui.libelleMethode
import sn.tontine.solidaire.ui.libelleStatutCotisation
import sn.tontine.solidaire.ui.libelleStatutTontine
import sn.tontine.solidaire.ui.libelleStatutTour
import sn.tontine.solidaire.ui.theme.Or
import sn.tontine.solidaire.ui.theme.Rouge
import sn.tontine.solidaire.ui.theme.Vert

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranDetail(vm: TontineViewModel, id: Int, retour: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    AfficherMessages(vm, snackbar)
    val t by vm.detail.collectAsStateWithLifecycle()
    val chargement by vm.chargement.collectAsStateWithLifecycle()
    val contexte = LocalContext.current

    LaunchedEffect(id) { vm.chargerDetail(id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t?.nom ?: "Tontine") },
                navigationIcon = {
                    IconButton(onClick = retour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
                actions = {
                    t?.takeIf { it.statut == "ouverte" }?.let { tontine ->
                        IconButton(onClick = {
                            val texte = "Rejoins ma tontine « ${tontine.nom} » sur l'application Tontine Solidaire " +
                                "(${fcfa(tontine.montant)}, ${libelleFrequence(tontine.frequence).lowercase()}). " +
                                "Code d'invitation : ${tontine.codeInvitation}"
                            val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texte)
                            contexte.startActivity(Intent.createChooser(intent, "Inviter des membres"))
                        }) { Icon(Icons.Default.Share, "Inviter") }
                    }
                    IconButton(onClick = { vm.chargerDetail(id) }) { Icon(Icons.Default.Refresh, "Actualiser") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { marges ->
        val tontine = t
        if (tontine == null) {
            Box(Modifier.fillMaxSize().padding(marges), contentAlignment = Alignment.Center) {
                if (chargement) CircularProgressIndicator() else Text("Tontine introuvable")
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(marges)) {
            if (chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
            ContenuDetail(vm, tontine, chargement, quitter = { vm.quitter(tontine.id, retour) })
        }
    }
}

@Composable
private fun ContenuDetail(vm: TontineViewModel, t: TontineDetail, occupe: Boolean, quitter: () -> Unit) {
    var dialogueDemarrage by remember { mutableStateOf(false) }
    var dialoguePaiement by remember { mutableStateOf(false) }
    var dialogueVersement by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CarteResume(t) }

        // ----- Avant le démarrage -----
        if (t.statut == "ouverte") {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Code d'invitation", style = MaterialTheme.typography.labelLarge)
                        Text(t.codeInvitation, style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("Partagez ce code (bouton en haut à droite) avec les personnes à inviter.",
                            style = MaterialTheme.typography.bodySmall)
                        if (t.estAdmin) {
                            Button(
                                enabled = !occupe && t.membres.size >= 2,
                                onClick = { dialogueDemarrage = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Démarrer la tontine") }
                            if (t.membres.size < 2) {
                                Text("Il faut au moins 2 membres pour démarrer.", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Text("L'administrateur démarrera la tontine quand tout le monde aura rejoint.",
                                style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(enabled = !occupe, onClick = quitter, modifier = Modifier.fillMaxWidth()) {
                                Text("Quitter cette tontine")
                            }
                        }
                    }
                }
            }
        }

        // ----- Tour en cours -----
        t.tourEnCours?.let { tour ->
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tour ${tour.numero} sur ${t.tours.size}", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        Text("Bénéficiaire : ${tour.beneficiaire.nom ?: "—"}")
                        Text("Échéance : ${dateFr(tour.dateEcheance)}")
                        LinearProgressIndicator(
                            progress = { tour.nombrePayes.toFloat() / t.membres.size.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                        )
                        Text("${tour.nombrePayes}/${t.membres.size} ont payé · ${fcfa(tour.totalCollecte)} sur ${fcfa(t.cagnotte)}")

                        val maLigne = t.maCotisation
                        if (maLigne != null) {
                            Text("Ma cotisation : ${libelleStatutCotisation(maLigne.statut)}",
                                fontWeight = FontWeight.SemiBold, color = couleurStatut(maLigne.statut))
                            if (tour.statut == "en_collecte" && maLigne.statut in listOf("non_payee", "echouee")) {
                                Button(enabled = !occupe, onClick = { dialoguePaiement = true },
                                    modifier = Modifier.fillMaxWidth()) {
                                    Text("Payer ma cotisation (${fcfa(t.montant)})")
                                }
                            }
                        }
                        if (t.estAdmin && tour.statut == "collecte_complete") {
                            Button(enabled = !occupe, onClick = { dialogueVersement = true },
                                modifier = Modifier.fillMaxWidth()) {
                                Text("Verser ${fcfa(t.cagnotte)} à ${tour.beneficiaire.nom ?: "—"}")
                            }
                        }
                    }
                }
            }
            item { Text("Cotisations du tour", style = MaterialTheme.typography.titleMedium) }
            items(tour.cotisations, key = { "c${it.membreId}" }) { ligne ->
                LigneCotisationVue(ligne, t.estAdmin, occupe,
                    confirmer = { ligne.cotisationId?.let { vm.confirmerCotisation(t.id, it) } },
                    refuser = { ligne.cotisationId?.let { vm.refuserCotisation(t.id, it) } })
            }
        }

        if (t.statut == "terminee") {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text("Tontine terminée : chaque membre a reçu sa cagnotte. Bravo pour cette épargne collective !",
                        Modifier.padding(16.dp))
                }
            }
        }

        // ----- Calendrier -----
        if (t.tours.isNotEmpty()) {
            item { Text("Calendrier des tours", style = MaterialTheme.typography.titleMedium) }
            items(t.tours, key = { "t${it.id}" }) { tour -> LigneTour(tour) }
        }

        // ----- Membres -----
        item { Text("Membres (${t.membres.size}/${t.maxMembres})", style = MaterialTheme.typography.titleMedium) }
        items(t.membres, key = { "m${it.id}" }) { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(m.rang?.let { "$it." } ?: "•", Modifier.padding(end = 8.dp), fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(m.nom + if (m.estMoi) " (moi)" else "")
                    Text(m.telephone, style = MaterialTheme.typography.bodySmall)
                }
                if (m.estAdmin) Text("Admin", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium)
            }
            HorizontalDivider()
        }
    }

    if (dialogueDemarrage) {
        var ordre by remember { mutableStateOf("tirage") }
        AlertDialog(
            onDismissRequest = { dialogueDemarrage = false },
            title = { Text("Démarrer la tontine") },
            text = {
                Column {
                    Text("Les inscriptions seront fermées. Comment fixer l'ordre de passage ?")
                    ChoixRadio("Tirage au sort", ordre == "tirage") { ordre = "tirage" }
                    ChoixRadio("Ordre d'inscription", ordre == "inscription") { ordre = "inscription" }
                    Text("Le premier tour commence aujourd'hui.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogueDemarrage = false; vm.demarrer(t.id, ordre) }) { Text("Démarrer") }
            },
            dismissButton = { TextButton(onClick = { dialogueDemarrage = false }) { Text("Annuler") } },
        )
    }

    if (dialoguePaiement) {
        DialogueMethode(
            titre = "Payer ${fcfa(t.montant)}",
            explication = "Les espèces doivent être remises à l'administrateur, qui confirmera la réception.",
            fermer = { dialoguePaiement = false },
            valider = { methode -> dialoguePaiement = false; vm.cotiser(t.id, methode) },
        )
    }

    if (dialogueVersement) {
        val tour = t.tourEnCours
        DialogueMethode(
            titre = "Verser ${fcfa(t.cagnotte)}",
            explication = "Bénéficiaire : ${tour?.beneficiaire?.nom ?: "—"}",
            fermer = { dialogueVersement = false },
            valider = { methode ->
                dialogueVersement = false
                tour?.let { vm.verser(t.id, it.id, methode) }
            },
        )
    }
}

@Composable
private fun CarteResume(t: TontineDetail) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Cagnotte par tour", style = MaterialTheme.typography.labelLarge)
            Text(fcfa(t.cagnotte), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("${fcfa(t.montant)} par membre · ${libelleFrequence(t.frequence)}")
            Text(libelleStatutTontine(t.statut) + (t.dateDebut?.let { " · depuis le ${dateFr(it)}" } ?: ""),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LigneCotisationVue(
    l: LigneCotisation,
    estAdmin: Boolean,
    occupe: Boolean,
    confirmer: () -> Unit,
    refuser: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(l.nom, Modifier.weight(1f))
            Text(
                libelleStatutCotisation(l.statut) + (l.methode?.let { " · ${libelleMethode(it)}" } ?: ""),
                color = couleurStatut(l.statut), style = MaterialTheme.typography.bodySmall,
            )
        }
        if (estAdmin && l.statut == "en_attente" && l.methode == "especes") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !occupe, onClick = confirmer) { Text("Espèces reçues") }
                TextButton(enabled = !occupe, onClick = refuser) { Text("Refuser", color = Rouge) }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun LigneTour(tour: Tour) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${tour.numero}.", Modifier.padding(end = 8.dp), fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f)) {
            Text(tour.beneficiaire.nom ?: "—")
            Text(dateFr(tour.dateEcheance), style = MaterialTheme.typography.bodySmall)
        }
        Text(libelleStatutTour(tour.statut), style = MaterialTheme.typography.labelMedium,
            color = if (tour.statut == "verse") Vert else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChoixRadio(libelle: String, choisi: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = choisi, onClick = onClick)
        Text(libelle)
    }
}

@Composable
private fun DialogueMethode(titre: String, explication: String, fermer: () -> Unit, valider: (String) -> Unit) {
    var methode by remember { mutableStateOf("wave") }
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text(titre) },
        text = {
            Column {
                METHODES.forEach { m -> ChoixRadio(libelleMethode(m), methode == m) { methode = m } }
                Text(explication, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { valider(methode) }) { Text("Valider") } },
        dismissButton = { TextButton(onClick = fermer) { Text("Annuler") } },
    )
}

private fun couleurStatut(statut: String): Color = when (statut) {
    "confirmee" -> Vert
    "en_attente" -> Or
    "echouee" -> Rouge
    else -> Color.Gray
}
