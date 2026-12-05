package br.caderno.ui

import br.caderno.Ponto
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Onde ficam as sub-cores de uma cor do anel, em pixels da tela (y para baixo): a cor segurada
 * no pivô, os tons num arco acima dela (do mais claro, à esquerda, ao mais escuro, à direita) e
 * o ✕ embaixo. Se o arco não couber acima, vai para baixo (e o ✕ para cima); se ainda faltar
 * espaço, o conjunto todo se desloca o mínimo para caber.
 */
class GeometriaSubCores(
    val raioTom: Float,
    /** Do pivô ao centro de cada tom. */
    val raioArco: Float,
    val raioPivo: Float,
    val raioX: Float,
    /** Do pivô ao centro do ✕. */
    val distanciaX: Float,
    /** Quanto além da borda de um alvo ainda conta como em cima dele (no ✕, só metade). */
    val tolerancia: Float,
    val quantidade: Int = TonsDeCor.QUANTIDADE,
    /** Ângulo entre o primeiro e o último tom, visto do pivô. */
    val aberturaGraus: Float = 160f,
) {
    data class Leiaute(val pivo: Ponto, val paraCima: Boolean)

    fun posicaoTom(l: Leiaute, k: Int): Ponto {
        val passo = if (quantidade > 1) aberturaGraus / (quantidade - 1) else 0f
        val a = Math.toRadians((-aberturaGraus / 2 + k * passo).toDouble())
        val sentido = if (l.paraCima) -1f else 1f
        return Ponto(l.pivo.x + raioArco * sin(a).toFloat(), l.pivo.y + sentido * raioArco * cos(a).toFloat())
    }

    fun centroX(l: Leiaute) = Ponto(l.pivo.x, l.pivo.y + if (l.paraCima) distanciaX else -distanciaX)

    /** O tom mais próximo de (x, y), se estiver a até [raioTom] + [tolerancia] do centro dele. */
    fun tomNoPonto(l: Leiaute, x: Float, y: Float): Int? {
        var melhor = -1
        var menor = Float.MAX_VALUE
        for (k in 0 until quantidade) {
            val p = posicaoTom(l, k)
            val d = hypot(x - p.x, y - p.y)
            if (d < menor) {
                menor = d
                melhor = k
            }
        }
        return if (melhor >= 0 && menor <= raioTom + tolerancia) melhor else null
    }

    fun noX(l: Leiaute, x: Float, y: Float): Boolean {
        val c = centroX(l)
        return hypot(x - c.x, y - c.y) <= raioX + tolerancia / 2
    }

    fun noPivo(l: Leiaute, x: Float, y: Float) = hypot(x - l.pivo.x, y - l.pivo.y) <= raioPivo + tolerancia

    /** Quanto o conjunto ocupa em volta do pivô (esquerda e topo negativos). */
    fun extensao(paraCima: Boolean): GeometriaAnel.Retangulo {
        val l = Leiaute(Ponto(0f, 0f), paraCima)
        var esquerda = -max(raioPivo, raioX)
        var direita = -esquerda
        var topo = -raioPivo
        var base = raioPivo
        for (k in 0 until quantidade) {
            val p = posicaoTom(l, k)
            esquerda = min(esquerda, p.x - raioTom)
            direita = max(direita, p.x + raioTom)
            topo = min(topo, p.y - raioTom)
            base = max(base, p.y + raioTom)
        }
        val x = centroX(l)
        topo = min(topo, x.y - raioX)
        base = max(base, x.y + raioX)
        return GeometriaAnel.Retangulo(esquerda, topo, direita, base)
    }

    /**
     * O leiaute para a cor que está em [ponto]: o arco para cima, a não ser que para baixo o
     * conjunto precise se deslocar menos (na vertical) para caber.
     */
    fun posicionar(ponto: Ponto, area: GeometriaAnel.Retangulo): Leiaute {
        fun deslocamento(paraCima: Boolean): Float {
            val e = extensao(paraCima)
            return kotlin.math.abs(GeometriaAnel.encaixar(ponto.x, ponto.y, e, area).y - ponto.y)
        }
        val paraCima = deslocamento(true) <= deslocamento(false)
        return Leiaute(GeometriaAnel.encaixar(ponto.x, ponto.y, extensao(paraCima), area), paraCima)
    }

    companion object {
        /** Os tamanhos sugeridos, em dp, já multiplicados pela densidade. */
        fun emDp(densidade: Float, raioPivo: Float) = GeometriaSubCores(
            raioTom = 15f * densidade,
            raioArco = 76f * densidade,
            raioPivo = raioPivo,
            raioX = 16f * densidade,
            distanciaX = 60f * densidade,
            tolerancia = 10f * densidade,
        )
    }
}

/**
 * Quanto tempo a ponta (ou o dedo) está parada sobre o mesmo alvo. A View agenda a verificação;
 * aqui só se guarda o alvo e desde quando. [bloquear] impede que o mesmo alvo dispare de novo
 * até a ponta sair dele.
 */
class Permanencia(val esperaMs: Long) {
    var alvo: Int? = null
        private set
    private var desde = 0L
    private var bloqueado = false

    /** Devolve true se o alvo mudou (a espera recomeçou). */
    fun atualizar(novo: Int?, t: Long): Boolean {
        if (novo == alvo) return false
        alvo = novo
        desde = t
        bloqueado = false
        return true
    }

    /** Quanto falta para [pronto], ou null se não há o que esperar. */
    fun restante(t: Long): Long? = if (alvo == null || bloqueado) null else max(0L, desde + esperaMs - t)

    /** Fração (0..1) do tempo de permanência decorrido para o alvo atual. */
    fun progresso(t: Long): Float =
        if (alvo == null || bloqueado || esperaMs <= 0L) 0f else ((t - desde).toFloat() / esperaMs).coerceIn(0f, 1f)

    fun pronto(t: Long) = alvo != null && !bloqueado && t - desde >= esperaMs

    fun bloquear() {
        bloqueado = true
    }

    fun limpar() {
        alvo = null
        bloqueado = false
    }
}
