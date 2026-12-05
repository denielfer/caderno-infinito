package br.caderno.ui

import br.caderno.Ponto
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Geometria do anel de cores rápidas e da roda de cores, em pixels da tela (y para baixo).
 * Não usa nada do Android, para rodar nos testes da JVM. Não guarda estado: tudo é relativo
 * ao centro do anel, que a View guarda e passa a cada chamada.
 *
 * Os espaços do anel começam no topo e seguem no sentido horário. Logo abaixo do anel fica o
 * botãozinho da roda (com a roda fechada) e, com ela aberta, o painel da roda: amostra à
 * esquerda, roda no meio, faixa de brilho à direita.
 *
 * Na roda, o matiz é o ângulo a partir da direita, no sentido horário da tela (o mesmo do
 * SweepGradient), e a saturação é a distância ao centro (0 no meio, 1 na borda).
 */
class GeometriaAnel(
    val raioAnel: Float,
    val raioCor: Float,
    val raioRoda: Float,
    val larguraFaixa: Float,
    val raioAmostra: Float,
    val raioBotaoRoda: Float,
    /** Folga entre as peças (anel, painel da roda, colunas). */
    val espaco: Float,
    /** Quanto além da borda de um alvo ainda conta como em cima dele. */
    val tolerancia: Float,
    val quantidade: Int = 8,
) {
    /** Retângulo em pixels; também serve de extensão relativa ao centro (esquerda e topo negativos). */
    data class Retangulo(val esquerda: Float, val topo: Float, val direita: Float, val base: Float) {
        val largura get() = direita - esquerda
        val altura get() = base - topo

        fun contem(x: Float, y: Float, folga: Float = 0f) =
            x >= esquerda - folga && x <= direita + folga && y >= topo - folga && y <= base + folga
    }

    /** Do centro do anel até a borda de fora dos círculos de cor. */
    val raioExterno: Float get() = raioAnel + raioCor

    /** Largura das colunas dos lados da roda (amostra à esquerda, faixa de brilho à direita). */
    val colunaLateral: Float get() = max(larguraFaixa, 2 * raioAmostra)

    // --- Anel ---

    fun posicaoEspaco(centro: Ponto, i: Int): Ponto {
        val a = 2 * PI * i / quantidade
        return Ponto(centro.x + raioAnel * sin(a).toFloat(), centro.y - raioAnel * cos(a).toFloat())
    }

    /** O espaço mais próximo de (x, y), se estiver a até [raioCor] + [tolerancia] do centro dele. */
    fun espacoNoPonto(centro: Ponto, x: Float, y: Float): Int? {
        var melhor = -1
        var menor = Float.MAX_VALUE
        for (i in 0 until quantidade) {
            val p = posicaoEspaco(centro, i)
            val d = hypot(x - p.x, y - p.y)
            if (d < menor) {
                menor = d
                melhor = i
            }
        }
        return if (melhor >= 0 && menor <= raioCor + tolerancia) melhor else null
    }

    /** Dentro do disco do anel (cores, vãos entre elas e o meio). */
    fun dentroDoAnel(centro: Ponto, x: Float, y: Float) =
        hypot(x - centro.x, y - centro.y) <= raioExterno + tolerancia

    /**
     * A zona que abre a roda quando a caneta pairando chega nela: além do alcance do anel
     * (a mesma distância em que um espaço deixa de ser apontado, então as duas nunca se
     * sobrepõem) e a até [SETOR_RODA_GRAUS] da direção "para baixo".
     */
    fun naZonaDaRoda(centro: Ponto, x: Float, y: Float): Boolean {
        val dx = x - centro.x
        val dy = y - centro.y
        if (hypot(dx, dy) <= raioExterno + tolerancia) return false
        val desvio = Math.toDegrees(atan2(abs(dx).toDouble(), dy.toDouble()))
        return desvio <= SETOR_RODA_GRAUS
    }

    fun centroBotaoRoda(centro: Ponto) = Ponto(centro.x, centro.y + raioExterno + espaco + raioBotaoRoda)

    fun noBotaoRoda(centro: Ponto, x: Float, y: Float): Boolean {
        val b = centroBotaoRoda(centro)
        return hypot(x - b.x, y - b.y) <= raioBotaoRoda + tolerancia
    }

    // --- Roda ---

    fun centroRoda(centro: Ponto) = Ponto(centro.x, centro.y + raioExterno + 2 * espaco + raioRoda)

    /** O fundo do painel da roda (com a amostra e a faixa de brilho). */
    fun painelRoda(centro: Ponto): Retangulo {
        val r = centroRoda(centro)
        val meia = raioRoda + 2 * espaco + colunaLateral
        return Retangulo(r.x - meia, centro.y + raioExterno + espaco, r.x + meia, r.y + raioRoda + espaco)
    }

    fun faixaBrilho(centro: Ponto): Retangulo {
        val r = centroRoda(centro)
        val esquerda = r.x + raioRoda + espaco + (colunaLateral - larguraFaixa) / 2
        return Retangulo(esquerda, r.y - raioRoda, esquerda + larguraFaixa, r.y + raioRoda)
    }

    /** A amostra da cor escolhida, no canto de cima à esquerda da roda (perto do anel, para arrastar). */
    fun centroAmostra(centro: Ponto): Ponto {
        val r = centroRoda(centro)
        return Ponto(r.x - raioRoda - espaco - colunaLateral / 2, r.y - raioRoda + raioAmostra)
    }

    fun naRoda(centro: Ponto, x: Float, y: Float, folga: Float = 0f): Boolean {
        val r = centroRoda(centro)
        return hypot(x - r.x, y - r.y) <= raioRoda + folga
    }

    fun naFaixa(centro: Ponto, x: Float, y: Float, folga: Float = 0f) = faixaBrilho(centro).contem(x, y, folga)

    fun naAmostra(centro: Ponto, x: Float, y: Float, folga: Float = 0f): Boolean {
        val a = centroAmostra(centro)
        return hypot(x - a.x, y - a.y) <= raioAmostra + folga
    }

    /** Onde fica na roda a cor de matiz [h] (graus) e saturação [s] (0..1). */
    fun pontoNaRoda(centro: Ponto, h: Float, s: Float): Ponto {
        val r = centroRoda(centro)
        val a = Math.toRadians(h.toDouble())
        val d = s.coerceIn(0f, 1f) * raioRoda
        return Ponto(r.x + d * cos(a).toFloat(), r.y + d * sin(a).toFloat())
    }

    /** Matiz (graus, 0..360) e saturação (0..1) sob (x, y); fora da roda, a saturação fica em 1. */
    fun matizSaturacao(centro: Ponto, x: Float, y: Float): FloatArray {
        val r = centroRoda(centro)
        val dx = x - r.x
        val dy = y - r.y
        return floatArrayOf(matizDoVetor(dx, dy), min(hypot(dx, dy) / raioRoda, 1f))
    }

    /** Brilho (0..1) na altura [y] da faixa: 1 em cima, 0 embaixo; fora dela, o valor da ponta. */
    fun brilhoNaFaixa(centro: Ponto, y: Float): Float {
        val f = faixaBrilho(centro)
        return (1f - (y - f.topo) / f.altura).coerceIn(0f, 1f)
    }

    fun yNaFaixa(centro: Ponto, brilho: Float): Float {
        val f = faixaBrilho(centro)
        return f.topo + (1f - brilho.coerceIn(0f, 1f)) * f.altura
    }

    // --- Encaixe na tela ---

    /**
     * Quanto o conjunto ocupa em volta do centro do anel. [comBotao]: o botãozinho da roda
     * embaixo; [comRoda]: o painel da roda inteiro.
     */
    fun extensao(comBotao: Boolean, comRoda: Boolean): Retangulo {
        val origem = Ponto(0f, 0f)
        if (comRoda) {
            val p = painelRoda(origem)
            return Retangulo(min(-raioExterno, p.esquerda), -raioExterno, max(raioExterno, p.direita), p.base)
        }
        val base = if (comBotao) raioExterno + espaco + 2 * raioBotaoRoda else raioExterno
        return Retangulo(-raioExterno, -raioExterno, raioExterno, base)
    }

    /** O centro mais perto de (x, y) com que o conjunto cabe inteiro em [area]. */
    fun ajustarCentro(x: Float, y: Float, area: Retangulo, comBotao: Boolean, comRoda: Boolean): Ponto =
        encaixar(x, y, extensao(comBotao, comRoda), area)

    companion object {
        /** Meia abertura, em graus, do setor abaixo do anel que abre a roda. */
        const val SETOR_RODA_GRAUS = 35.0

        /** Os tamanhos sugeridos, em dp, já multiplicados pela densidade. */
        fun emDp(densidade: Float) = GeometriaAnel(
            raioAnel = 72f * densidade,
            raioCor = 24f * densidade,
            raioRoda = 110f * densidade,
            larguraFaixa = 28f * densidade,
            raioAmostra = 22f * densidade,
            raioBotaoRoda = 14f * densidade,
            espaco = 14f * densidade,
            tolerancia = 10f * densidade,
        )

        /**
         * Desloca (x, y) o mínimo para que [extensao] (relativa ao centro) caiba em [area].
         * Num eixo em que não cabe de jeito nenhum, centraliza.
         */
        fun encaixar(x: Float, y: Float, extensao: Retangulo, area: Retangulo): Ponto {
            fun eixo(v: Float, extMenor: Float, extMaior: Float, menor: Float, maior: Float): Float {
                val minimo = menor - extMenor
                val maximo = maior - extMaior
                return if (minimo > maximo) (minimo + maximo) / 2 else v.coerceIn(minimo, maximo)
            }
            return Ponto(
                eixo(x, extensao.esquerda, extensao.direita, area.esquerda, area.direita),
                eixo(y, extensao.topo, extensao.base, area.topo, area.base),
            )
        }

        /** Ângulo do vetor em graus, 0..360, a partir da direita no sentido horário da tela. */
        fun matizDoVetor(dx: Float, dy: Float): Float {
            val g = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            return if (g < 0f) g + 360f else if (g >= 360f) g - 360f else g
        }

        /** HSV (h em graus, s e v em 0..1) para ARGB opaco; feito à mão para rodar na JVM. */
        fun hsvParaArgb(h: Float, s: Float, v: Float): Int {
            val hh = ((h % 360f) + 360f) % 360f / 60f
            val ss = s.coerceIn(0f, 1f)
            val vv = v.coerceIn(0f, 1f)
            val setor = floor(hh).toInt() % 6
            val f = hh - floor(hh)
            val p = vv * (1f - ss)
            val q = vv * (1f - ss * f)
            val t = vv * (1f - ss * (1f - f))
            return when (setor) {
                0 -> argb(vv, t, p)
                1 -> argb(q, vv, p)
                2 -> argb(p, vv, t)
                3 -> argb(p, q, vv)
                4 -> argb(t, p, vv)
                else -> argb(vv, p, q)
            }
        }

        /** ARGB (o alfa é ignorado) para [h (graus), s, v]. Sem matiz definido (cinzas), h = 0. */
        fun argbParaHsv(cor: Int): FloatArray {
            val r = ((cor shr 16) and 0xFF) / 255f
            val g = ((cor shr 8) and 0xFF) / 255f
            val b = (cor and 0xFF) / 255f
            val maior = max(r, max(g, b))
            val menor = min(r, min(g, b))
            val d = maior - menor
            val s = if (maior <= 0f) 0f else d / maior
            var h = when {
                d <= 0f -> 0f
                maior == r -> 60f * (((g - b) / d) % 6f)
                maior == g -> 60f * ((b - r) / d + 2f)
                else -> 60f * ((r - g) / d + 4f)
            }
            if (h < 0f) h += 360f
            return floatArrayOf(h, s, maior)
        }

        private fun argb(r: Float, g: Float, b: Float) =
            (0xFF shl 24) or (canal(r) shl 16) or (canal(g) shl 8) or canal(b)

        private fun canal(x: Float) = (x * 255f).roundToInt().coerceIn(0, 255)
    }
}

/**
 * Qual ponto da roda a pessoa "quis" quando arrasta de dentro dela até o anel: o caminho
 * até a borda passa por outras cores, então o trecho final rápido não conta. Vale o último
 * ponto em que a ponta andava devagar (ajuste fino ou parada); se ela entrou e saiu sem
 * desacelerar, vale o ponto onde encostou ([reiniciar] com firme = true) ou nenhum (null).
 *
 * [velocidadeFirme] em pixels por ms; a velocidade de cada ponto é medida até o ponto que
 * vem [janelaMs] depois (ou até o último, se a saída vier antes disso).
 */
class RastroNaRoda(private val velocidadeFirme: Float, private val janelaMs: Long = 50) {
    private class Marca(val t: Long, val x: Float, val y: Float)

    private val marcas = ArrayList<Marca>()
    private var firmeNoInicio = false

    fun reiniciar(t: Long, x: Float, y: Float, firme: Boolean) {
        marcas.clear()
        marcas.add(Marca(t, x, y))
        firmeNoInicio = firme
    }

    fun adicionar(t: Long, x: Float, y: Float) {
        if (marcas.size >= MAXIMO) {
            marcas.removeAt(0)
            firmeNoInicio = false
        }
        marcas.add(Marca(t, x, y))
    }

    /** Chame quando a ponta sair da roda, com o primeiro ponto já fora dela. */
    fun pontoFirme(tSaida: Long, xSaida: Float, ySaida: Float): Ponto? {
        if (marcas.isEmpty()) return null
        val todas = marcas + Marca(tSaida, xSaida, ySaida)
        for (i in marcas.indices.reversed()) {
            val a = todas[i]
            var k = i + 1
            while (k < todas.lastIndex && todas[k].t - a.t < janelaMs) k++
            val b = todas[k]
            val dt = max(b.t - a.t, DT_MINIMO_MS).toFloat()
            if (hypot(b.x - a.x, b.y - a.y) / dt <= velocidadeFirme) return Ponto(a.x, a.y)
        }
        return if (firmeNoInicio) Ponto(marcas[0].x, marcas[0].y) else null
    }

    private companion object {
        const val MAXIMO = 1024

        /** Eventos com o mesmo horário (ou quase) dariam velocidade infinita. */
        const val DT_MINIMO_MS = 8L
    }
}
