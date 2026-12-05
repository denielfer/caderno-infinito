package br.caderno.ui

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class IndicadorAtivo {
    PILULA_SUAVE,
    TONAL_M3,
    BORDA_PRECISA,
}

data class TokensVisual(
    val estilo: EstiloVisual,
    val escuro: Boolean,
    val indicadorAtivo: IndicadorAtivo,
    val fundoJanela: Color,
    val superficieBarra: Color,
    val superficieBarraFlutuante: Color,
    val superficiePainel: Color,
    val superficieGaveta: Color,
    val superficieCard: Color,
    val superficieCardAtivo: Color,
    val borda: Color,
    val bordaForte: Color,
    val acento: Color,
    val sobreAcento: Color,
    val containerAcento: Color,
    val sobreContainerAcento: Color,
    val textoPrincipal: Color,
    val textoSecundario: Color,
    val perigo: Color,
    val containerPerigo: Color,
    val raioBarraFlutuante: Dp,
    val raioBotao: Dp,
    val raioPainel: Dp,
    val raioDialogo: Dp,
    val raioGaveta: Dp,
    val larguraBorda: Dp,
    val elevacaoFlutuante: Dp,
    val densidadeCompacta: Boolean,
    val usarMonoNumeros: Boolean,
)

fun resolverEscuro(modo: ModoTema, sistemaEscuro: Boolean): Boolean = when (modo) {
    ModoTema.SISTEMA -> sistemaEscuro
    ModoTema.CLARO -> false
    ModoTema.ESCURO -> true
}

fun criarColorScheme(estilo: EstiloVisual, escuro: Boolean, context: Context): ColorScheme = when (estilo) {
    EstiloVisual.ESTUDIO -> if (escuro) {
        darkColorScheme(
            primary = Color(0xFF60A5FA),
            onPrimary = Color(0xFF0A1D3A),
            primaryContainer = Color(0xFF1E3150),
            onPrimaryContainer = Color(0xFFDBEAFE),
            secondary = Color(0xFF93C5FD),
            onSecondary = Color(0xFF0F2647),
            secondaryContainer = Color(0xFF1E3150),
            onSecondaryContainer = Color(0xFFDBEAFE),
            background = Color(0xFF18181A),
            onBackground = Color(0xFFF3F4F6),
            surface = Color(0xFF232326),
            onSurface = Color(0xFFF3F4F6),
            surfaceVariant = Color(0xFF2D2D32),
            onSurfaceVariant = Color(0xFFA1A1AA),
            surfaceContainerLowest = Color(0xFF141416),
            surfaceContainerLow = Color(0xFF1D1D20),
            surfaceContainer = Color(0xFF232326),
            surfaceContainerHigh = Color(0xFF2B2B30),
            surfaceContainerHighest = Color(0xFF34343A),
            outline = Color(0xFF52525B),
            outlineVariant = Color(0xFF35353B),
            error = Color(0xFFF87171),
            onError = Color(0xFF450A0A),
            errorContainer = Color(0xFF451A1D),
            onErrorContainer = Color(0xFFFECACA),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF2563EB),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE8F0FE),
            onPrimaryContainer = Color(0xFF173A8A),
            secondary = Color(0xFF3B82F6),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE8F0FE),
            onSecondaryContainer = Color(0xFF1E3A8A),
            background = Color(0xFFFAFAF8),
            onBackground = Color(0xFF18181B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF18181B),
            surfaceVariant = Color(0xFFF2F1EC),
            onSurfaceVariant = Color(0xFF6B7280),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFAFAF8),
            surfaceContainer = Color(0xFFF4F3EE),
            surfaceContainerHigh = Color(0xFFECEAE2),
            surfaceContainerHighest = Color(0xFFE4E1D7),
            outline = Color(0xFFD1CFC5),
            outlineVariant = Color(0xFFE6E4DC),
            error = Color(0xFFDC2626),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D),
        )
    }

    EstiloVisual.MATERIAL_YOU -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (escuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (escuro) {
            darkColorScheme(
                primary = Color(0xFFB4C5FF),
                onPrimary = Color(0xFF162B66),
                primaryContainer = Color(0xFF2E437F),
                onPrimaryContainer = Color(0xFFDAE2FF),
                secondary = Color(0xFFBFC6DC),
                onSecondary = Color(0xFF293042),
                secondaryContainer = Color(0xFF3F4659),
                onSecondaryContainer = Color(0xFFDBE2F9),
                background = Color(0xFF121318),
                onBackground = Color(0xFFE3E2E9),
                surface = Color(0xFF1A1B22),
                onSurface = Color(0xFFE3E2E9),
                surfaceVariant = Color(0xFF2D2F3A),
                onSurfaceVariant = Color(0xFFC5C6D0),
                surfaceContainerLowest = Color(0xFF0D0E13),
                surfaceContainerLow = Color(0xFF191B22),
                surfaceContainer = Color(0xFF1F212A),
                surfaceContainerHigh = Color(0xFF2A2C36),
                surfaceContainerHighest = Color(0xFF353742),
                outline = Color(0xFF8E909A),
                outlineVariant = Color(0xFF44464F),
                error = Color(0xFFFFB4AB),
                onError = Color(0xFF690005),
                errorContainer = Color(0xFF93000A),
                onErrorContainer = Color(0xFFFFDAD6),
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF445996),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFDAE2FF),
                onPrimaryContainer = Color(0xFF001848),
                secondary = Color(0xFF585E72),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFDCE2F9),
                onSecondaryContainer = Color(0xFF151B2C),
                background = Color(0xFFFAF8FF),
                onBackground = Color(0xFF1A1B21),
                surface = Color(0xFFFAF8FF),
                onSurface = Color(0xFF1A1B21),
                surfaceVariant = Color(0xFFE1E2EC),
                onSurfaceVariant = Color(0xFF45464F),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF4F3FA),
                surfaceContainer = Color(0xFFEEEDF4),
                surfaceContainerHigh = Color(0xFFE8E7EF),
                surfaceContainerHighest = Color(0xFFE2E2E9),
                outline = Color(0xFF757680),
                outlineVariant = Color(0xFFC5C6D0),
                error = Color(0xFFBA1A1A),
                onError = Color(0xFFFFFFFF),
                errorContainer = Color(0xFFFFDAD6),
                onErrorContainer = Color(0xFF410002),
            )
        }
    }

    EstiloVisual.TECNICO -> if (escuro) {
        darkColorScheme(
            primary = Color(0xFF818CF8),
            onPrimary = Color(0xFF111333),
            primaryContainer = Color(0xFF26284A),
            onPrimaryContainer = Color(0xFFE0E7FF),
            secondary = Color(0xFFA5B4FC),
            onSecondary = Color(0xFF16193A),
            secondaryContainer = Color(0xFF26284A),
            onSecondaryContainer = Color(0xFFE0E7FF),
            background = Color(0xFF14161B),
            onBackground = Color(0xFFF1F3F7),
            surface = Color(0xFF181B22),
            onSurface = Color(0xFFF1F3F7),
            surfaceVariant = Color(0xFF222631),
            onSurfaceVariant = Color(0xFF9CA3AF),
            surfaceContainerLowest = Color(0xFF101216),
            surfaceContainerLow = Color(0xFF171A20),
            surfaceContainer = Color(0xFF1C1F26),
            surfaceContainerHigh = Color(0xFF242832),
            surfaceContainerHighest = Color(0xFF2C313D),
            outline = Color(0xFF4B5563),
            outlineVariant = Color(0xFF2E3340),
            error = Color(0xFFF87171),
            onError = Color(0xFF450A0A),
            errorContainer = Color(0xFF451A1D),
            onErrorContainer = Color(0xFFFECACA),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5B5CE6),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFECECFF),
            onPrimaryContainer = Color(0xFF1E1E6B),
            secondary = Color(0xFF6366F1),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFECECFF),
            onSecondaryContainer = Color(0xFF1E1E6B),
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF111827),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111827),
            surfaceVariant = Color(0xFFF1F3F7),
            onSurfaceVariant = Color(0xFF4B5563),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFAFBFD),
            surfaceContainer = Color(0xFFF6F7F9),
            surfaceContainerHigh = Color(0xFFECEFF4),
            surfaceContainerHighest = Color(0xFFE2E6EE),
            outline = Color(0xFF9CA3AF),
            outlineVariant = Color(0xFFD6DAE2),
            error = Color(0xFFDC2626),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D),
        )
    }
}

fun criarTokensVisual(estilo: EstiloVisual, escuro: Boolean, scheme: ColorScheme): TokensVisual = when (estilo) {
    EstiloVisual.ESTUDIO -> TokensVisual(
        estilo = estilo,
        escuro = escuro,
        indicadorAtivo = IndicadorAtivo.PILULA_SUAVE,
        fundoJanela = scheme.background,
        superficieBarra = scheme.surface,
        superficieBarraFlutuante = scheme.surface.copy(alpha = 0.96f),
        superficiePainel = scheme.surface,
        superficieGaveta = scheme.surfaceContainerLow,
        superficieCard = scheme.surfaceContainer,
        superficieCardAtivo = scheme.primaryContainer.copy(alpha = if (escuro) 0.55f else 0.72f),
        borda = scheme.outlineVariant,
        bordaForte = scheme.outline,
        acento = scheme.primary,
        sobreAcento = scheme.onPrimary,
        containerAcento = scheme.secondaryContainer,
        sobreContainerAcento = scheme.onSecondaryContainer,
        textoPrincipal = scheme.onSurface,
        textoSecundario = scheme.onSurfaceVariant,
        perigo = scheme.error,
        containerPerigo = scheme.errorContainer,
        raioBarraFlutuante = 28.dp,
        raioBotao = 14.dp,
        raioPainel = 20.dp,
        raioDialogo = 24.dp,
        raioGaveta = 24.dp,
        larguraBorda = 1.dp,
        elevacaoFlutuante = 10.dp,
        densidadeCompacta = false,
        usarMonoNumeros = false,
    )

    EstiloVisual.MATERIAL_YOU -> TokensVisual(
        estilo = estilo,
        escuro = escuro,
        indicadorAtivo = IndicadorAtivo.TONAL_M3,
        fundoJanela = scheme.background,
        superficieBarra = scheme.surfaceContainerHigh,
        superficieBarraFlutuante = scheme.surfaceContainerHigh,
        superficiePainel = scheme.surfaceContainer,
        superficieGaveta = scheme.surfaceContainerLow,
        superficieCard = scheme.surfaceContainer,
        superficieCardAtivo = scheme.secondaryContainer,
        borda = scheme.outlineVariant.copy(alpha = 0.7f),
        bordaForte = scheme.outline,
        acento = scheme.primary,
        sobreAcento = scheme.onPrimary,
        containerAcento = scheme.secondaryContainer,
        sobreContainerAcento = scheme.onSecondaryContainer,
        textoPrincipal = scheme.onSurface,
        textoSecundario = scheme.onSurfaceVariant,
        perigo = scheme.error,
        containerPerigo = scheme.errorContainer,
        raioBarraFlutuante = 32.dp,
        raioBotao = 18.dp,
        raioPainel = 24.dp,
        raioDialogo = 28.dp,
        raioGaveta = 28.dp,
        larguraBorda = 0.5.dp,
        elevacaoFlutuante = 6.dp,
        densidadeCompacta = false,
        usarMonoNumeros = false,
    )

    EstiloVisual.TECNICO -> TokensVisual(
        estilo = estilo,
        escuro = escuro,
        indicadorAtivo = IndicadorAtivo.BORDA_PRECISA,
        fundoJanela = scheme.background,
        superficieBarra = scheme.surfaceContainer,
        superficieBarraFlutuante = scheme.surface,
        superficiePainel = scheme.surface,
        superficieGaveta = scheme.surfaceContainerLow,
        superficieCard = scheme.surfaceContainer,
        superficieCardAtivo = scheme.primaryContainer,
        borda = scheme.outlineVariant,
        bordaForte = scheme.outline,
        acento = scheme.primary,
        sobreAcento = scheme.onPrimary,
        containerAcento = scheme.secondaryContainer,
        sobreContainerAcento = scheme.onSecondaryContainer,
        textoPrincipal = scheme.onSurface,
        textoSecundario = scheme.onSurfaceVariant,
        perigo = scheme.error,
        containerPerigo = scheme.errorContainer,
        raioBarraFlutuante = 12.dp,
        raioBotao = 8.dp,
        raioPainel = 10.dp,
        raioDialogo = 12.dp,
        raioGaveta = 0.dp,
        larguraBorda = 1.dp,
        elevacaoFlutuante = 4.dp,
        densidadeCompacta = true,
        usarMonoNumeros = true,
    )
}

fun tokensParaView(estilo: EstiloVisual, escuro: Boolean, context: Context): TokensVisual {
    val scheme = criarColorScheme(estilo, escuro, context)
    return criarTokensVisual(estilo, escuro, scheme)
}

private val TokensPadrao = criarTokensVisual(
    EstiloVisual.ESTUDIO,
    escuro = false,
    scheme = lightColorScheme(
        primary = Color(0xFF2563EB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE8F0FE),
        onPrimaryContainer = Color(0xFF173A8A),
        secondaryContainer = Color(0xFFE8F0FE),
        onSecondaryContainer = Color(0xFF1E3A8A),
        background = Color(0xFFFAFAF8),
        onBackground = Color(0xFF18181B),
        surface = Color.White,
        onSurface = Color(0xFF18181B),
        surfaceContainerLow = Color(0xFFFAFAF8),
        surfaceContainer = Color(0xFFF4F3EE),
        onSurfaceVariant = Color(0xFF6B7280),
        outline = Color(0xFFD1CFC5),
        outlineVariant = Color(0xFFE6E4DC),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
    ),
)

val LocalTokensVisual = staticCompositionLocalOf { TokensPadrao }

@Composable
private fun animarCorTema(alvo: Color, rotulo: String): Color {
    val animada by animateColorAsState(
        targetValue = alvo,
        animationSpec = tween(CadernoMotion.duracaoTemaMs),
        label = rotulo,
    )
    return animada
}

@Composable
fun CadernoTema(
    estilo: EstiloVisual,
    modoTema: ModoTema,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val escuro = resolverEscuro(modoTema, isSystemInDarkTheme())
    val scheme = criarColorScheme(estilo, escuro, context)
    val base = criarTokensVisual(estilo, escuro, scheme)
    val tokens = base.copy(
        fundoJanela = animarCorTema(base.fundoJanela, "fundoJanela"),
        superficieBarra = animarCorTema(base.superficieBarra, "superficieBarra"),
        superficieBarraFlutuante = animarCorTema(base.superficieBarraFlutuante, "superficieBarraFlutuante"),
        superficiePainel = animarCorTema(base.superficiePainel, "superficiePainel"),
        superficieGaveta = animarCorTema(base.superficieGaveta, "superficieGaveta"),
        superficieCard = animarCorTema(base.superficieCard, "superficieCard"),
        superficieCardAtivo = animarCorTema(base.superficieCardAtivo, "superficieCardAtivo"),
        borda = animarCorTema(base.borda, "borda"),
        bordaForte = animarCorTema(base.bordaForte, "bordaForte"),
        acento = animarCorTema(base.acento, "acento"),
        sobreAcento = animarCorTema(base.sobreAcento, "sobreAcento"),
        containerAcento = animarCorTema(base.containerAcento, "containerAcento"),
        sobreContainerAcento = animarCorTema(base.sobreContainerAcento, "sobreContainerAcento"),
        textoPrincipal = animarCorTema(base.textoPrincipal, "textoPrincipal"),
        textoSecundario = animarCorTema(base.textoSecundario, "textoSecundario"),
        perigo = animarCorTema(base.perigo, "perigo"),
        containerPerigo = animarCorTema(base.containerPerigo, "containerPerigo"),
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalTokensVisual provides tokens) {
            content()
        }
    }
}
