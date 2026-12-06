package sn.tontine.solidaire.ui.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sn.tontine.solidaire.ui.TontineViewModel
import sn.tontine.solidaire.ui.fcfa

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcranCreation(vm: TontineViewModel, retour: () -> Unit, creee: (Int) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    AfficherMessages(vm, snackbar)
    val chargement by vm.chargement.collectAsStateWithLifecycle()

    var nom by rememberSaveable { mutableStateOf("") }
    var montantTexte by rememberSaveable { mutableStateOf("") }
    var frequence by rememberSaveable { mutableStateOf("mensuelle") }
    var membresTexte by rememberSaveable { mutableStateOf("") }

    val montant = montantTexte.toIntOrNull()
    val membres = membresTexte.toIntOrNull()
    val erreurMontant = montant != null && montant < 500
    val erreurMembres = membres != null && (membres < 2 || membres > 50)
    val valide = nom.trim().length >= 2 && montant != null && !erreurMontant && membres != null && !erreurMembres

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nouvelle tontine") },
                navigationIcon = {
                    IconButton(onClick = retour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { marges ->
        Column(
            Modifier.fillMaxSize().padding(marges).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = nom, onValueChange = { nom = it.take(80) },
                label = { Text("Nom de la tontine") }, placeholder = { Text("Ex : Tontine des femmes de Pikine") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = montantTexte, onValueChange = { if (it.all(Char::isDigit)) montantTexte = it.take(8) },
                label = { Text("Cotisation par personne (FCFA)") },
                isError = erreurMontant,
                supportingText = { if (erreurMontant) Text("Minimum 500 FCFA") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Text("Fréquence des cotisations", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = frequence == "hebdomadaire", onClick = { frequence = "hebdomadaire" },
                    label = { Text("Chaque semaine") })
                FilterChip(selected = frequence == "mensuelle", onClick = { frequence = "mensuelle" },
                    label = { Text("Chaque mois") })
            }
            OutlinedTextField(
                value = membresTexte, onValueChange = { if (it.all(Char::isDigit)) membresTexte = it.take(2) },
                label = { Text("Nombre de membres (vous compris)") },
                isError = erreurMembres,
                supportingText = { if (erreurMembres) Text("Entre 2 et 50 membres") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            if (valide) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Résumé", style = MaterialTheme.typography.titleSmall)
                        Text("Chaque membre verse ${fcfa(montant!!)} " +
                            if (frequence == "hebdomadaire") "par semaine." else "par mois.")
                        Text("À chaque tour, un membre reçoit la cagnotte de ${fcfa(montant * membres!!)}.")
                        Text("La tontine dure $membres " + if (frequence == "hebdomadaire") "semaines." else "mois.")
                    }
                }
            }

            Button(
                enabled = valide && !chargement,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = { vm.creer(nom.trim(), montant!!, frequence, membres!!, creee) },
            ) { Text("Créer la tontine") }
        }
    }
}
