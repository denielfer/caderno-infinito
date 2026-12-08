package br.caderno.tela

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.Spannable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import br.caderno.modelo.Afim
import br.caderno.modelo.ConteudoTexto
import br.caderno.modelo.Dono
import br.caderno.modelo.IdElemento
import br.caderno.modelo.TipoLista
import br.caderno.modelo.TipoTrecho
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** O que a barra de formatação mostra como ligado no ponto do cursor ou na seleção. */
data class FormatoTexto(
    val negrito: Boolean = false,
    val italico: Boolean = false,
    val sublinhado: Boolean = false,
    val riscado: Boolean = false,
    val lista: TipoLista? = null,
    val temSelecao: Boolean = false,
)

/** O campo de texto do Android usado para editar uma caixa (cola sempre como texto simples). */
@SuppressLint("ViewConstructor")
class CampoTexto(context: Context) : EditText(context) {
    /** O cursor ou a seleção mudou (o construtor do EditText já chama antes disto existir). */
    var aoMudarSelecao: (() -> Unit)? = null

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        aoMudarSelecao?.invoke()
    }

    override fun onTextContextMenuItem(id: Int): Boolean =
        super.onTextContextMenuItem(if (id == android.R.id.paste) android.R.id.pasteAsPlainText else id)
}

/**
 * Uma caixa de texto sendo editada: um [CampoTexto] posto por cima do canvas, exatamente onde a
 * caixa fica, no tamanho da tela (sem escalar a View, para a escrita à mão, o cursor e as alças
 * de seleção do Android caírem no lugar certo). O texto tem as mesmas regras de layout do
 * desenho no canvas ([DesenhoTexto.layout]), só que em pixels.
 *
 * [id] null: caixa nova, que só entra na cena ao terminar (se não estiver vazia).
 */
class EdicaoTexto(
    context: Context,
    val id: IdElemento?,
    inicial: ConteudoTexto,
    val cor: Int,
    var transformacao: Afim,
    val dono: Dono?,
    private val aoMudar: () -> Unit,
) {
    var fonte = inicial.tamanhoFonte
        private set
    var larguraMax = inicial.larguraMax
        private set

    /** Pixels de tela por unidade local da caixa (zoom x escala da caixa). */
    private var escalaTela = 0f
    private val inverso = Matrix()
    private val ponto = FloatArray(2)

    /**
     * Os itens de lista (início do parágrafo -> tipo). Guardados aqui e não lidos dos spans: um
     * item vazio no fim do texto não tem span (ver [DesenhoTexto.aplicarListas]).
     */
    private val listas = HashMap<Int, TipoLista>().apply { for (l in inicial.listas) put(l.inicio, l.tipo) }

    /** Estilos pedidos com o cursor parado: valem para o que for digitado em seguida. */
    private val pendentes = HashMap<TipoTrecho, Int?>()
    private var fimDaUltimaInsercao = -1
    private var ajustando = false

    // Mudança em andamento (do beforeTextChanged para o afterTextChanged).
    private var listasAntes: Map<Int, TipoLista> = emptyMap()
    private var textoAntes = ""
    private var mudInicio = 0
    private var mudRemovidos = 0
    private var mudInseridos = 0

    val campo = CampoTexto(context).apply {
        background = null
        setPadding(0, 0, 0, 0)
        includeFontPadding = false
        breakStrategy = Layout.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isFallbackLineSpacing = true
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        setHorizontallyScrolling(false)
        setTextColor(cor)
        pivotX = 0f
        pivotY = 0f
        minWidth = 0
        minimumWidth = 0
        setText(DesenhoTexto.spannable(inicial), android.widget.TextView.BufferType.SPANNABLE)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                if (ajustando) return
                listasAntes = HashMap(listas)
                textoAntes = s.toString()
                mudInicio = start; mudRemovidos = count; mudInseridos = after
            }

            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable) {
                if (ajustando) return
                ajustando = true
                try {
                    depoisDeMudar(s)
                } finally {
                    ajustando = false
                }
                ajustarLargura()
                aoMudar()
            }
        })
        aoMudarSelecao = { aoMudarSelecaoDoCampo() }
    }

    val texto: Editable get() = campo.text

    // ------------------------------------------------------------------ posição

    /**
     * Põe o campo onde a caixa está, com [mundoParaTela] (o zoom e o deslocamento do canvas). A
     * escala da caixa e o zoom viram tamanho de letra e largura; a rotação, rotação da View.
     */
    fun posicionar(mundoParaTela: Matrix) {
        val tr = transformacao
        val m = Matrix().apply { setValues(floatArrayOf(tr.a, tr.c, tr.e, tr.b, tr.d, tr.f, 0f, 0f, 1f)) }
        m.postConcat(mundoParaTela)
        val v = FloatArray(9).also { m.getValues(it) }
        val a = v[Matrix.MSCALE_X]; val b = v[Matrix.MSKEW_Y]; val c = v[Matrix.MSKEW_X]; val d = v[Matrix.MSCALE_Y]
        val novaEscala = kotlin.math.sqrt(kotlin.math.abs(a * d - b * c)).coerceAtLeast(1e-4f)
        campo.translationX = v[Matrix.MTRANS_X]
        campo.translationY = v[Matrix.MTRANS_Y]
        campo.rotation = Math.toDegrees(atan2(b, a).toDouble()).toFloat()
        campo.matrix.invert(inverso)
        if (novaEscala != escalaTela) {
            escalaTela = novaEscala
            campo.setTextSize(TypedValue.COMPLEX_UNIT_PX, fonte * escalaTela)
            reaplicarListas()
            ajustarLargura()
        }
    }

    /** O ponto (x, y) do canvas cai dentro do campo (com [folga] px em volta)? */
    fun contem(x: Float, y: Float, folga: Float = 0f): Boolean {
        ponto[0] = x - campo.left; ponto[1] = y - campo.top
        inverso.mapPoints(ponto)
        return ponto[0] >= -folga && ponto[1] >= -folga && ponto[0] <= campo.width + folga && ponto[1] <= campo.height + folga
    }

    /** Põe o cursor no caractere mais perto de (x, y) do canvas. */
    fun cursorEm(x: Float, y: Float) {
        ponto[0] = x - campo.left; ponto[1] = y - campo.top
        inverso.mapPoints(ponto)
        val off = campo.getOffsetForPosition(ponto[0], ponto[1])
        if (off >= 0) campo.setSelection(off.coerceIn(0, texto.length))
    }

    /** O retângulo do campo na tela do canvas (sem rotação: a caixa alinhada que o contém). */
    fun retanguloTela(): android.graphics.RectF {
        val r = android.graphics.RectF(0f, 0f, campo.width.toFloat(), max(campo.height, 1).toFloat())
        campo.matrix.mapRect(r)
        r.offset(campo.left.toFloat(), campo.top.toFloat())
        return r
    }

    /**
     * A largura do campo acompanha o texto: a linha mais comprida mais uma folga para continuar
     * escrevendo, até a largura máxima (onde quebra). Como a quebra é gulosa, o texto quebra igual
     * no campo e no canvas.
     */
    private fun ajustarLargura() {
        val maxTela = larguraMax * escalaTela
        val l = DesenhoTexto.layout(texto, fonte * escalaTela, maxTela, cor)
        val (medida, _) = DesenhoTexto.medir(l, fonte * escalaTela)
        val alvo = ceil(min(maxTela, medida + fonte * escalaTela * 2.5f)).toInt().coerceAtLeast(1)
        val lp = campo.layoutParams as? FrameLayout.LayoutParams
        if (lp == null) {
            campo.layoutParams = FrameLayout.LayoutParams(alvo, FrameLayout.LayoutParams.WRAP_CONTENT)
        } else if (lp.width != alvo) {
            lp.width = alvo
            campo.layoutParams = lp
        }
    }

    // ------------------------------------------------------------------ conteúdo

    /** O conteúdo como está agora, em unidades da caixa, já medido. */
    fun conteudo(): ConteudoTexto = DesenhoTexto.conteudoDe(texto, fonte, larguraMax, cor, listas)

    /** Troca os itens de lista por [novas] e refaz os spans deles. */
    private fun definirListas(s: Spannable, novas: Map<Int, TipoLista>) {
        if (novas !== listas) {
            listas.clear()
            listas.putAll(novas)
        }
        DesenhoTexto.aplicarListas(s, listas, fonte * escalaTela)
    }

    private fun reaplicarListas() {
        ajustando = true
        try {
            definirListas(texto, listas)
        } finally {
            ajustando = false
        }
    }

    /**
     * Depois de cada mudança: as listas seguem os parágrafos (Enter num item cria outro item;
     * Enter num item vazio sai da lista; apagar a quebra antes de um item tira o marcador
     * primeiro), e os estilos pedidos com o cursor parado valem para o que entrou.
     */
    private fun depoisDeMudar(s: Editable) {
        val ini = mudInicio
        val removidos = mudRemovidos
        val inseridos = mudInseridos
        val delta = inseridos - removidos
        val inserido = s.subSequence(ini, (ini + inseridos).coerceAtMost(s.length)).toString()
        val removido = textoAntes.substring(ini.coerceAtMost(textoAntes.length), (ini + removidos).coerceAtMost(textoAntes.length))
        val novo = HashMap<Int, TipoLista>()
        for ((ps, tipo) in listasAntes) {
            when {
                ps <= ini -> novo[ps] = tipo
                ps >= ini + removidos -> novo[ps + delta] = tipo
            }
        }

        // Backspace logo no começo de um item: tira o marcador e devolve a quebra de linha.
        if (inserido.isEmpty() && removido == "\n" && listasAntes.containsKey(ini + 1)) {
            s.insert(ini, "\n")
            val restaurado = HashMap(listasAntes)
            restaurado.remove(ini + 1)
            definirListas(s, restaurado)
            campo.setSelection(ini + 1)
            return
        }

        if ('\n' in inserido) {
            val psAntes = ConteudoTexto.inicioDoParagrafo(textoAntes, ini)
            val tipo = listasAntes[psAntes]
            if (tipo != null) {
                val vazio = ConteudoTexto.fimDoParagrafo(textoAntes, psAntes) == psAntes
                if (vazio && removidos == 0 && inserido == "\n") {
                    // Enter num item vazio: sai da lista (e a linha não é criada).
                    s.delete(ini, ini + 1)
                    val semItem = HashMap(listasAntes)
                    semItem.remove(psAntes)
                    definirListas(s, semItem)
                    return
                }
                for (i in inserido.indices) if (inserido[i] == '\n') novo[ini + i + 1] = tipo
            }
        }
        definirListas(s, novo)

        if (inseridos > 0 && pendentes.isNotEmpty()) {
            for ((tipo, valor) in pendentes) definir(s, tipo, ini, ini + inseridos, valor)
            fimDaUltimaInsercao = ini + inseridos
        }
    }

    private fun aoMudarSelecaoDoCampo() {
        // O cursor foi para outro lugar (não é a digitação continuando): os estilos pedidos caem.
        if (campo.selectionStart != fimDaUltimaInsercao || campo.selectionEnd != fimDaUltimaInsercao) {
            if (!ajustando) pendentes.clear()
        }
        aoMudar()
    }

    // ------------------------------------------------------------------ formatação

    private val selIni get() = min(campo.selectionStart, campo.selectionEnd).coerceAtLeast(0)
    private val selFim get() = max(campo.selectionStart, campo.selectionEnd).coerceAtLeast(0)

    /** Liga ou desliga [tipo] (negrito, itálico, sublinhado, riscado) na seleção ou no cursor. */
    fun alternar(tipo: TipoTrecho) {
        val ligado = ativo(tipo)
        if (selIni == selFim) {
            pendentes[tipo] = if (ligado) null else 0
            fimDaUltimaInsercao = selIni
        } else {
            definir(texto, tipo, selIni, selFim, if (ligado) null else 0)
            depoisDeFormatar()
        }
        aoMudar()
    }

    /** Pinta a seleção (ou o que for digitado) com [c]; a cor da caixa volta a ser "sem cor". */
    fun pintar(c: Int) {
        val valor = if ((c or (0xFF shl 24)) == cor) null else c or (0xFF shl 24)
        if (selIni == selFim) {
            pendentes[TipoTrecho.COR] = valor
            fimDaUltimaInsercao = selIni
        } else {
            definir(texto, TipoTrecho.COR, selIni, selFim, valor)
            depoisDeFormatar()
        }
        aoMudar()
    }

    /**
     * Aumenta ([passo] > 0) ou diminui a letra: com seleção, só do trecho (relativo à caixa);
     * sem seleção, da caixa inteira. Devolve o tamanho novo da caixa (para lembrar como padrão)
     * ou null se mudou só um trecho.
     */
    fun mudarTamanho(passo: Int): Float? {
        if (selIni == selFim) {
            val i = PASSOS_FONTE.indexOfFirst { it >= fonte - 0.01f }.let { if (it < 0) PASSOS_FONTE.size - 1 else it }
            val atualNoPasso = PASSOS_FONTE.getOrNull(i)?.let { kotlin.math.abs(it - fonte) < 0.01f } == true
            val j = when {
                passo > 0 -> if (atualNoPasso) i + 1 else i
                else -> i - 1
            }.coerceIn(0, PASSOS_FONTE.size - 1)
            fonte = PASSOS_FONTE[j]
            campo.setTextSize(TypedValue.COMPLEX_UNIT_PX, fonte * escalaTela)
            reaplicarListas()
            ajustarLargura()
            aoMudar()
            return fonte
        }
        val atual = texto.getSpans(selIni, selFim, SpanTamanho::class.java)
            .firstOrNull { texto.getSpanStart(it) <= selIni && texto.getSpanEnd(it) > selIni }?.porcento ?: 100
        val i = PASSOS_TRECHO.indexOfFirst { it >= atual }.let { if (it < 0) PASSOS_TRECHO.size - 1 else it }
        val j = (if (passo > 0) (if (PASSOS_TRECHO[i] == atual) i + 1 else i) else i - 1).coerceIn(0, PASSOS_TRECHO.size - 1)
        val novo = PASSOS_TRECHO[j]
        definir(texto, TipoTrecho.TAMANHO, selIni, selFim, if (novo == 100) null else novo)
        depoisDeFormatar()
        aoMudar()
        return null
    }

    /** Liga a lista [tipo] nos parágrafos da seleção (ou tira, se todos já são desse tipo). */
    fun alternarLista(tipo: TipoLista) {
        val t = texto.toString()
        val novas = HashMap(listas)
        val paragrafos = ConteudoTexto.inicioDosParagrafos(t).filter { ini ->
            val fim = ConteudoTexto.fimDoParagrafo(t, ini)
            fim >= selIni && ini <= selFim
        }
        val todos = paragrafos.all { novas[it] == tipo }
        for (p in paragrafos) if (todos) novas.remove(p) else novas[p] = tipo
        ajustando = true
        try {
            definirListas(texto, novas)
        } finally {
            ajustando = false
        }
        depoisDeFormatar()
        aoMudar()
    }

    /** Spans mudaram sem o texto mudar: o campo pode precisar de outra largura. */
    private fun depoisDeFormatar() {
        ajustarLargura()
        campo.requestLayout()
        campo.invalidate()
    }

    /** [tipo] está ligado na seleção inteira (ou vale no cursor, contando o que foi pedido)? */
    fun ativo(tipo: TipoTrecho): Boolean {
        if (selIni == selFim && pendentes.containsKey(tipo)) return pendentes[tipo] != null
        val spans = texto.getSpans(maxOf(0, selIni - 1), maxOf(selFim, selIni), SpanTrecho::class.java).filter { it.tipo == tipo }
        if (selIni == selFim) {
            // No cursor vale o estilo do caractere de antes (é o que a digitação continua).
            return spans.any { texto.getSpanStart(it) < selIni && texto.getSpanEnd(it) >= selIni }
        }
        // Coberto do começo ao fim, somando os pedaços.
        var pos = selIni
        for (sp in spans.sortedBy { texto.getSpanStart(it) }) {
            val a = texto.getSpanStart(sp)
            val b = texto.getSpanEnd(sp)
            if (a > pos) return false
            pos = max(pos, b)
            if (pos >= selFim) return true
        }
        return pos >= selFim
    }

    fun formato(): FormatoTexto {
        val t = texto.toString()
        val ini = ConteudoTexto.inicioDoParagrafo(t, selIni)
        return FormatoTexto(
            negrito = ativo(TipoTrecho.NEGRITO),
            italico = ativo(TipoTrecho.ITALICO),
            sublinhado = ativo(TipoTrecho.SUBLINHADO),
            riscado = ativo(TipoTrecho.RISCADO),
            lista = listas[ini],
            temSelecao = selIni != selFim,
        )
    }

    companion object {
        /** Tamanhos de letra da caixa inteira (unidades). */
        val PASSOS_FONTE = floatArrayOf(10f, 12f, 14f, 16f, 18f, 20f, 24f, 28f, 32f, 40f, 48f, 64f, 80f, 96f, 128f)

        /** Tamanhos de um trecho, em % da letra da caixa. */
        val PASSOS_TRECHO = intArrayOf(50, 67, 80, 100, 125, 150, 200, 300)

        /**
         * Põe (ou tira, com [valor] null) o estilo [tipo] de [ini] a [fim] em [s]: os spans
         * desse tipo que passam do intervalo são cortados e o resto fica como estava.
         */
        fun definir(s: Spannable, tipo: TipoTrecho, ini: Int, fim: Int, valor: Int?) {
            if (fim <= ini) return
            for (sp in s.getSpans(ini, fim, SpanTrecho::class.java)) {
                if (sp.tipo != tipo) continue
                val a = s.getSpanStart(sp)
                val b = s.getSpanEnd(sp)
                if (b <= ini || a >= fim) continue
                val v = sp.valor
                s.removeSpan(sp)
                if (a < ini) s.setSpan(DesenhoTexto.novoSpan(tipo, v), a, ini, DesenhoTexto.FLAGS_TRECHO)
                if (b > fim) s.setSpan(DesenhoTexto.novoSpan(tipo, v), fim, b, DesenhoTexto.FLAGS_TRECHO)
            }
            if (valor != null) s.setSpan(DesenhoTexto.novoSpan(tipo, valor), ini, fim, DesenhoTexto.FLAGS_TRECHO)
        }
    }
}
