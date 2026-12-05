package br.caderno.sinc

/**
 * Decide o que fazer para a cópia do PC ficar igual aos arquivos deste aparelho (Kotlin puro).
 *
 * Os arquivos do caderno só crescem (logs) ou nunca mudam (anexos, `caderno.json`); a
 * compactação cria um segmento novo e apaga os antigos. Então quase sempre basta mandar o fim
 * de um log ou um arquivo novo, e apagar no PC o que sumiu daqui.
 *
 * O que está no PC e não está aqui nem foi visto antes por este aparelho é baixado: é a cópia
 * voltando para um tablet novo (ou reinstalado). O que este aparelho já tinha mandado e agora
 * não tem mais foi apagado aqui (compactação, Lixeira esvaziada) e é apagado no PC.
 */
object PlanoSinc {
    /** Um arquivo daqui: caminho relativo com "/", tamanho e data de modificação (ms). */
    data class Local(val tamanho: Long, val modificado: Long)

    /** Um arquivo no PC. */
    data class Remoto(val tamanho: Long, val sha256: String)

    /** Como um arquivo estava da última vez que daqui e o PC concordaram. */
    data class Visto(val tamanho: Long, val modificado: Long, val sha256: String)

    sealed class Acao {
        abstract val caminho: String

        /** Manda o arquivo inteiro (troca o do PC). */
        data class Enviar(override val caminho: String) : Acao()

        /**
         * Manda só o fim, a partir de [desde] (o tamanho no PC). Com [conferir], manda junto o
         * SHA-256 dos primeiros [desde] bytes daqui; se o PC tiver outra coisa, manda inteiro.
         */
        data class Acrescentar(override val caminho: String, val desde: Long, val conferir: Boolean) : Acao()

        /** Mesmo tamanho dos dois lados, mas sem registro de que são iguais: compara o SHA-256. */
        data class Conferir(override val caminho: String) : Acao()

        data class Baixar(override val caminho: String) : Acao()

        data class ApagarNoPc(override val caminho: String) : Acao()
    }

    class Resultado(
        val acoes: List<Acao>,
        /** Vistos que continuam valendo sem fazer nada (os outros são refeitos pelas ações). */
        val vistosMantidos: Map<String, Visto>,
    )

    /** Anexos nunca mudam (o nome é o SHA-256): continuar um envio cortado não precisa conferir. */
    fun imutavel(caminho: String): Boolean = caminho.split('/').let { it.size >= 2 && it[it.size - 2] == "anexos" }

    /**
     * [proprio]: arquivos que só este aparelho escreve (os logs com o prefixo dele). Um desses
     * que está no PC e não está aqui foi compactado ou apagado aqui; nunca é baixado de volta.
     */
    fun planejar(
        locais: Map<String, Local>,
        remotos: Map<String, Remoto>,
        vistos: Map<String, Visto>,
        proprio: (String) -> Boolean = { false },
    ): Resultado {
        val acoes = ArrayList<Acao>()
        val mantidos = HashMap<String, Visto>()
        for ((c, l) in locais.toSortedMap()) {
            val r = remotos[c]
            val v = vistos[c]
            when {
                r == null -> acoes += Acao.Enviar(c)
                v != null && v.tamanho == l.tamanho && v.modificado == l.modificado &&
                    r.tamanho == v.tamanho && r.sha256 == v.sha256 -> mantidos[c] = v
                r.tamanho < l.tamanho -> acoes += Acao.Acrescentar(c, r.tamanho, conferir = !imutavel(c))
                r.tamanho == l.tamanho -> acoes += Acao.Conferir(c)
                else -> acoes += Acao.Enviar(c)
            }
        }
        for ((c, _) in remotos.toSortedMap()) {
            if (c in locais) continue
            acoes += if (c in vistos || proprio(c)) Acao.ApagarNoPc(c) else Acao.Baixar(c)
        }
        return Resultado(acoes, mantidos)
    }
}
