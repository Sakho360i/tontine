package sn.tontine.solidaire.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Vert = Color(0xFF0B6E4F)
val VertClair = Color(0xFFD7F0E5)
val Or = Color(0xFFE0A100)
val Rouge = Color(0xFFC62828)

private val Couleurs = lightColorScheme(
    primary = Vert,
    onPrimary = Color.White,
    primaryContainer = VertClair,
    onPrimaryContainer = Color(0xFF00281A),
    secondary = Or,
    onSecondary = Color.Black,
    error = Rouge,
)

@Composable
fun TontineTheme(contenu: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Couleurs, content = contenu)
}
