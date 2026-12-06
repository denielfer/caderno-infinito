package br.caderno.modelo

/**
 * Uma camada do caderno. A ordem de desenho é primeiro a da camada ([ordem], menor embaixo) e,
 * dentro dela, a altura de cada elemento ([Elemento.z]).
 *
 * As propriedades ficam em registros Meta do caderno, uma chave por propriedade
 * ("camada.<id>.nome", ".ordem", ".oculta", ".travada", ".opacidade", ".apagada"), cada uma LWW.
 */
data class Camada(
    val id: String,
    val nome: String,
    val ordem: Double,
    val oculta: Boolean = false,
    val travada: Boolean = false,
    /** 0..1. */
    val opacidade: Float = 1f,
) {
    /** Dá para desenhar, apagar e selecionar nela. */
    val editavel get() = !oculta && !travada
}

/** A posição de desenho de um elemento: camada, depois altura, depois id. Maior fica por cima. */
data class ChaveDesenho(val ordemCamada: Double, val z: Long, val id: IdElemento) : Comparable<ChaveDesenho> {
    override fun compareTo(other: ChaveDesenho): Int {
        val c = ordemCamada.compareTo(other.ordemCamada)
        if (c != 0) return c
        val cz = z.compareTo(other.z)
        if (cz != 0) return cz
        return id.compareTo(other.id)
    }
}

object Camadas {
    /** A camada de quem não tem registro de camada (tudo o que existia antes das camadas). */
    const val BASE = "base"

    const val NOME = "nome"
    const val ORDEM = "ordem"
    const val OCULTA = "oculta"
    const val TRAVADA = "travada"
    const val OPACIDADE = "opacidade"
    const val APAGADA = "apagada"

    const val NOME_BASE = "Camada 1"

    private const val PREFIXO = "camada."
    private val ID_VALIDO = Regex("[A-Za-z0-9:_-]{1,40}")
    private val PROPRIEDADES = setOf(NOME, ORDEM, OCULTA, TRAVADA, OPACIDADE, APAGADA)

    fun idValido(id: String) = ID_VALIDO.matches(id)

    fun chave(id: String, propriedade: String) = "$PREFIXO$id.$propriedade"

    /** (id da camada, propriedade) de uma [chave], ou null se a chave for de outra coisa. */
    fun daChave(chave: String): Pair<String, String>? {
        if (!chave.startsWith(PREFIXO)) return null
        val ponto = chave.lastIndexOf('.')
        if (ponto <= PREFIXO.length) return null
        val id = chave.substring(PREFIXO.length, ponto)
        val prop = chave.substring(ponto + 1)
        if (!idValido(id) || prop !in PROPRIEDADES) return null
        return id to prop
    }

    /**
     * Monta a camada [id] a partir dos valores gravados ([valor] devolve o Meta de cada
     * propriedade). Null se ela não existe: foi apagada ou nunca foi criada (sem nome) e
     * ninguém está nela ([temMembros]).
     */
    fun montar(id: String, temMembros: () -> Boolean, valor: (String) -> String?): Camada? {
        if (valor(APAGADA) == "1") return null
        val nome = valor(NOME)
        // [temMembros] varre a camada: só quando decide (sem nome e não é a base).
        if (nome == null && id != BASE && !temMembros()) return null
        return Camada(
            id = id,
            nome = nome?.takeIf { it.isNotBlank() } ?: if (id == BASE) NOME_BASE else "Camada",
            ordem = valor(ORDEM)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: if (id == BASE) 0.0 else 1e9,
            oculta = valor(OCULTA) == "1",
            travada = valor(TRAVADA) == "1",
            opacidade = valor(OPACIDADE)?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
        )
    }

    /** Uma ordem entre [abaixo] e [acima] (null = sem vizinho daquele lado). */
    fun ordemEntre(abaixo: Double?, acima: Double?): Double = when {
        abaixo == null && acima == null -> 0.0
        abaixo == null -> acima!! - 1.0
        acima == null -> abaixo + 1.0
        else -> (abaixo + acima) / 2.0
    }

    /** Um nome "Camada N" que ainda não existe entre [nomes]. */
    fun nomeNovo(nomes: Collection<String>): String {
        var n = nomes.size + 1
        while ("Camada $n" in nomes) n++
        return "Camada $n"
    }
}
