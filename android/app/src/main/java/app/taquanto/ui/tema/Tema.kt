package app.taquanto.ui.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.taquanto.R

/** O amarelo da etiqueta de gôndola. Só o preço mais barato usa. */
object Etiqueta {
    val fundo = Color(0xFFFFD938)
    val texto = Color(0xFF1C1A05)
    val textoSuave = Color(0xFF5A5008)
}

private val Claro = lightColorScheme(
    primary = Color(0xFF0A5C3C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDB),
    onPrimaryContainer = Color(0xFF06301F),
    secondaryContainer = Color(0xFFD5E8DD),
    onSecondaryContainer = Color(0xFF12291F),
    background = Color(0xFFF1F5F2),
    onBackground = Color(0xFF13201A),
    surface = Color(0xFFF1F5F2),
    onSurface = Color(0xFF13201A),
    surfaceVariant = Color(0xFFE1E9E4),
    onSurfaceVariant = Color(0xFF4B5B53),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFE8EFEA),
    surfaceContainerHigh = Color(0xFFE1E9E4),
    surfaceContainerHighest = Color(0xFFDAE3DD),
    outline = Color(0xFF75857C),
    outlineVariant = Color(0xFFCBD6CF),
    error = Color(0xFFB3261E),
)

private val Escuro = darkColorScheme(
    primary = Color(0xFF7DD6A9),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF14503A),
    onPrimaryContainer = Color(0xFFCDEBDB),
    secondaryContainer = Color(0xFF26443A),
    onSecondaryContainer = Color(0xFFD5E8DD),
    background = Color(0xFF0D1411),
    onBackground = Color(0xFFE3EAE5),
    surface = Color(0xFF0D1411),
    onSurface = Color(0xFFE3EAE5),
    surfaceVariant = Color(0xFF26312B),
    onSurfaceVariant = Color(0xFFA9B8AF),
    surfaceContainerLowest = Color(0xFF17201B),
    surfaceContainerLow = Color(0xFF17201B),
    surfaceContainer = Color(0xFF131B17),
    surfaceContainerHigh = Color(0xFF202B25),
    surfaceContainerHighest = Color(0xFF2A362F),
    outline = Color(0xFF83938A),
    outlineVariant = Color(0xFF34413A),
    error = Color(0xFFFFB4AB),
)

private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

private val BarlowCondensada = FontFamily(Font(R.font.barlow_condensed_bold, FontWeight.Bold))

/** Algarismos altos e estreitos, como nos encartes. */
val EstiloPreco = TextStyle(
    fontFamily = BarlowCondensada,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.5).sp,
)

private val Tipografia = Typography().run {
    copy(
        displaySmall = EstiloPreco.copy(fontSize = 44.sp, lineHeight = 48.sp),
        headlineSmall = headlineSmall.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = 0.sp),
        titleSmall = titleSmall.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(fontFamily = Barlow, fontSize = 17.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontFamily = Barlow, fontSize = 15.sp, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontFamily = Barlow, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.sp),
        labelMedium = labelMedium.copy(fontFamily = Barlow, fontSize = 13.sp, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontFamily = Barlow, letterSpacing = 0.sp),
    )
}

private val Formas = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun TaQuantoTema(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Escuro else Claro,
        typography = Tipografia,
        shapes = Formas,
        content = conteudo,
    )
}
