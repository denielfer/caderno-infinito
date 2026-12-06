package br.caderno.modelo

import kotlin.math.max

/** Pincéis do app. [codigo] é o valor gravado no arquivo: nunca reaproveite um código. */
enum class TipoPincel(val codigo: Int, val rotulo: String) {
    CANETA(1, "Caneta"),
    MARCADOR(2, "Marcador"),
    MARCA_TEXTO(3, "Marca-texto"),
    LAPIS(4, "Lápis"),
    LAPIS_SEM_PRESSAO(5, "Lápis sem pressão");

    /** Pincéis cuja espessura (e no lápis, a opacidade) segue a pressão. */
    val usaPressao get() = this == CANETA || this == LAPIS

    /** O botão da barra deste pincel: o Marcador é uma variante da Caneta, o lápis sem pressão, do Lápis. */
    val grupo: TipoPincel
        get() = when (this) {
            MARCADOR -> CANETA
            LAPIS_SEM_PRESSAO -> LAPIS
            else -> this
        }

    /** A variante que um botão ([grupo]) usa enquanto não se escolheu outra: o Lápis começa sem pressão. */
    val variantePadrao: TipoPincel
        get() = when (grupo) {
            LAPIS -> LAPIS_SEM_PRESSAO
            else -> grupo
        }

    /** As variantes de um botão ([grupo]), a principal primeiro. */
    val variantes: List<TipoPincel> get() = entries.filter { it.grupo == this }

    /** Texto pequeno embaixo do botão, quando o botão tem mais de uma variante. */
    val rotuloVariante: String
        get() = when (this) {
            CANETA, LAPIS -> "com pressão"
            MARCADOR -> "marcador"
            LAPIS_SEM_PRESSAO -> "sem pressão"
            MARCA_TEXTO -> ""
        }

    companion object {
        fun doCodigo(c: Int) = entries.firstOrNull { it.codigo == c } ?: CANETA

        /** Os botões de pincel da barra, nesta ordem. */
        val GRUPOS = listOf(CANETA, MARCA_TEXTO, LAPIS)
    }
}

/** Espessura relativa ao tamanho escolhido, na caneta: leve = 25%, pressão máxima = 160%. */
const val ESPESSURA_MIN = 0.25f
const val ESPESSURA_MAX = 1.6f

/** No lápis a pressão muda menos a espessura e mais a opacidade. */
const val LAPIS_ESPESSURA_MIN = 0.55f
const val LAPIS_ESPESSURA_MAX = 1.15f

/** Opacidade do lápis com pressão leve (com pressão máxima, 1). */
const val LAPIS_OPACIDADE_MIN = 0.35f

/** O lápis sem pressão desenha como o lápis comum a 90% da pressão máxima, sempre. */
const val FRACAO_SEM_PRESSAO = 0.9f

/** Espessura relativa do lápis sem pressão. */
const val LAPIS_SEM_PRESSAO_ESPESSURA = LAPIS_ESPESSURA_MIN + (LAPIS_ESPESSURA_MAX - LAPIS_ESPESSURA_MIN) * FRACAO_SEM_PRESSAO

/** Opacidade do lápis sem pressão. */
const val LAPIS_SEM_PRESSAO_OPACIDADE = LAPIS_OPACIDADE_MIN + (1f - LAPIS_OPACIDADE_MIN) * FRACAO_SEM_PRESSAO

/**
 * Como o traço foi feito. [tamanho] é em unidades do mundo (1 unidade = 1 dp com zoom 100%).
 * [pressaoMaxima] é a pressão que já dá a espessura máxima (a sensibilidade da fase 0).
 */
data class Estilo(
    val tipo: TipoPincel,
    val cor: Int,
    val tamanho: Float,
    val pressaoMaxima: Float = 0.35f,
) {
    /** Meia largura aproximada do traço num ponto com essa pressão, para borracha e laço. */
    fun meiaLargura(pressao: Float): Float {
        val p = if (pressao < 0f || pressaoMaxima <= 0f) 1f else (pressao / pressaoMaxima).coerceIn(0f, 1f)
        val mult = when (tipo) {
            TipoPincel.CANETA -> ESPESSURA_MIN + (ESPESSURA_MAX - ESPESSURA_MIN) * p
            TipoPincel.LAPIS -> LAPIS_ESPESSURA_MIN + (LAPIS_ESPESSURA_MAX - LAPIS_ESPESSURA_MIN) * p
            TipoPincel.LAPIS_SEM_PRESSAO -> LAPIS_SEM_PRESSAO_ESPESSURA
            else -> 1f
        }
        return tamanho * mult / 2f
    }

    val meiaLarguraMaxima: Float
        get() = tamanho / 2f * when (tipo) {
            TipoPincel.CANETA -> ESPESSURA_MAX
            TipoPincel.LAPIS -> LAPIS_ESPESSURA_MAX
            TipoPincel.LAPIS_SEM_PRESSAO -> LAPIS_SEM_PRESSAO_ESPESSURA
            else -> 1f
        }
}

/**
 * Amostras da caneta de um traço, em coordenadas locais do traço.
 * Campos opcionais (pressão, inclinação, orientação) são todos presentes ou todos ausentes,
 * como o Jetpack Ink exige. [tempos] em ms desde o início do traço, não decrescentes.
 */
class Entradas(
    val xs: FloatArray,
    val ys: FloatArray,
    val tempos: LongArray,
    val pressoes: FloatArray? = null,
    val inclinacoes: FloatArray? = null,
    val orientacoes: FloatArray? = null,
    /** Código de ferramenta do Ink: 0 desconhecida, 1 mouse, 2 dedo, 3 caneta. */
    val ferramenta: Int = FERRAMENTA_CANETA,
    /** Tamanho de 1 unidade do traço em cm (do Ink); NaN se não houver. */
    val unidadeCm: Float = Float.NaN,
    val semente: Int = 0,
) {
    val tamanho get() = xs.size

    init {
        require(ys.size == xs.size && tempos.size == xs.size) { "tamanhos diferentes" }
        require(pressoes == null || pressoes.size == xs.size)
        require(inclinacoes == null || inclinacoes.size == xs.size)
        require(orientacoes == null || orientacoes.size == xs.size)
    }

    fun pressao(i: Int) = pressoes?.get(i) ?: -1f

    fun limites() = Retangulo.dePontos(xs, ys)

    /** Cópia só com os índices dados (em ordem), com o tempo recomeçando do zero. */
    fun selecionar(indices: IntArray): Entradas {
        val t0 = if (indices.isEmpty()) 0L else tempos[indices[0]]
        return Entradas(
            FloatArray(indices.size) { xs[indices[it]] },
            FloatArray(indices.size) { ys[indices[it]] },
            LongArray(indices.size) { tempos[indices[it]] - t0 },
            pressoes?.let { p -> FloatArray(indices.size) { p[indices[it]] } },
            inclinacoes?.let { p -> FloatArray(indices.size) { p[indices[it]] } },
            orientacoes?.let { p -> FloatArray(indices.size) { p[indices[it]] } },
            ferramenta, unidadeCm, semente,
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Entradas) return false
        return xs.contentEquals(other.xs) && ys.contentEquals(other.ys) && tempos.contentEquals(other.tempos) &&
            (pressoes contentEquals other.pressoes) && (inclinacoes contentEquals other.inclinacoes) &&
            (orientacoes contentEquals other.orientacoes) && ferramenta == other.ferramenta &&
            (unidadeCm == other.unidadeCm || (unidadeCm.isNaN() && other.unidadeCm.isNaN())) && semente == other.semente
    }

    override fun hashCode() = xs.contentHashCode() * 31 + ys.contentHashCode()

    override fun toString() = "Entradas(n=$tamanho)"

    companion object {
        const val FERRAMENTA_DESCONHECIDA = 0
        const val FERRAMENTA_MOUSE = 1
        const val FERRAMENTA_DEDO = 2
        const val FERRAMENTA_CANETA = 3
    }
}

/** Identificador estável de um elemento: aparelho que criou + contador daquele aparelho. */
data class IdElemento(val disp: Long, val n: Long) : Comparable<IdElemento> {
    override fun compareTo(other: IdElemento) = compareValuesBy(this, other, { it.disp }, { it.n })
    override fun toString() = "${java.lang.Long.toHexString(disp)}:$n"

    companion object {
        /** Lê o texto de [toString]; null se não for um id. */
        fun ler(s: String): IdElemento? {
            val i = s.indexOf(':')
            if (i !in 1..16) return null
            val disp = try {
                java.lang.Long.parseUnsignedLong(s.substring(0, i), 16)
            } catch (_: NumberFormatException) {
                return null
            }
            val n = s.substring(i + 1).toLongOrNull()?.takeIf { it >= 0 } ?: return null
            return IdElemento(disp, n)
        }
    }
}

/**
 * A página de um visualizador de PDF ([Visor]) a que um elemento pertence: ele só aparece
 * enquanto essa página está aberta, cortado na borda dela, e anda junto com o visualizador.
 */
data class Dono(val visor: IdElemento, val pagina: Int)

/** Versão de uma escrita: relógio de Lamport, desempatado pelo aparelho. A maior vence. */
data class Versao(val lamport: Long, val disp: Long) : Comparable<Versao> {
    override fun compareTo(other: Versao) = compareValuesBy(this, other, { it.lamport }, { it.disp })
}

/** A parte mutável de um elemento: mudar qualquer campo grava um registro pequeno, sem repetir os pontos. */
data class Props(
    val transformacao: Afim = Afim.IDENTIDADE,
    val cor: Int,
    val apagado: Boolean = false,
)

/**
 * De onde vem o conteúdo de uma imagem: um anexo do caderno ("<sha-256>.<ext>", na pasta
 * anexos/) e, se o anexo for PDF, a página (a partir de 0). [pagina] = -1 para imagem comum.
 */
data class FonteImagem(val anexo: String, val pagina: Int = -1) {
    val ehPdf get() = pagina >= 0
}

/** O que vai para o arquivo. Cada aparelho só acrescenta registros ao próprio log. */
sealed class Registro {
    abstract val versao: Versao

    /** Cria um traço. Pontos e pincel nunca mudam depois; [z] ordena o desenho (maior fica por cima). */
    data class Cria(
        val id: IdElemento,
        override val versao: Versao,
        val z: Long,
        val estilo: Estilo,
        val entradas: Entradas,
        val props: Props,
    ) : Registro()

    /**
     * Cria uma imagem (ou página de PDF). Nas coordenadas locais ela ocupa o retângulo
     * (0, 0)–([largura], [altura]); a posição no mundo vem de [Props.transformacao].
     */
    data class CriaImagem(
        val id: IdElemento,
        override val versao: Versao,
        val z: Long,
        val fonte: FonteImagem,
        val largura: Float,
        val altura: Float,
        val props: Props,
    ) : Registro()

    /**
     * Cria um link: um cartão que abre [destino] (texto de [Destino.codificar]). Nas coordenadas
     * locais ocupa (0, 0)–([largura], [altura]), como a imagem.
     */
    data class CriaLink(
        val id: IdElemento,
        override val versao: Versao,
        val z: Long,
        val destino: String,
        val largura: Float,
        val altura: Float,
        val props: Props,
    ) : Registro()

    /**
     * Cria um visualizador de PDF: mostra uma página do anexo [anexo] por vez, no quadro
     * (0, 0)–([largura], [altura]) das coordenadas locais, com a faixa de navegação embaixo.
     * [paginasPt] é o tamanho de cada página em pontos (largura, altura); a página aberta é o
     * Meta [Visor.chavePagina].
     */
    data class CriaVisor(
        val id: IdElemento,
        override val versao: Versao,
        val z: Long,
        val anexo: String,
        val paginasPt: List<Pair<Float, Float>>,
        val largura: Float,
        val altura: Float,
        val props: Props,
    ) : Registro()

    /**
     * Cria uma caixa de texto com [conteudo]. Nas coordenadas locais ela ocupa (0, 0)–(largura,
     * altura) do conteúdo; a posição no mundo vem de [Props.transformacao] e a cor do texto (fora
     * dos trechos com cor própria) é [Props.cor].
     */
    data class CriaTexto(
        val id: IdElemento,
        override val versao: Versao,
        val z: Long,
        val conteudo: ConteudoTexto,
        val props: Props,
    ) : Registro()

    /** Novo conteúdo de uma caixa de texto (registrador LWW por elemento, separado das props). */
    data class AlteraTexto(val id: IdElemento, override val versao: Versao, val conteudo: ConteudoTexto) : Registro()

    /** Põe o elemento [id] numa página de visualizador ([dono]), ou o tira de lá (null). */
    data class NaPagina(val id: IdElemento, override val versao: Versao, val dono: Dono?) : Registro()

    /** Põe o elemento [id] na camada [camada] (id de [Camadas]; sem registro, vale [Camadas.BASE]). */
    data class NaCamada(val id: IdElemento, override val versao: Versao, val camada: String) : Registro()

    /** Novas propriedades de um elemento (mover, recolorir, apagar, restaurar). */
    data class Altera(val id: IdElemento, override val versao: Versao, val props: Props) : Registro()

    /** Valor do caderno (ex.: "fundo"). */
    data class Meta(val chave: String, val valor: String, override val versao: Versao) : Registro()
}

/** Estado vivo de um elemento do caderno (traço, imagem ou link) na memória. */
sealed class Elemento(
    val id: IdElemento,
    val z: Long,
    props: Props,
    versaoProps: Versao,
    /** Versão do Cria, para a compactação saber quem criou. */
    val versaoCria: Versao,
) {
    var props: Props = props
        internal set
    var versaoProps: Versao = versaoProps
        internal set

    /** Limites nas coordenadas do elemento (num traço, já com a espessura). */
    abstract val limitesLocais: Retangulo

    val limitesMundo: Retangulo get() = props.transformacao.aplicar(limitesLocais)

    val visivel get() = !props.apagado

    /** Ordem de desenho: quem veio depois (z maior) fica por cima, seja traço ou imagem. Empate: id. */
    val chaveOrdem: OrdemDesenho get() = OrdemDesenho(z, id)
}

class Traco(
    id: IdElemento,
    z: Long,
    val estilo: Estilo,
    val entradas: Entradas,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Elemento(id, z, props, versaoProps, versaoCria) {
    override val limitesLocais: Retangulo = entradas.limites().expandir(max(estilo.meiaLarguraMaxima, 0.5f))
}

/**
 * Elemento que ocupa um retângulo (0, 0)–([largura], [altura]) nas coordenadas locais: imagem,
 * link, visualizador ou caixa de texto (nesta, o tamanho muda com o conteúdo).
 */
sealed class Retangular(
    id: IdElemento,
    z: Long,
    largura: Float,
    altura: Float,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Elemento(id, z, props, versaoProps, versaoCria) {
    open val largura: Float = largura
    open val altura: Float = altura

    private var limitesCache: Retangulo? = null
    override val limitesLocais: Retangulo
        get() {
            val c = limitesCache
            if (c != null && c.dir == largura && c.base == altura) return c
            return Retangulo(0f, 0f, largura, altura).also { limitesCache = it }
        }

    /** O ponto (x, y) do mundo cai dentro dele (considerando rotação)? */
    fun contem(x: Float, y: Float): Boolean {
        val inv = props.transformacao.inversa() ?: return false
        return limitesLocais.contem(inv.x(x, y), inv.y(x, y))
    }
}

class Imagem(
    id: IdElemento,
    z: Long,
    val fonte: FonteImagem,
    largura: Float,
    altura: Float,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Retangular(id, z, largura, altura, props, versaoProps, versaoCria)

/** Cartão que abre um [destino] (caderno, lugar, pasta ou endereço da web) com um toque do dedo. */
class Link(
    id: IdElemento,
    z: Long,
    /** Como gravado no arquivo; [Destino.ler] interpreta (null = destino que esta versão não entende). */
    val destino: String,
    largura: Float,
    altura: Float,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Retangular(id, z, largura, altura, props, versaoProps, versaoCria)

/**
 * Caixa de texto: o [conteudo] (que muda, ao contrário do resto do elemento) ocupa
 * (0, 0)–(largura, altura) medidos do conteúdo.
 */
class CaixaTexto(
    id: IdElemento,
    z: Long,
    conteudo: ConteudoTexto,
    versaoConteudo: Versao,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Retangular(id, z, conteudo.largura, conteudo.altura, props, versaoProps, versaoCria) {
    var conteudo: ConteudoTexto = conteudo
        internal set
    var versaoConteudo: Versao = versaoConteudo
        internal set

    override val largura: Float get() = conteudo.largura
    override val altura: Float get() = conteudo.altura
}

/** Onde um toque cai num [Visor]. */
enum class ZonaVisor { FAIXA_ANTERIOR, FAIXA_NUMERO, FAIXA_PROXIMA, BORDA_ANTERIOR, BORDA_PROXIMA, PAGINA }

/**
 * Visualizador de PDF: uma página por vez no quadro (0, 0)–([largura], [alturaQuadro]) e, logo
 * abaixo, a faixa de navegação (‹ n / N ›). Cada página é encaixada no quadro (sem distorcer),
 * centrada. O retângulo do elemento inclui a faixa, então selecionar e mover leva os dois.
 */
class Visor(
    id: IdElemento,
    z: Long,
    val anexo: String,
    /** Tamanho de cada página em pontos (largura, altura). */
    val paginasPt: List<Pair<Float, Float>>,
    largura: Float,
    val alturaQuadro: Float,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Retangular(id, z, largura, alturaQuadro + FOLGA_FAIXA + ALTURA_FAIXA, props, versaoProps, versaoCria) {
    val numPaginas get() = paginasPt.size

    /** A página [p] dentro do quadro, nas coordenadas locais. */
    fun pagina(p: Int): Retangulo {
        val (lp, ap) = paginasPt.getOrNull(p) ?: return Retangulo(0f, 0f, largura, alturaQuadro)
        if (!(lp > 0f) || !(ap > 0f)) return Retangulo(0f, 0f, largura, alturaQuadro)
        val s = minOf(largura / lp, alturaQuadro / ap)
        val l = lp * s
        val a = ap * s
        val x = (largura - l) / 2f
        val y = (alturaQuadro - a) / 2f
        return Retangulo(x, y, x + l, y + a)
    }

    /** A faixa de navegação, nas coordenadas locais. */
    val faixa get() = Retangulo(0f, alturaQuadro + FOLGA_FAIXA, largura, altura)

    /** Largura de cada botão ‹ › da faixa. */
    val larguraBotaoFaixa get() = minOf(largura / 3f, ALTURA_FAIXA * 1.6f)

    /**
     * O que há no ponto (lx, ly) das coordenadas locais com a página [p] aberta: um botão da
     * faixa, a borda esquerda/direita da página (toque de dedo vira a página), o resto da
     * página, ou null (fora da página e da faixa).
     */
    fun zonaEm(lx: Float, ly: Float, p: Int): ZonaVisor? {
        val f = faixa
        if (f.contem(lx, ly)) {
            val b = larguraBotaoFaixa
            return when {
                lx <= b -> ZonaVisor.FAIXA_ANTERIOR
                lx >= largura - b -> ZonaVisor.FAIXA_PROXIMA
                else -> ZonaVisor.FAIXA_NUMERO
            }
        }
        val pg = pagina(p)
        if (!pg.contem(lx, ly)) return null
        val borda = pg.largura * FRACAO_BORDA
        return when {
            lx <= pg.esq + borda -> ZonaVisor.BORDA_ANTERIOR
            lx >= pg.dir - borda -> ZonaVisor.BORDA_PROXIMA
            else -> ZonaVisor.PAGINA
        }
    }

    /** A página [p] no mundo: os 4 cantos (x, y alternados), para cortar o que é dela. */
    fun cantosPagina(p: Int): FloatArray {
        val r = pagina(p)
        val tr = props.transformacao
        val px = floatArrayOf(r.esq, r.dir, r.dir, r.esq)
        val py = floatArrayOf(r.topo, r.topo, r.base, r.base)
        return FloatArray(8) { i -> if (i % 2 == 0) tr.x(px[i / 2], py[i / 2]) else tr.y(px[i / 2], py[i / 2]) }
    }

    /** O ponto (x, y) do mundo cai na página [p]? */
    fun naPagina(x: Float, y: Float, p: Int): Boolean {
        val inv = props.transformacao.inversa() ?: return false
        return pagina(p).contem(inv.x(x, y), inv.y(x, y))
    }

    companion object {
        /** Altura da faixa de navegação e o espaço entre ela e o quadro, em unidades locais. */
        const val ALTURA_FAIXA = 56f
        const val FOLGA_FAIXA = 10f

        /** Fração da largura da página, de cada lado, em que um toque de dedo vira a página. */
        const val FRACAO_BORDA = 0.15f

        /** Chave do Meta com a página aberta (a partir de 0) do visualizador [id]. */
        fun chavePagina(id: IdElemento) = "visor.$id.pagina"

        /** O id do visualizador numa [chavePagina], ou null se a chave for de outra coisa. */
        fun idDaChave(chave: String): IdElemento? {
            if (!chave.startsWith("visor.") || !chave.endsWith(".pagina")) return null
            return IdElemento.ler(chave.substring(6, chave.length - 7))
        }
    }
}

data class OrdemDesenho(val z: Long, val id: IdElemento) : Comparable<OrdemDesenho> {
    override fun compareTo(other: OrdemDesenho) = compareValuesBy(this, other, { it.z }, { it.id })
}
