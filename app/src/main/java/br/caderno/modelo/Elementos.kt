package br.caderno.modelo

import kotlin.math.max

/** Pincéis do app. [codigo] é o valor gravado no arquivo: nunca reaproveite um código. */
enum class TipoPincel(val codigo: Int, val rotulo: String) {
    CANETA(1, "Caneta"),
    MARCADOR(2, "Marcador"),
    MARCA_TEXTO(3, "Marca-texto"),
    LAPIS(4, "Lápis");

    /** Pincéis cuja espessura (e no lápis, a opacidade) segue a pressão. */
    val usaPressao get() = this == CANETA || this == LAPIS

    companion object {
        fun doCodigo(c: Int) = entries.firstOrNull { it.codigo == c } ?: CANETA
    }
}

/** Espessura relativa ao tamanho escolhido, na caneta: leve = 25%, pressão máxima = 160%. */
const val ESPESSURA_MIN = 0.25f
const val ESPESSURA_MAX = 1.6f

/** No lápis a pressão muda menos a espessura e mais a opacidade. */
const val LAPIS_ESPESSURA_MIN = 0.55f
const val LAPIS_ESPESSURA_MAX = 1.15f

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
            else -> 1f
        }
        return tamanho * mult / 2f
    }

    val meiaLarguraMaxima: Float
        get() = tamanho / 2f * when (tipo) {
            TipoPincel.CANETA -> ESPESSURA_MAX
            TipoPincel.LAPIS -> LAPIS_ESPESSURA_MAX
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

    /** Novas propriedades de um elemento (mover, recolorir, apagar, restaurar). */
    data class Altera(val id: IdElemento, override val versao: Versao, val props: Props) : Registro()

    /** Valor do caderno (ex.: "fundo"). */
    data class Meta(val chave: String, val valor: String, override val versao: Versao) : Registro()
}

/** Estado vivo de um traço na memória. */
class Traco(
    val id: IdElemento,
    val z: Long,
    val estilo: Estilo,
    val entradas: Entradas,
    props: Props,
    versaoProps: Versao,
    /** Versão do Cria, para a compactação saber quem criou. */
    val versaoCria: Versao,
) {
    var props: Props = props
        internal set
    var versaoProps: Versao = versaoProps
        internal set

    /** Limites nas coordenadas do traço, já com a espessura. */
    val limitesLocais: Retangulo = entradas.limites().expandir(max(estilo.meiaLarguraMaxima, 0.5f))

    val limitesMundo: Retangulo get() = props.transformacao.aplicar(limitesLocais)

    val visivel get() = !props.apagado

    /** Ordem de desenho: marca-texto por baixo, depois z, depois id. */
    val chaveOrdem: OrdemDesenho get() = OrdemDesenho(if (estilo.tipo == TipoPincel.MARCA_TEXTO) 0 else 1, z, id)
}

data class OrdemDesenho(val camada: Int, val z: Long, val id: IdElemento) : Comparable<OrdemDesenho> {
    override fun compareTo(other: OrdemDesenho) =
        compareValuesBy(this, other, { it.camada }, { it.z }, { it.id })
}
