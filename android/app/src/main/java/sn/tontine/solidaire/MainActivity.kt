package sn.tontine.solidaire

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import sn.tontine.solidaire.ui.TontineViewModel
import sn.tontine.solidaire.ui.ecrans.EcranAccueil
import sn.tontine.solidaire.ui.ecrans.EcranConnexion
import sn.tontine.solidaire.ui.ecrans.EcranCreation
import sn.tontine.solidaire.ui.ecrans.EcranDetail
import sn.tontine.solidaire.ui.theme.TontineTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TontineTheme { AppTontine() }
        }
    }
}

@Composable
private fun AppTontine(vm: TontineViewModel = viewModel()) {
    val pret by vm.pret.collectAsStateWithLifecycle()
    val utilisateur by vm.utilisateur.collectAsStateWithLifecycle()

    if (!pret) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (utilisateur == null) {
        EcranConnexion(vm)
        return
    }

    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "accueil") {
        composable("accueil") {
            EcranAccueil(
                vm = vm,
                ouvrir = { id -> nav.navigate("tontine/$id") },
                creer = { nav.navigate("creer") },
            )
        }
        composable("creer") {
            EcranCreation(
                vm = vm,
                retour = { nav.popBackStack() },
                creee = { id ->
                    nav.navigate("tontine/$id") { popUpTo("accueil") }
                },
            )
        }
        composable("tontine/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entree ->
            EcranDetail(
                vm = vm,
                id = entree.arguments?.getInt("id") ?: 0,
                retour = { nav.popBackStack() },
            )
        }
    }
}
