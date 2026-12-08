package br.caderno.modelo

/**
 * Estilos por trecho de uma caixa de texto. [codigo] é o valor gravado no arquivo: nunca
 * reaproveite um código.
 */
enum class TipoTrecho(val codigo: Int) {
    NEGRITO(1),
    ITALICO(2),
    SUBLINHADO(3),
    RISCADO(4),

    /** [Trecho.valor] = cor ARGB. */
    COR(5),

    /** [Trecho.valor] = tamanho em % do tamanho da caixa (100 = igual). */
    TAMANHO(6);

    /** Estilos liga/desliga (sem valor). */
    val alterna get() = this == NEGRITO || this == ITALICO || this == SUBLINHADO || this == RISCADO

    companion object {
        fun doCodigo(c: Int) = entries.firstOrNull { it.codigo == c }
    }
}

/** Um estilo aplicado aos caracteres [inicio] até [fim] (exclusivo) do texto. */
data class Trecho(val inicio: Int, val fim: Int, val tipo: TipoTrecho, val valor: Int = 0)

/** Tipos de lista de um parágrafo. [codigo] é o valor gravado no arquivo. */
enum class TipoLista(val codigo: Int) {
    MARCADOR(1),
    NUMERADA(2);

    companion object {
        fun doCodigo(c: Int) = entries.firstOrNull { it.codigo == c }
    }
}

/** O parágrafo que começa no caractere [inicio] é um item de lista do tipo [tipo]. */
data class ListaParagrafo(val inicio: Int, val tipo: TipoLista)

/**
 * O conteúdo de uma caixa de texto. [texto] usa '\n' entre parágrafos. [tamanhoFonte] e
 * [larguraMax] estão em unidades locais da caixa (1 unidade = 1 dp com zoom de 100%, sem a
 * escala da transformação); o texto quebra linha em [larguraMax]. [largura] e [altura] são o
 * tamanho que o texto ocupa, medido pelo app ao gravar (o modelo não sabe medir fonte): é o
 * retângulo do elemento.
 */
data class ConteudoTexto(
    val texto: String,
    val trechos: List<Trecho> = emptyList(),
    val listas: List<ListaParagrafo> = emptyList(),
    val tamanhoFonte: Float = TAMANHO_PADRAO,
    val larguraMax: Float = LARGURA_MAX_PADRAO,
    val largura: Float = 1f,
    val altura: Float = 1f,
) {
    val vazio get() = texto.isBlank()

    /** O mesmo conteúdo sem os trechos de cor (o texto inteiro fica na cor da caixa). */
    fun semCor() = copy(trechos = trechos.filter { it.tipo != TipoTrecho.COR })

    /**
     * Devolve o conteúdo sem os caracteres nos [intervalos] (índices em [texto]), ajustando
     * trechos de estilo e listas de parágrafo. As dimensões continuam as antigas até remedir.
     */
    fun removerIntervalos(intervalos: List<IntRange>): ConteudoTexto {
        val n = texto.length
        if (n == 0 || intervalos.isEmpty()) return this
        val rem = BooleanArray(n)
        var algum = false
        for (r in intervalos) {
            val a = r.first.coerceIn(0, n)
            val b = (r.last + 1).coerceIn(0, n)
            for (i in a until b) if (!rem[i]) { rem[i] = true; algum = true }
        }
        if (!algum) return this
        val mapa = IntArray(n + 1)
        val sb = StringBuilder(n)
        for (i in 0 until n) {
            mapa[i] = sb.length
            if (!rem[i]) sb.append(texto[i])
        }
        mapa[n] = sb.length
        val novosTrechos = trechos.mapNotNull { t ->
            val ni = mapa[t.inicio.coerceIn(0, n)]
            val nf = mapa[t.fim.coerceIn(0, n)]
            if (nf > ni) t.copy(inicio = ni, fim = nf) else null
        }
        val novoTexto = sb.toString()
        val novasListas = listas.mapNotNull { l ->
            val ini = l.inicio
            if (ini !in 0..n) return@mapNotNull null
            val fimPar = fimDoParagrafo(texto, ini)
            val temCharVivo = (ini until fimPar).any { !rem[it] }
            val naoSumiuInteiro = temCharVivo || fimPar == n || !rem[fimPar]
            val novoIni = mapa[ini]
            val comecoDeParagrafo = novoIni == 0 || novoTexto[novoIni - 1] == '\n'
            if (comecoDeParagrafo && naoSumiuInteiro) l.copy(inicio = novoIni) else null
        }
        return copy(texto = novoTexto, trechos = novosTrechos, listas = novasListas).normalizado()
    }

    /**
     * Cópia com trechos e listas dentro do texto, sem trechos vazios, listas só em começo de
     * parágrafo (sem repetir), tamanhos positivos e finitos. É o que vai para o arquivo.
     */
    fun normalizado(): ConteudoTexto {
        val n = texto.length
        val ts = trechos.asSequence()
            .map { it.copy(inicio = it.inicio.coerceIn(0, n), fim = it.fim.coerceIn(0, n)) }
            .filter { it.fim > it.inicio }
            .filter { it.tipo != TipoTrecho.TAMANHO || it.valor in TAMANHO_TRECHO_MIN..TAMANHO_TRECHO_MAX }
            .distinct()
            .sortedWith(compareBy({ it.inicio }, { it.fim }, { it.tipo.codigo }, { it.valor }))
            .toList()
        val inicios = inicioDosParagrafos(texto).toHashSet()
        val ls = listas.filter { it.inicio in inicios }.distinctBy { it.inicio }.sortedBy { it.inicio }
        return copy(
            trechos = ts,
            listas = ls,
            tamanhoFonte = tamanhoFonte.takeIf { it.isFinite() && it > 0f }?.coerceIn(FONTE_MIN, FONTE_MAX) ?: TAMANHO_PADRAO,
            larguraMax = larguraMax.takeIf { it.isFinite() && it > 0f }?.coerceIn(LARGURA_MIN, LARGURA_MAX) ?: LARGURA_MAX_PADRAO,
            largura = largura.takeIf { it.isFinite() && it > 0f } ?: 1f,
            altura = altura.takeIf { it.isFinite() && it > 0f } ?: 1f,
        )
    }

    companion object {
        const val TAMANHO_PADRAO = 24f
        const val LARGURA_MAX_PADRAO = 560f
        const val FONTE_MIN = 4f
        const val FONTE_MAX = 400f
        const val LARGURA_MIN = 24f
        const val LARGURA_MAX = 20000f
        const val TAMANHO_TRECHO_MIN = 10
        const val TAMANHO_TRECHO_MAX = 1000

        /**
         * Transformação inicial de uma caixa nova tocada em ([xm], [ym]) no mundo, com fonte [fonte]
         * (em dp na tela) no zoom atual [zoomRelativo] (1 = 100%). A escala 1/[zoomRelativo] mantém o
         * tamanho visual constante na tela ao criar: zoom aproximado gera letra menor no caderno, e
         * zoom afastado gera letra maior.
         */
        fun transformacaoNova(xm: Float, ym: Float, fonte: Float, zoomRelativo: Float): Afim {
            val s = 1f / zoomRelativo.coerceAtLeast(1e-4f)
            return Afim(a = s, d = s, e = xm - fonte * s * 0.1f, f = ym - fonte * s * 0.7f)
        }

        /** Onde começa cada parágrafo de [texto] (sempre inclui o 0). */
        fun inicioDosParagrafos(texto: String): List<Int> {
            val saida = arrayListOf(0)
            for (i in texto.indices) if (texto[i] == '\n') saida += i + 1
            return saida
        }

        /** O começo do parágrafo que contém o caractere [pos]. */
        fun inicioDoParagrafo(texto: String, pos: Int): Int {
            val p = pos.coerceIn(0, texto.length)
            val i = texto.lastIndexOf('\n', p - 1)
            return i + 1
        }

        /** O fim (exclusivo, sem o '\n') do parágrafo que contém o caractere [pos]. */
        fun fimDoParagrafo(texto: String, pos: Int): Int {
            val i = texto.indexOf('\n', pos.coerceIn(0, texto.length))
            return if (i < 0) texto.length else i
        }

        /**
         * O número de cada item de lista numerada: conta a partir de 1 em cada sequência de
         * parágrafos seguidos numerados (um parágrafo que não é numerado recomeça a conta).
         */
        fun numeracao(texto: String, listas: List<ListaParagrafo>): Map<Int, Int> {
            val tipoEm = listas.associate { it.inicio to it.tipo }
            val saida = HashMap<Int, Int>()
            var n = 0
            for (ini in inicioDosParagrafos(texto)) {
                if (tipoEm[ini] == TipoLista.NUMERADA) { n++; saida[ini] = n } else n = 0
            }
            return saida
        }

        /** Agrupa posições verdadeiras seguidas de [marcados] em intervalos [inicio..fim]. */
        fun intervalosMarcados(marcados: BooleanArray): List<IntRange> {
            val saida = ArrayList<IntRange>()
            var ini = -1
            for (i in marcados.indices) {
                if (marcados[i]) {
                    if (ini < 0) ini = i
                } else if (ini >= 0) {
                    saida += ini until i
                    ini = -1
                }
            }
            if (ini >= 0) saida += ini until marcados.size
            return saida
        }
    }
}
