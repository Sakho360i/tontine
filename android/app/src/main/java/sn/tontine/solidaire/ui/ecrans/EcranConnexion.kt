package sn.tontine.solidaire.ui.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sn.tontine.solidaire.ui.TontineViewModel

@Composable
fun EcranConnexion(vm: TontineViewModel) {
    val snackbar = remember { SnackbarHostState() }
    AfficherMessages(vm, snackbar)
    val chargement by vm.chargement.collectAsStateWithLifecycle()

    var modeInscription by rememberSaveable { mutableStateOf(false) }
    var telephone by rememberSaveable { mutableStateOf("") }
    var nom by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var pin2 by rememberSaveable { mutableStateOf("") }
    var erreurLocale by remember { mutableStateOf<String?>(null) }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { marges ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(marges)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(32.dp))
            Text("Tontine Solidaire", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text("Épargnons ensemble, en toute confiance", style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = telephone, onValueChange = { telephone = it },
                label = { Text("Numéro de téléphone") }, placeholder = { Text("77 123 45 67") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            if (modeInscription) {
                OutlinedTextField(
                    value = nom, onValueChange = { nom = it }, label = { Text("Prénom et nom") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = pin, onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                label = { Text("Code PIN (4 à 6 chiffres)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            if (modeInscription) {
                OutlinedTextField(
                    value = pin2, onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin2 = it },
                    label = { Text("Confirmez le code PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            erreurLocale?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                enabled = !chargement,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = {
                    erreurLocale = when {
                        telephone.isBlank() -> "Saisissez votre numéro"
                        pin.length < 4 -> "Le code PIN doit contenir au moins 4 chiffres"
                        modeInscription && nom.trim().length < 2 -> "Saisissez votre nom"
                        modeInscription && pin != pin2 -> "Les deux codes PIN ne correspondent pas"
                        else -> null
                    }
                    if (erreurLocale == null) {
                        if (modeInscription) vm.inscription(telephone, nom.trim(), pin) else vm.connexion(telephone, pin)
                    }
                },
            ) {
                if (chargement) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Text(if (modeInscription) "Créer mon compte" else "Se connecter")
            }
            TextButton(onClick = { modeInscription = !modeInscription; erreurLocale = null }) {
                Text(if (modeInscription) "J'ai déjà un compte" else "Pas encore de compte ? Inscrivez-vous")
            }
        }
    }
}
