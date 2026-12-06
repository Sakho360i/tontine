package sn.tontine.solidaire.ui.ecrans

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import sn.tontine.solidaire.ui.TontineViewModel

/** Affiche dans la snackbar les messages (erreurs, confirmations) émis par le ViewModel. */
@Composable
fun AfficherMessages(vm: TontineViewModel, snackbar: SnackbarHostState) {
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            vm.messageVu()
            snackbar.showSnackbar(it)
        }
    }
}
