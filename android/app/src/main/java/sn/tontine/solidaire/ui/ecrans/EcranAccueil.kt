package sn.tontine.solidaire.ui.ecrans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sn.tontine.solidaire.data.TontineResume
import sn.tontine.solidaire.ui.TontineViewModel
import sn.tontine.solidaire.ui.dateFr
import sn.tontine.solidaire.ui.fcfa
import sn.tontine.solidaire.ui.libelleFrequence
import sn.tontine.solidaire.ui.libelleStatutTontine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranAccueil(vm: TontineViewModel, ouvrir: (Int) -> Unit, creer: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    AfficherMessages(vm, snackbar)
    val tontines by vm.tontines.collectAsStateWithLifecycle()
    val chargement by vm.chargement.collectAsStateWithLifecycle()
    val utilisateur by vm.utilisateur.collectAsStateWithLifecycle()
    var dialogueCode by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.chargerTontines() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bonjour ${utilisateur?.nom?.substringBefore(' ') ?: ""}") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                actions = {
                    IconButton(onClick = { vm.chargerTontines() }) { Icon(Icons.Default.Refresh, "Actualiser") }
                    IconButton(onClick = { vm.deconnexion() }) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, "Se déconnecter")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = creer, icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Créer une tontine") })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            if (chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = { dialogueCode = true },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) { Text("Rejoindre une tontine avec un code") }

            if (tontines.isEmpty() && !chargement) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Vous n'avez pas encore de tontine.\nCréez-en une ou rejoignez celle d'un proche avec son code d'invitation.",
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(tontines, key = { it.id }) { t -> CarteTontine(t) { ouvrir(t.id) } }
                }
            }
        }
    }

    if (dialogueCode) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { dialogueCode = false },
            title = { Text("Rejoindre une tontine") },
            text = {
                OutlinedTextField(
                    value = code, onValueChange = { code = it.uppercase().take(8) },
                    label = { Text("Code d'invitation") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                )
            },
            confirmButton = {
                TextButton(enabled = code.length >= 4, onClick = {
                    dialogueCode = false
                    vm.rejoindre(code, ouvrir)
                }) { Text("Rejoindre") }
            },
            dismissButton = { TextButton(onClick = { dialogueCode = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun CarteTontine(t: TontineResume, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.nom, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                AssistChip(onClick = onClick, label = { Text(libelleStatutTontine(t.statut)) })
            }
            Text("${fcfa(t.montant)} · ${libelleFrequence(t.frequence)}")
            Text("${t.nombreMembres}/${t.maxMembres} membres" + if (t.estAdmin) " · Vous êtes administrateur" else "",
                style = MaterialTheme.typography.bodySmall)
            t.prochainTour?.let {
                Text("Tour ${it.numero} : ${it.beneficiaire ?: "—"} reçoit la cagnotte le ${dateFr(it.dateEcheance)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
