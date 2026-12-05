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
}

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

/** Elemento que ocupa um retângulo (0, 0)–([largura], [altura]) nas coordenadas locais: imagem ou link. */
sealed class Retangular(
    id: IdElemento,
    z: Long,
    val largura: Float,
    val altura: Float,
    props: Props,
    versaoProps: Versao,
    versaoCria: Versao,
) : Elemento(id, z, props, versaoProps, versaoCria) {
    override val limitesLocais = Retangulo(0f, 0f, largura, altura)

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

data class OrdemDesenho(val z: Long, val id: IdElemento) : Comparable<OrdemDesenho> {
    override fun compareTo(other: OrdemDesenho) = compareValuesBy(this, other, { it.z }, { it.id })
}
