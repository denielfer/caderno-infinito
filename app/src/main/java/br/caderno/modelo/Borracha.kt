package br.caderno.modelo

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/**
 * Borracha e laço: geometria pura sobre a [Cena], sem Android.
 * A borracha é um círculo em coordenadas do mundo; cada traço é testado nas suas
 * coordenadas locais (o raio é dividido pela escala do traço).
 */
object Borracha {
    /** Com o tamanho pela pressão: de leve a borracha fica com esta fração do tamanho escolhido. */
    const val FRACAO_MINIMA = 0.25f

    /**
     * Diâmetro da borracha para a [pressao] (0..1) quando o tamanho segue a pressão: o tamanho
     * escolhido é o máximo, alcançado em [pressaoCheia] (a mesma sensibilidade da caneta: a
     * caneta Xiaomi manda só uns 0,05–0,3 escrevendo normal); encostando de leve fica em
     * [FRACAO_MINIMA]. Pressão NaN (pairando) dá o tamanho cheio.
     */
    fun diametroPelaPressao(escolhido: Float, pressao: Float, pressaoCheia: Float): Float {
        val p = if (pressao.isNaN() || pressaoCheia <= 0f) 1f else (pressao / pressaoCheia).coerceIn(0f, 1f)
        return escolhido * (FRACAO_MINIMA + (1f - FRACAO_MINIMA) * p)
    }

    /** Traços e caixas de texto visíveis que o círculo toca (borracha de traço inteiro). */
    fun atingidos(cena: Cena, x: Float, y: Float, raio: Float, camada: String? = null): List<IdElemento> =
        cena.indice.consultar(Retangulo.centrado(x, y, raio)).filter { id ->
            val el = cena.elemento(id)?.takeIf { it.visivel } ?: return@filter false
            if (camada != null && cena.camadaDe(id) != camada) return@filter false
            // O que é de uma página só se apaga onde se vê (dentro dela).
            if (!cena.cortePermite(el, x, y)) return@filter false
            when (el) {
                is Traco -> toca(el, x, y, raio)
                is CaixaTexto -> toca(el, x, y, raio)
                else -> false
            }
        }

    fun toca(t: CaixaTexto, x: Float, y: Float, raio: Float): Boolean {
        val (lx, ly, lr) = paraLocal(t, x, y, raio) ?: return false
        val px = lx.coerceIn(0f, t.largura)
        val py = ly.coerceIn(0f, t.altura)
        return hypot(lx - px, ly - py) <= lr
    }

    fun toca(t: Traco, x: Float, y: Float, raio: Float): Boolean {
        val local = paraLocal(t, x, y, raio) ?: return false
        val (lx, ly, lr) = local
        val e = t.entradas
        if (e.tamanho == 1) return hypot(e.xs[0] - lx, e.ys[0] - ly) <= lr + t.estilo.meiaLargura(e.pressao(0))
        for (i in 0 until e.tamanho - 1) {
            val hw = max(t.estilo.meiaLargura(e.pressao(i)), t.estilo.meiaLargura(e.pressao(i + 1)))
            if (Geo.distanciaSegmento(lx, ly, e.xs[i], e.ys[i], e.xs[i + 1], e.ys[i + 1]) <= lr + hw) return true
        }
        return false
    }

    /**
     * Borracha parcial: devolve os pedaços que sobram do traço (em coordenadas locais, mesmo pincel),
     * lista vazia se o traço some inteiro, ou null se o círculo não tirou nenhum ponto.
     * Segmentos perto do círculo são subdivididos (passo de 1/3 do raio) para o corte cair na borda.
     */
    fun cortar(t: Traco, x: Float, y: Float, raio: Float): List<Entradas>? {
        val (lx, ly, lr) = paraLocal(t, x, y, raio) ?: return null
        return cortarLocal(t.entradas, t.estilo, lx, ly, lr)
    }

    fun cortarLocal(e: Entradas, estilo: Estilo, lx: Float, ly: Float, lr: Float): List<Entradas>? {
        if (e.tamanho == 0) return null
        val pontos = Densos(e)
        val passo = max(lr / 3f, 0.25f)
        val alcance = lr + estilo.meiaLarguraMaxima
        for (i in 0 until e.tamanho) {
            pontos.copiar(i)
            if (i == e.tamanho - 1) break
            val comp = hypot(e.xs[i + 1] - e.xs[i], e.ys[i + 1] - e.ys[i])
            if (comp <= passo) continue
            if (Geo.distanciaSegmento(lx, ly, e.xs[i], e.ys[i], e.xs[i + 1], e.ys[i + 1]) > alcance) continue
            val k = ceil(comp / passo).toInt().coerceAtMost(400)
            for (j in 1 until k) pontos.interpolar(i, j.toFloat() / k)
        }

        val dentro = BooleanArray(pontos.n) { i ->
            hypot(pontos.xs[i] - lx, pontos.ys[i] - ly) < lr + 0.5f * estilo.meiaLargura(pontos.pressao(i))
        }
        if (dentro.none { it }) return null

        val pedacos = ArrayList<Entradas>()
        var inicio = -1
        for (i in 0..pontos.n) {
            val fora = i < pontos.n && !dentro[i]
            if (fora && inicio < 0) inicio = i
            if (!fora && inicio >= 0) {
                if (i - inicio >= 2) pontos.pedaco(inicio, i)?.let { pedacos += it }
                inicio = -1
            }
        }
        return pedacos
    }

    data class PontoLocal(val x: Float, val y: Float, val raio: Float)

    fun paraLocal(el: Elemento, x: Float, y: Float, raio: Float): PontoLocal? {
        val tr = el.props.transformacao
        if (tr.identidade) return PontoLocal(x, y, raio)
        val inv = tr.inversa() ?: return null
        return PontoLocal(inv.x(x, y), inv.y(x, y), raio / tr.escalaMedia)
    }

    /** Lista de amostras que cresce: as originais mais as interpoladas. */
    private class Densos(private val e: Entradas) {
        var n = 0
        var xs = FloatArray(e.tamanho * 2)
        var ys = FloatArray(e.tamanho * 2)
        var ts = LongArray(e.tamanho * 2)
        var ps = e.pressoes?.let { FloatArray(e.tamanho * 2) }
        var inc = e.inclinacoes?.let { FloatArray(e.tamanho * 2) }
        var ori = e.orientacoes?.let { FloatArray(e.tamanho * 2) }

        fun pressao(i: Int) = ps?.get(i) ?: -1f

        private fun garantir() {
            if (n < xs.size) return
            val novo = xs.size * 2
            xs = xs.copyOf(novo); ys = ys.copyOf(novo); ts = ts.copyOf(novo)
            ps = ps?.copyOf(novo); inc = inc?.copyOf(novo); ori = ori?.copyOf(novo)
        }

        fun copiar(i: Int) {
            garantir()
            xs[n] = e.xs[i]; ys[n] = e.ys[i]; ts[n] = e.tempos[i]
            ps?.set(n, e.pressoes!![i]); inc?.set(n, e.inclinacoes!![i]); ori?.set(n, e.orientacoes!![i])
            n++
        }

        fun interpolar(i: Int, f: Float) {
            garantir()
            fun l(a: Float, b: Float) = a + (b - a) * f
            xs[n] = l(e.xs[i], e.xs[i + 1]); ys[n] = l(e.ys[i], e.ys[i + 1])
            ts[n] = e.tempos[i] + ((e.tempos[i + 1] - e.tempos[i]) * f).toLong()
            ps?.set(n, l(e.pressoes!![i], e.pressoes[i + 1]))
            inc?.set(n, l(e.inclinacoes!![i], e.inclinacoes[i + 1]))
            ori?.set(n, l(e.orientacoes!![i], e.orientacoes[i + 1]))
            n++
        }

        /** Amostras [de, ate), sem repetir amostra idêntica seguida (o Ink recusa). */
        fun pedaco(de: Int, ate: Int): Entradas? {
            val idx = ArrayList<Int>(ate - de)
            for (i in de until ate) {
                val ult = idx.lastOrNull()
                if (ult != null && xs[ult] == xs[i] && ys[ult] == ys[i] && ts[ult] == ts[i]) continue
                idx += i
            }
            if (idx.size < 2) return null
            val m = idx.size
            return Entradas(
                FloatArray(m) { xs[idx[it]] }, FloatArray(m) { ys[idx[it]] }, LongArray(m) { ts[idx[it]] },
                ps?.let { p -> FloatArray(m) { p[idx[it]] } },
                inc?.let { p -> FloatArray(m) { p[idx[it]] } },
                ori?.let { p -> FloatArray(m) { p[idx[it]] } },
                e.ferramenta, e.unidadeCm, e.semente,
            )
        }
    }
}

object Laco {
    /**
     * Traços selecionados por um laço ([poligono] no mundo: x0, y0, x1, y1, ...):
     * entra quem tem pelo menos metade das amostras dentro da volta. Com [camada], só os dela.
     */
    fun selecionar(cena: Cena, poligono: FloatArray, camada: String? = null): List<IdElemento> {
        if (poligono.size < 6) return emptyList()
        val caixa = Geo.limitesPoligono(poligono)
        return cena.indice.consultar(caixa).filter { id ->
            if (camada != null && cena.camadaDe(id) != camada) return@filter false
            when (val t = cena.elemento(id)) {
                is Traco -> dentro(t, poligono)
                is Retangular -> dentro(t, poligono)
                null -> false
            }
        }.sorted()
    }

    /** Imagem ou link: entra se pelo menos metade de uma grade de 5x5 pontos sobre ele cai dentro da volta. */
    fun dentro(im: Retangular, poligono: FloatArray): Boolean {
        val tr = im.props.transformacao
        var dentro = 0
        for (i in 0 until 5) for (j in 0 until 5) {
            val lx = im.largura * (i + 0.5f) / 5f
            val ly = im.altura * (j + 0.5f) / 5f
            if (Geo.dentroDoPoligono(tr.x(lx, ly), tr.y(lx, ly), poligono)) dentro++
        }
        return dentro * 2 >= 25
    }

    fun dentro(t: Traco, poligono: FloatArray): Boolean {
        val e = t.entradas
        if (e.tamanho == 0) return false
        val passo = max(1, e.tamanho / 64)
        val tr = t.props.transformacao
        var total = 0
        var dentro = 0
        var i = 0
        while (i < e.tamanho) {
            total++
            if (Geo.dentroDoPoligono(tr.x(e.xs[i], e.ys[i]), tr.y(e.xs[i], e.ys[i]), poligono)) dentro++
            i += passo
        }
        return dentro * 2 >= total
    }
}
