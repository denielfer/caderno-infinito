package br.caderno

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.EasingFunction
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import br.caderno.modelo.ESPESSURA_MAX
import br.caderno.modelo.ESPESSURA_MIN
import br.caderno.modelo.Estilo
import br.caderno.modelo.LAPIS_ESPESSURA_MAX
import br.caderno.modelo.LAPIS_ESPESSURA_MIN
import br.caderno.modelo.LAPIS_OPACIDADE_MIN
import br.caderno.modelo.LAPIS_SEM_PRESSAO_ESPESSURA
import br.caderno.modelo.LAPIS_SEM_PRESSAO_OPACIDADE
import br.caderno.modelo.TipoPincel

/**
 * Quanta pressão (0 a 1, como o Android entrega) já dá o traço mais grosso.
 * A caneta da Xiaomi manda valores baixos na escrita normal (por volta de 0,05 a 0,3), e o
 * pincel pronto do Ink espera a faixa inteira até 1, por isso quase não variava.
 */
enum class Sensibilidade(val rotulo: String, val pressaoMaxima: Float) {
    ALTA("Sensível", 0.2f),
    MEDIA("Normal", 0.35f),
    BAIXA("Firme", 0.6f),
}

/** Famílias de pincel do Ink para cada [TipoPincel], guardadas para não recriar a cada traço. */
@OptIn(ExperimentalInkCustomBrushApi::class)
object Pinceis {
    /** Tolerância da malha do traço, em unidades do mundo (dp). */
    private const val EPSILON = 0.03f

    private val cache = HashMap<Pair<TipoPincel, Float>, BrushFamily>()

    @Synchronized
    fun familia(tipo: TipoPincel, pressaoMaxima: Float): BrushFamily {
        val chave = tipo to (if (tipo.usaPressao) pressaoMaxima else 0f)
        return cache.getOrPut(chave) {
            when (tipo) {
                TipoPincel.CANETA -> canetaPressao(pressaoMaxima)
                TipoPincel.MARCADOR -> StockBrushes.marker()
                TipoPincel.MARCA_TEXTO -> StockBrushes.highlighter(SelfOverlap.DISCARD)
                TipoPincel.LAPIS -> lapis(pressaoMaxima)
                TipoPincel.LAPIS_SEM_PRESSAO -> BrushFamily(BrushTip(), BrushPaint())
            }
        }
    }

    fun brush(estilo: Estilo, cor: Int): Brush {
        var tamanho = estilo.tamanho
        var c = cor
        if (estilo.tipo == TipoPincel.LAPIS_SEM_PRESSAO) {
            // O lápis travado a 90%: espessura e opacidade fixas, as do lápis comum nessa pressão.
            tamanho *= LAPIS_SEM_PRESSAO_ESPESSURA
            val alfa = Math.round((c ushr 24) * LAPIS_SEM_PRESSAO_OPACIDADE)
            c = (c and 0x00FFFFFF) or (alfa shl 24)
        }
        return Brush.createWithColorIntArgb(familia(estilo.tipo, estilo.pressaoMaxima), c, tamanho, EPSILON)
    }

    /** Caneta com a pressão mapeada para [0, pressaoMaxima], com uma suavização curta (aprovada na fase 0). */
    @OptIn(ExperimentalInkCustomBrushApi::class)
    private fun canetaPressao(pressaoMaxima: Float): BrushFamily {
        val pressao = comportamento(pressaoMaxima, BrushBehavior.Target.SIZE_MULTIPLIER, ESPESSURA_MIN, ESPESSURA_MAX)
        return BrushFamily(BrushTip(behaviors = listOf(pressao)), BrushPaint())
    }

    /** Lápis: fino, a pressão muda pouco a espessura e bastante a opacidade (sem textura por ora). */
    @OptIn(ExperimentalInkCustomBrushApi::class)
    private fun lapis(pressaoMaxima: Float): BrushFamily {
        val tamanho = comportamento(pressaoMaxima, BrushBehavior.Target.SIZE_MULTIPLIER, LAPIS_ESPESSURA_MIN, LAPIS_ESPESSURA_MAX)
        val opacidade = comportamento(pressaoMaxima, BrushBehavior.Target.OPACITY_MULTIPLIER, LAPIS_OPACIDADE_MIN, 1f)
        return BrushFamily(BrushTip(behaviors = listOf(tamanho, opacidade)), BrushPaint())
    }

    private fun comportamento(pressaoMaxima: Float, alvo: BrushBehavior.Target, min: Float, max: Float) = BrushBehavior(
        BrushBehavior.Source.NORMALIZED_PRESSURE,
        alvo,
        0f,
        pressaoMaxima,
        min,
        max,
        BrushBehavior.OutOfRange.CLAMP,
        EasingFunction.Predefined.EASE_OUT,
        25L,
        setOf(InputToolType.STYLUS),
        null,
    )
}
