package br.caderno.tela

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import br.caderno.modelo.Borracha
import br.caderno.modelo.CaixaTexto
import br.caderno.modelo.ConteudoTexto
import br.caderno.modelo.IdElemento
import br.caderno.modelo.ListaParagrafo
import br.caderno.modelo.TipoLista
import br.caderno.modelo.TipoTrecho
import br.caderno.modelo.Trecho
import java.text.BreakIterator
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// Spans próprios: só eles viram trechos no arquivo (os do teclado, como o sublinhado da palavra
// sendo composta, ficam de fora).

/** Marca comum dos spans de estilo da caixa de texto. */
interface SpanTrecho {
    val tipo: TipoTrecho
    val valor: Int get() = 0
}

class SpanNegrito : StyleSpan(Typeface.BOLD), SpanTrecho { override val tipo get() = TipoTrecho.NEGRITO }
class SpanItalico : StyleSpan(Typeface.ITALIC), SpanTrecho { override val tipo get() = TipoTrecho.ITALICO }
class SpanSublinhado : UnderlineSpan(), SpanTrecho { override val tipo get() = TipoTrecho.SUBLINHADO }
class SpanRiscado : StrikethroughSpan(), SpanTrecho { override val tipo get() = TipoTrecho.RISCADO }
class SpanCor(cor: Int) : ForegroundColorSpan(cor), SpanTrecho {
    override val tipo get() = TipoTrecho.COR
    override val valor get() = foregroundColor
}
class SpanTamanho(val porcento: Int) : RelativeSizeSpan(porcento / 100f), SpanTrecho {
    override val tipo get() = TipoTrecho.TAMANHO
    override val valor get() = porcento
}

/**
 * Item de lista: o parágrafo recua [recuo] e, na primeira linha, ganha "•" ou "n." à esquerda.
 * O número é contado na hora, olhando os parágrafos numerados logo acima.
 */
class SpanLista(val tipo: TipoLista, private val recuo: Int) : LeadingMarginSpan {
    override fun getLeadingMargin(first: Boolean) = recuo

    override fun drawLeadingMargin(
        c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout?,
    ) {
        if (!first || text !is Spanned || text.getSpanStart(this) != start) return
        val rotulo = when (tipo) {
            TipoLista.MARCADOR -> "•"
            TipoLista.NUMERADA -> "${numero(text, start)}."
        }
        val corAntes = p.color
        val alinhamentoAntes = p.textAlign
        // O marcador na cor do começo do item.
        text.getSpans(start, minOf(start + 1, end), SpanCor::class.java).lastOrNull()?.let { p.color = it.foregroundColor }
        p.textAlign = Paint.Align.RIGHT
        val xFim = if (dir >= 0) x + recuo - recuo * 0.22f else x - recuo + recuo * 0.22f
        c.drawText(rotulo, xFim, baseline.toFloat(), p)
        p.color = corAntes
        p.textAlign = alinhamentoAntes
    }

    private fun numero(text: Spanned, inicio: Int): Int {
        var n = 1
        var ini = inicio
        while (ini > 0) {
            val anterior = ConteudoTexto.inicioDoParagrafo(text.toString(), ini - 1)
            val l = text.getSpans(anterior, anterior, SpanLista::class.java).firstOrNull { text.getSpanStart(it) == anterior }
            if (l?.tipo != TipoLista.NUMERADA) break
            n++
            ini = anterior
        }
        return n
    }
}

/**
 * Conversão entre o [ConteudoTexto] do arquivo e o texto com spans do Android, e o layout de
 * texto usado tanto no canvas quanto no campo de edição (as mesmas regras, para a quebra de
 * linha ser igual nos dois).
 */
object DesenhoTexto {
    /** Flags dos spans de estilo: digitar no fim de um trecho continua no estilo dele. */
    const val FLAGS_TRECHO = Spanned.SPAN_EXCLUSIVE_INCLUSIVE

    /** Recuo dos itens de lista, em unidades, para o tamanho de letra [fonte]. */
    fun recuoLista(fonte: Float) = max(1, ceil(fonte * 1.5f).toInt())

    fun novoSpan(tipo: TipoTrecho, valor: Int): Any = when (tipo) {
        TipoTrecho.NEGRITO -> SpanNegrito()
        TipoTrecho.ITALICO -> SpanItalico()
        TipoTrecho.SUBLINHADO -> SpanSublinhado()
        TipoTrecho.RISCADO -> SpanRiscado()
        TipoTrecho.COR -> SpanCor(valor)
        TipoTrecho.TAMANHO -> SpanTamanho(valor)
    }

    /** O texto com os spans do [conteudo]. */
    fun spannable(conteudo: ConteudoTexto): SpannableStringBuilder {
        val s = SpannableStringBuilder(conteudo.texto)
        val n = s.length
        for (t in conteudo.trechos) {
            val ini = t.inicio.coerceIn(0, n)
            val fim = t.fim.coerceIn(0, n)
            if (fim > ini) s.setSpan(novoSpan(t.tipo, t.valor), ini, fim, FLAGS_TRECHO)
        }
        aplicarListas(s, conteudo.listas.associate { it.inicio to it.tipo }, conteudo.tamanhoFonte)
        return s
    }

    /** Troca os itens de lista de [s] pelos de [listas] (início do parágrafo -> tipo). */
    fun aplicarListas(s: Spannable, listas: Map<Int, TipoLista>, fonte: Float) {
        for (sp in s.getSpans(0, s.length, SpanLista::class.java)) s.removeSpan(sp)
        if (listas.isEmpty()) return
        val texto = s.toString()
        val recuo = recuoLista(fonte)
        for (ini in ConteudoTexto.inicioDosParagrafos(texto)) {
            val tipo = listas[ini] ?: continue
            val fim = texto.indexOf('\n', ini).let { if (it < 0) texto.length else it + 1 }
            // Item vazio no fim do texto: sem span (um span vazio ali recuaria a linha de cima);
            // quem edita guarda a lista dele à parte (ver EdicaoTexto).
            if (fim == ini) continue
            s.setSpan(SpanLista(tipo, recuo), ini, fim, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** Os itens de lista de [s] (início do parágrafo -> tipo). */
    fun listasDe(s: Spanned): Map<Int, TipoLista> {
        val saida = HashMap<Int, TipoLista>()
        for (sp in s.getSpans(0, s.length, SpanLista::class.java)) {
            val ini = s.getSpanStart(sp)
            if (ini >= 0) saida[ini] = sp.tipo
        }
        return saida
    }

    /** Os trechos de [s] (só dos spans próprios), juntando os vizinhos iguais. */
    fun trechosDe(s: Spanned): List<Trecho> {
        val brutos = s.getSpans(0, s.length, SpanTrecho::class.java).mapNotNull { sp ->
            val ini = s.getSpanStart(sp)
            val fim = s.getSpanEnd(sp)
            if (ini < 0 || fim <= ini) null else Trecho(ini, fim, sp.tipo, sp.valor)
        }
        val saida = ArrayList<Trecho>()
        for ((_, grupo) in brutos.groupBy { it.tipo to it.valor }) {
            val ordenados = grupo.sortedBy { it.inicio }
            var atual = ordenados[0]
            for (t in ordenados.drop(1)) {
                atual = if (t.inicio <= atual.fim) atual.copy(fim = max(atual.fim, t.fim)) else { saida += atual; t }
            }
            saida += atual
        }
        return saida
    }

    /**
     * Conteúdo do texto [s] já medido: tamanho de letra [fonte] e quebra em [larguraMax]
     * (unidades locais).
     */
    fun conteudoDe(s: Spanned, fonte: Float, larguraMax: Float, cor: Int, listas: Map<Int, TipoLista>? = null): ConteudoTexto {
        val texto = s.toString()
        val base = ConteudoTexto(
            texto = texto,
            trechos = trechosDe(s),
            listas = (listas ?: listasDe(s)).map { (ini, tipo) -> ListaParagrafo(ini, tipo) },
            tamanhoFonte = fonte,
            larguraMax = larguraMax,
        ).normalizado()
        val (l, a) = medir(layout(s, base.tamanhoFonte, base.larguraMax, cor), base.tamanhoFonte)
        return base.copy(largura = l, altura = a)
    }

    /** O mesmo conteúdo, medido de novo (ex.: com outra largura máxima). */
    fun remedir(c: ConteudoTexto, cor: Int): ConteudoTexto {
        val n = c.normalizado()
        val (l, a) = medir(layout(spannable(n), n.tamanhoFonte, n.larguraMax, cor), n.tamanhoFonte)
        return n.copy(largura = l, altura = a)
    }

    fun pincel(fonte: Float, cor: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = fonte
        color = cor
    }

    /** O layout do texto (o mesmo que o campo de edição usa, ver [EdicaoTexto]). */
    fun layout(s: CharSequence, fonte: Float, larguraMax: Float, cor: Int): StaticLayout =
        StaticLayout.Builder.obtain(s, 0, s.length, pincel(fonte, cor), max(1, ceil(larguraMax).toInt()))
            .setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setUseLineSpacingFromFallbacks(true)
            .build()

    /**
     * Largura e altura que o texto ocupa: a linha mais comprida (com uma folga para o itálico
     * que passa da última letra) e a altura das linhas. Vazio = um traço estreito de uma linha.
     */
    fun medir(l: Layout, fonte: Float): Pair<Float, Float> {
        var direita = 0f
        for (i in 0 until l.lineCount) direita = max(direita, l.getLineRight(i))
        val largura = max(ceil(direita + fonte * 0.15f), fonte * 0.6f)
        return largura to max(l.height.toFloat(), 1f)
    }

    /**
     * Barras no lugar de cada linha (esq, topo, dir, base, em sequência), para o esboço de zoom
     * muito afastado e as miniaturas: texto pequeno demais para ler.
     */
    fun barras(l: Layout): FloatArray {
        val saida = FloatArray(l.lineCount * 4)
        var k = 0
        for (i in 0 until l.lineCount) {
            val topo = l.getLineTop(i).toFloat()
            val base = l.getLineBottom(i).toFloat()
            val h = base - topo
            val esq = l.getLineLeft(i)
            val dir = l.getLineRight(i)
            if (dir - esq < 0.5f) continue
            saida[k++] = esq; saida[k++] = topo + h * 0.3f; saida[k++] = dir; saida[k++] = base - h * 0.2f
        }
        return saida.copyOf(k)
    }

    /**
     * Marca em [marcados] os caracteres (ou quebras de linha vazias) de [t] cujo retângulo em
     * [layout] toca o círculo ([x], [y], [raio]) no mundo. Devolve true se algum caractere novo
     * foi marcado.
     */
    fun marcarCaracteres(
        t: CaixaTexto,
        x: Float,
        y: Float,
        raio: Float,
        layout: Layout,
        marcados: BooleanArray,
    ): Boolean {
        val local = Borracha.paraLocal(t, x, y, raio) ?: return false
        val lx = local.x; val ly = local.y; val lr = local.raio
        val texto = t.conteudo.texto
        if (texto.isEmpty()) return false
        val it = BreakIterator.getCharacterInstance().apply { setText(texto) }
        var mudou = false
        for (linha in 0 until layout.lineCount) {
            val topo = layout.getLineTop(linha).toFloat()
            val base = layout.getLineBottom(linha).toFloat()
            if (ly + lr < topo || ly - lr > base) continue
            val iniLinha = layout.getLineStart(linha)
            val fimLinha = layout.getLineEnd(linha)
            val fimVisivel = if (fimLinha > iniLinha && texto[fimLinha - 1] == '\n') fimLinha - 1 else fimLinha
            if (fimVisivel == iniLinha) {
                if (fimLinha > iniLinha && iniLinha < marcados.size && !marcados[iniLinha]) {
                    val esq = layout.getLineLeft(linha)
                    val dir = esq + t.conteudo.tamanhoFonte * 0.6f
                    if (hypot(lx - lx.coerceIn(esq, dir), ly - ly.coerceIn(topo, base)) <= lr) {
                        for (i in iniLinha until min(fimLinha, marcados.size)) marcados[i] = true
                        mudou = true
                    }
                }
                continue
            }
            var a = iniLinha
            while (a < fimVisivel) {
                var b = it.following(a)
                if (b == BreakIterator.DONE || b > fimVisivel) b = fimVisivel
                if (b <= a) b = a + 1
                val x1 = layout.getPrimaryHorizontal(a)
                val x2 = if (b < fimLinha && layout.getLineForOffset(b) == linha) layout.getPrimaryHorizontal(b) else layout.getLineRight(linha)
                val esq = min(x1, x2)
                val dir = max(x1, x2)
                if (hypot(lx - lx.coerceIn(esq, dir), ly - ly.coerceIn(topo, base)) <= lr) {
                    for (i in a until min(b, marcados.size)) {
                        if (!marcados[i]) { marcados[i] = true; mudou = true }
                    }
                }
                a = b
            }
        }
        return mudou
    }

    /**
     * Prévia visual enquanto a borracha arrasta: mantém o texto no lugar original, esmaece e
     * risca os caracteres em [marcados], e devolve os retângulos de destaque por linha.
     */
    fun layoutMarcado(t: CaixaTexto, marcados: BooleanArray, corMarca: Int): Pair<StaticLayout, List<RectF>> {
        val c = t.conteudo
        val s = spannable(c)
        val corEsmaecida = (corMarca and 0x00FFFFFF) or (0x78 shl 24)
        for (r in ConteudoTexto.intervalosMarcados(marcados)) {
            val ini = r.first.coerceIn(0, s.length)
            val fim = (r.last + 1).coerceIn(0, s.length)
            if (fim <= ini) continue
            s.setSpan(ForegroundColorSpan(corEsmaecida), ini, fim, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(StrikethroughSpan(), ini, fim, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val l = layout(s, c.tamanhoFonte, c.larguraMax, t.props.cor)
        val retangulos = ArrayList<RectF>()
        val texto = c.texto
        for (linha in 0 until l.lineCount) {
            val iniLinha = l.getLineStart(linha)
            val fimLinha = l.getLineEnd(linha)
            val fimVisivel = if (fimLinha > iniLinha && texto[fimLinha - 1] == '\n') fimLinha - 1 else fimLinha
            val topo = l.getLineTop(linha).toFloat()
            val base = l.getLineBottom(linha).toFloat()
            if (fimVisivel == iniLinha) {
                if (fimLinha > iniLinha && iniLinha < marcados.size && marcados[iniLinha]) {
                    val esq = l.getLineLeft(linha)
                    retangulos += RectF(esq, topo, esq + c.tamanhoFonte * 0.6f, base)
                }
                continue
            }
            var a = -1
            for (i in iniLinha until min(fimVisivel, marcados.size)) {
                if (marcados[i]) {
                    if (a < 0) a = i
                } else if (a >= 0) {
                    adicionarRetanguloTrecho(l, linha, fimLinha, a, i, topo, base, retangulos)
                    a = -1
                }
            }
            if (a >= 0) adicionarRetanguloTrecho(l, linha, fimLinha, a, min(fimVisivel, marcados.size), topo, base, retangulos)
        }
        return l to retangulos
    }

    private fun adicionarRetanguloTrecho(
        l: StaticLayout,
        linha: Int,
        fimLinha: Int,
        a: Int,
        b: Int,
        topo: Float,
        base: Float,
        saida: MutableList<RectF>,
    ) {
        val x1 = l.getPrimaryHorizontal(a)
        val x2 = if (b < fimLinha && l.getLineForOffset(b) == linha) l.getPrimaryHorizontal(b) else l.getLineRight(linha)
        val esq = min(x1, x2)
        val dir = max(x1, x2)
        if (dir > esq) saida += RectF(esq, topo, dir, base)
    }
}

/** Layouts das caixas de texto do caderno, refeitos só quando o conteúdo ou a cor mudam. */
class CacheLayoutsTexto {
    private class Item(val conteudo: ConteudoTexto, val cor: Int, val layout: StaticLayout)

    private val itens = HashMap<IdElemento, Item>()

    fun de(t: CaixaTexto): StaticLayout {
        val atual = itens[t.id]
        if (atual != null && atual.conteudo === t.conteudo && atual.cor == t.props.cor) return atual.layout
        val c = t.conteudo
        val l = DesenhoTexto.layout(DesenhoTexto.spannable(c), c.tamanhoFonte, c.larguraMax, t.props.cor)
        itens[t.id] = Item(c, t.props.cor, l)
        return l
    }

    fun limpar() = itens.clear()
}
