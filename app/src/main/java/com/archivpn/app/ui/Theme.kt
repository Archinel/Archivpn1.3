package com.archivpn.app.ui

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/*
 * Identité visuelle d'Archivpn : « nuit et or ».
 *  - Nuit  : bleu encre profond, fond de toute l'application
 *  - Or    : champagne, seule couleur d'accent (actions, sélection, titres de section)
 *  - États : émeraude = connecté, corail = erreur ; l'or tourne pendant la connexion
 *  - Titres en serif (élégance), texte en sans-serif, journal en monospace
 * Un seul élément spectaculaire : l'orbe de connexion de l'accueil. Le reste reste calme.
 */
val Bg = Color(0xFF0A1226)          // Nuit
val CardBg = Color(0xFF111B35)      // Encre (panneaux)
val Raised = Color(0xFF1A2748)      // Encre claire (sélection, champs)
val Hairline = Color(0x24FFFFFF)    // filets
val Gold = Color(0xFFE6BC63)        // Or champagne
val Ivory = Color(0xFFF3EEE2)       // texte principal
val Muted = Color(0xFF94A0BE)       // texte secondaire
val Sky = Color(0xFF74C7EC)         // téléchargement
val Rose = Color(0xFFE79AB8)        // envoi

// Anciens noms conservés : d'autres fichiers (journal généré par le workflow) les utilisent.
val Neon = Gold
val Magenta = Rose
val Green = Color(0xFF3DDBA5)       // émeraude : connecté
val Red = Color(0xFFFF7468)         // corail : erreur

private val Serif = FontFamily.Serif

val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun ArchivpnTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            w.statusBarColor = android.graphics.Color.parseColor("#0A1226")
            w.navigationBarColor = android.graphics.Color.parseColor("#0D1730")
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = false
            c.isAppearanceLightNavigationBars = false
        }
    }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold, onPrimary = Bg,
            secondary = Rose, onSecondary = Bg,
            tertiary = Sky,
            background = Bg, onBackground = Ivory,
            surface = CardBg, onSurface = Ivory,
            surfaceVariant = Raised, onSurfaceVariant = Muted,
            surfaceContainerLow = CardBg, surfaceContainer = CardBg,
            surfaceContainerHigh = Raised, surfaceContainerHighest = Raised,
            outline = Color(0x40FFFFFF), outlineVariant = Hairline,
            error = Red, onError = Bg
        ),
        typography = AppTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}

/** Panneau : surface encre, filet fin. Sert à regrouper un ensemble cohérent (liste, réglages). */
@Composable
fun NeonCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(CardBg)
            .border(BorderStroke(1.dp, Hairline), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

/** En-tête d'écran : titre serif + une phrase qui dit à quoi sert l'écran. */
@Composable
fun ScreenHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Ivory)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = Gold)
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, color = Hairline)
}
