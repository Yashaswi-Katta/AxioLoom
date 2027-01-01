package com.axioloom.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Semantic Umbra palette supporting both Flat Graphite (dark default) and
 * Warm Grey (archival daylight light mode). Contrast ratios meet WCAG 2.2 AA
 * (>= 4.5:1 for normal text and >= 3:1 for focus/control borders).
 */
@Immutable
data class UmbraPalette(
    val bgRecessed: Color,
    val bgCanvas: Color,
    val bgSurface: Color,
    val bgElevated: Color,
    val bgActiveAmber: Color,
    val bgActiveGreen: Color,
    val bgActiveDanger: Color,
    val borderHairline: Color,
    val borderSubtle: Color,
    val borderFocus: Color,
    val borderAmber: Color,
    val borderGreen: Color,
    val borderDanger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentAmber: Color,
    val accentAmberDim: Color,
    val accentGreen: Color,
    val accentInk: Color,
    val accentDanger: Color,
    val gridDot: Color,
    val gridCrosshair: Color,
    val inkPrimary: Color,
    val inkSecondary: Color
)

val DarkUmbraPalette = UmbraPalette(
    bgRecessed = Color(0xFF0B0C0D),
    bgCanvas = Color(0xFF0E0F11),
    bgSurface = Color(0xFF101113),
    bgElevated = Color(0xFF141619),
    bgActiveAmber = Color(0xFF1C1815),
    bgActiveGreen = Color(0xFF111A16),
    bgActiveDanger = Color(0xFF1E1315),
    borderHairline = Color(0xFF202123),
    borderSubtle = Color(0xFF2B2C30),
    borderFocus = Color(0xFF60646E),
    borderAmber = Color(0xFF5E4F3D),
    borderGreen = Color(0xFF2E5444),
    borderDanger = Color(0xFF5E3136),
    textPrimary = Color(0xFFEAEAEA),
    textSecondary = Color(0xFFA5A7AC),
    textMuted = Color(0xFF85888E),
    accentAmber = Color(0xFFF5B459),
    accentAmberDim = Color(0xFFC49758),
    accentGreen = Color(0xFF47A77F),
    accentInk = Color(0xFF2F3136),
    accentDanger = Color(0xFFE0646E),
    gridDot = Color(0xFF2A2B2D),
    gridCrosshair = Color(0xFF5A5D64),
    inkPrimary = Color(0xFFEAEAEA),
    inkSecondary = Color(0xFFF5B459)
)

val LightUmbraPalette = UmbraPalette(
    bgRecessed = Color(0xFFE6E3DD),
    bgCanvas = Color(0xFFF0EDE7),
    bgSurface = Color(0xFFF6F4EF),
    bgElevated = Color(0xFFFBF9F5),
    bgActiveAmber = Color(0xFFEFE8DC),
    bgActiveGreen = Color(0xFFE3ECE7),
    bgActiveDanger = Color(0xFFF3E4E5),
    borderHairline = Color(0xFFDCD8CE),
    borderSubtle = Color(0xFFC4BFB4),
    borderFocus = Color(0xFF7D7970),
    borderAmber = Color(0xFFB58948),
    borderGreen = Color(0xFF6B9E85),
    borderDanger = Color(0xFFB97278),
    textPrimary = Color(0xFF161719),
    textSecondary = Color(0xFF424449),
    textMuted = Color(0xFF62646A),
    accentAmber = Color(0xFF8E540B),
    accentAmberDim = Color(0xFF7C4A0A),
    accentGreen = Color(0xFF1F6649),
    accentInk = Color(0xFFD2CEC4),
    accentDanger = Color(0xFFA42934),
    gridDot = Color(0xFFC9C4B8),
    gridCrosshair = Color(0xFF837F75),
    inkPrimary = Color(0xFF161719),
    inkSecondary = Color(0xFF8E540B)
)

/** Static dark defaults for non-composable callers and backwards compatibility. */
object UmbraColors {
    val BgRecessed = DarkUmbraPalette.bgRecessed
    val BgCanvas = DarkUmbraPalette.bgCanvas
    val BgSurface = DarkUmbraPalette.bgSurface
    val BgElevated = DarkUmbraPalette.bgElevated
    val BgActiveAmber = DarkUmbraPalette.bgActiveAmber
    val BgActiveGreen = DarkUmbraPalette.bgActiveGreen
    val BorderHairline = DarkUmbraPalette.borderHairline
    val BorderSubtle = DarkUmbraPalette.borderSubtle
    val BorderFocus = DarkUmbraPalette.borderFocus
    val BorderAmber = DarkUmbraPalette.borderAmber
    val BorderGreen = DarkUmbraPalette.borderGreen
    val TextPrimary = DarkUmbraPalette.textPrimary
    val TextSecondary = DarkUmbraPalette.textSecondary
    val TextMuted = DarkUmbraPalette.textMuted
    val AccentAmber = DarkUmbraPalette.accentAmber
    val AccentAmberDim = DarkUmbraPalette.accentAmberDim
    val AccentGreen = DarkUmbraPalette.accentGreen
    val AccentInk = DarkUmbraPalette.accentInk
    val AccentDanger = DarkUmbraPalette.accentDanger
    val GridDot = DarkUmbraPalette.gridDot
    val GridCrosshair = DarkUmbraPalette.gridCrosshair
}

/** Strict Umbra corner radii (0dp bands, 2dp canvas, 3dp controls, 4dp wells/dialogs). */
object UmbraRadii {
    val None = 0.dp
    val Xs = 2.dp
    val Sm = 3.dp
    val Md = 4.dp
}

/**
 * Tactile precision motion tokens combining Umbra's zero-overshoot restraint
 * with Emil Kowalski's spring physics and enter/exit asymmetry.
 */
object UmbraMotion {
    const val FAST_MS = 120
    const val ENTER_MS = 180
    const val EXIT_MS = 130

    val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val EaseOutQuart = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun <T> latchColorSpec(reducedMotion: Boolean) =
        tween<T>(durationMillis = if (reducedMotion) 1 else FAST_MS, easing = EaseOutExpo)

    fun <T> enterSpec(reducedMotion: Boolean) =
        tween<T>(durationMillis = if (reducedMotion) 1 else ENTER_MS, easing = EaseOutExpo)

    fun <T> exitSpec(reducedMotion: Boolean) =
        tween<T>(durationMillis = if (reducedMotion) 1 else EXIT_MS, easing = EaseOutQuart)

    fun pressSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
    } else {
        spring<Float>(stiffness = 460f, dampingRatio = 0.88f)
    }

    fun panelSpring(reducedMotion: Boolean) = if (reducedMotion) {
        spring<Float>(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
    } else {
        spring<Float>(stiffness = 320f, dampingRatio = 0.92f)
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    fun readScale(): Boolean = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) <= 0f
    }.getOrDefault(false)

    val reduced = androidx.compose.runtime.remember(context) {
        androidx.compose.runtime.mutableStateOf(readScale())
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                reduced.value = readScale()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return reduced.value
}

/** Bimodal Umbra typography helpers: grotesque sans for UI, tracked tabular mono for metadata. */
object UmbraTextStyles {
    val Taxonomy = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 9.sp,
        lineHeight = 11.sp,
        letterSpacing = 1.6.sp,
        fontFeatureSettings = "tnum"
    )

    val Telemetry = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 1.4.sp,
        fontFeatureSettings = "tnum"
    )

    val Readout = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    )

    val SymbolicPrefix = TextStyle(
        fontFamily = FontFamily.Serif,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 16.sp
    )
}

private val UmbraTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.05.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.05.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum"
    )
)

private val UmbraShapes = Shapes(
    extraSmall = RoundedCornerShape(UmbraRadii.Xs),
    small = RoundedCornerShape(UmbraRadii.Sm),
    medium = RoundedCornerShape(UmbraRadii.Md),
    large = RoundedCornerShape(UmbraRadii.Md),
    extraLarge = RoundedCornerShape(UmbraRadii.Md)
)

val LocalUmbraColors = staticCompositionLocalOf { DarkUmbraPalette }
val LocalUmbraIsDark = staticCompositionLocalOf { true }

object UmbraTheme {
    val colors: UmbraPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalUmbraColors.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalUmbraIsDark.current
}

private fun toColorScheme(p: UmbraPalette, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = p.accentAmber,
        onPrimary = p.bgRecessed,
        secondary = p.textSecondary,
        onSecondary = p.bgSurface,
        background = p.bgCanvas,
        onBackground = p.textPrimary,
        surface = p.bgSurface,
        onSurface = p.textPrimary,
        surfaceVariant = p.bgElevated,
        onSurfaceVariant = p.textSecondary,
        surfaceContainer = p.bgElevated,
        error = p.accentDanger,
        onError = p.textPrimary,
        outline = p.borderSubtle,
        outlineVariant = p.borderHairline
    )
} else {
    lightColorScheme(
        primary = p.accentAmber,
        onPrimary = p.bgElevated,
        secondary = p.textSecondary,
        onSecondary = p.bgSurface,
        background = p.bgCanvas,
        onBackground = p.textPrimary,
        surface = p.bgSurface,
        onSurface = p.textPrimary,
        surfaceVariant = p.bgElevated,
        onSurfaceVariant = p.textSecondary,
        surfaceContainer = p.bgElevated,
        error = p.accentDanger,
        onError = p.bgElevated,
        outline = p.borderSubtle,
        outlineVariant = p.borderHairline
    )
}

@Composable
fun AxioLoomTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkUmbraPalette else LightUmbraPalette
    CompositionLocalProvider(
        LocalUmbraColors provides palette,
        LocalUmbraIsDark provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = toColorScheme(palette, darkTheme),
            typography = UmbraTypography,
            shapes = UmbraShapes,
            content = content
        )
    }
}
