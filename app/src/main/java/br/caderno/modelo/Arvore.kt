package br.caderno.modelo

import java.text.Collator
import java.util.Locale

/** Tipo de um nó da árvore. [codigo] é o valor gravado no arquivo. */
enum class TipoNo(val codigo: String) {
    PASTA("pasta"),
    CADERNO("caderno");

    companion object {
        fun doCodigo(c: String?) = entries.firstOrNull { it.codigo == c }
    }
}

/**
 * Um nó como foi gravado. [maeGravada] é a pasta-mãe pedida (null = raiz); a que vale na tela
 * é [Arvore.mae], que corrige mãe sumida, apagada ou em ciclo. [lixeira] é quando foi para a
 * Lixeira (ms), ou null.
 */
data class No(
    val id: String,
    val tipo: TipoNo,
    val nome: String,
    val maeGravada: String?,
    val lixeira: Long?,
    val apagado: Boolean,
)

/**
 * A árvore de pastas e cadernos, montada a partir dos valores `Meta` do log da árvore: uma
 * chave por propriedade de cada nó (`no.<id>.tipo`, `.nome`, `.mae`, `.lixeira`, `.apagado`).
 * Cada propriedade é um registrador LWW independente, então renomear num aparelho e mover no
 * outro não se anulam.
 *
 * Imutável: cada mudança gera uma árvore nova. As edições ficam em [EdicaoArvore].
 *
 * Regras de leitura (iguais em todo aparelho):
 * - Nó sem tipo (o resto ainda não chegou na sincronização) não aparece.
 * - Mãe que não existe, foi apagada de vez ou não é pasta: o nó fica na raiz.
 * - Ciclo (dois aparelhos moveram A para dentro de B e B para dentro de A): o nó de menor id
 *   do ciclo vai para a raiz.
 * - Um nó está na Lixeira se ele ou alguma pasta acima dele está.
 */
class Arvore(valores: Map<String, String>) {
    val nos: Map<String, No>
    private val maes: Map<String, String?>
    private val filhosDe: Map<String?, List<No>>

    init {
        val campos = HashMap<String, HashMap<String, String>>()
        for ((chave, valor) in valores) {
            if (!chave.startsWith(PREFIXO)) continue
            val ponto = chave.lastIndexOf('.')
            if (ponto <= PREFIXO.length) continue
            val id = chave.substring(PREFIXO.length, ponto)
            campos.getOrPut(id) { HashMap() }[chave.substring(ponto + 1)] = valor
        }
        val lidos = HashMap<String, No>()
        for ((id, c) in campos) {
            val tipo = TipoNo.doCodigo(c[CAMPO_TIPO]) ?: continue
            lidos[id] = No(
                id = id,
                tipo = tipo,
                nome = c[CAMPO_NOME]?.takeIf { it.isNotBlank() } ?: SEM_TITULO,
                maeGravada = c[CAMPO_MAE]?.takeIf { it.isNotEmpty() },
                lixeira = c[CAMPO_LIXEIRA]?.toLongOrNull(),
                apagado = c[CAMPO_APAGADO] == "1",
            )
        }
        nos = lidos
        maes = calcularMaes(lidos)
        val agrupados = HashMap<String?, MutableList<No>>()
        for (n in lidos.values) if (!n.apagado) agrupados.getOrPut(maes[n.id]) { ArrayList() } += n
        filhosDe = agrupados.mapValues { (_, l) -> l.sortedWith(ORDEM) }
    }

    fun no(id: String): No? = nos[id]?.takeIf { !it.apagado }

    /** A pasta-mãe que vale (null = raiz). */
    fun mae(id: String): String? = maes[id]

    /** O nó ou alguma pasta acima dele está na Lixeira. */
    fun naLixeira(id: String): Boolean {
        var atual: String? = id
        var passos = 0
        while (atual != null && passos++ <= nos.size) {
            val n = nos[atual] ?: return false
            if (n.lixeira != null) return true
            atual = maes[atual]
        }
        return false
    }

    /** Existe, não foi apagado de vez e não está na Lixeira. */
    fun ativo(id: String): Boolean = no(id) != null && !naLixeira(id)

    /** Filhos ativos de uma pasta (null = raiz): pastas antes, depois cadernos, cada grupo por nome. */
    fun filhos(mae: String?): List<No> = filhosDe[mae].orEmpty().filter { it.lixeira == null }

    /** O que aparece na Lixeira: o que foi mandado para lá, sem o que está dentro de uma pasta também mandada. */
    fun lixeira(): List<No> = nos.values
        .filter { n -> !n.apagado && n.lixeira != null && maes[n.id]?.let { !naLixeira(it) } != false }
        .sortedByDescending { it.lixeira }

    /** Todos os nós abaixo de [id] (que não foram apagados de vez), em qualquer estado. */
    fun descendentes(id: String): List<No> {
        val saida = ArrayList<No>()
        val pilha = ArrayDeque(filhosDe[id].orEmpty())
        while (pilha.isNotEmpty()) {
            val n = pilha.removeLast()
            saida += n
            pilha.addAll(filhosDe[n.id].orEmpty())
        }
        return saida
    }

    fun cadernosAtivos(): List<No> = nos.values.filter { it.tipo == TipoNo.CADERNO && ativo(it.id) }

    /** Pastas da raiz até a mãe de [id] (sem ele). */
    fun caminho(id: String): List<No> {
        val saida = ArrayList<No>()
        var atual = maes[id]
        while (atual != null && saida.size <= nos.size) {
            val n = nos[atual] ?: break
            saida.add(0, n)
            atual = maes[atual]
        }
        return saida
    }

    /** Dá para pôr [id] dentro de [destino] (null = raiz)? Não pode ser ele mesmo nem algo abaixo dele. */
    fun podeMover(id: String, destino: String?): Boolean {
        if (no(id) == null) return false
        if (destino == null) return true
        val d = no(destino) ?: return false
        if (d.tipo != TipoNo.PASTA || !ativo(destino)) return false
        if (destino == id) return false
        return caminho(destino).none { it.id == id }
    }

    /** Pastas ativas em ordem de árvore, com o nível (0 = na raiz). */
    fun pastasEmOrdem(): List<Pair<No, Int>> {
        val saida = ArrayList<Pair<No, Int>>()
        fun visitar(mae: String?, nivel: Int) {
            for (n in filhos(mae)) if (n.tipo == TipoNo.PASTA) {
                saida += n to nivel
                visitar(n.id, nivel + 1)
            }
        }
        visitar(null, 0)
        return saida
    }

    /** Pastas e cadernos ativos em ordem de árvore (cada pasta seguida do que tem dentro), com o nível. */
    fun tudoEmOrdem(): List<Pair<No, Int>> {
        val saida = ArrayList<Pair<No, Int>>()
        fun visitar(mae: String?, nivel: Int) {
            for (n in filhos(mae)) {
                saida += n to nivel
                if (n.tipo == TipoNo.PASTA) visitar(n.id, nivel + 1)
            }
        }
        visitar(null, 0)
        return saida
    }

    /** O caderno ativo editado por último segundo [editadoEm] (ms), fora [exceto]. */
    fun maisRecente(editadoEm: (String) -> Long, exceto: String? = null): No? =
        cadernosAtivos().filter { it.id != exceto }.maxWithOrNull(compareBy<No> { editadoEm(it.id) }.thenBy { it.id })

    companion object {
        const val PREFIXO = "no."
        const val CAMPO_TIPO = "tipo"
        const val CAMPO_NOME = "nome"
        const val CAMPO_MAE = "mae"
        const val CAMPO_LIXEIRA = "lixeira"
        const val CAMPO_APAGADO = "apagado"
        const val SEM_TITULO = "Sem título"

        fun chave(id: String, campo: String) = "$PREFIXO$id.$campo"

        private val colador: Collator = Collator.getInstance(Locale.forLanguageTag("pt-BR")).apply {
            strength = Collator.SECONDARY
        }

        /** Pastas antes; depois por nome (sem diferenciar maiúsculas); empate pelo id. */
        val ORDEM: Comparator<No> = Comparator { a, b ->
            if (a.tipo != b.tipo) return@Comparator if (a.tipo == TipoNo.PASTA) -1 else 1
            val c = synchronized(colador) { colador.compare(a.nome, b.nome) }
            if (c != 0) c else a.id.compareTo(b.id)
        }

        /** A mãe que vale para cada nó, corrigindo mãe inválida e quebrando ciclos. */
        private fun calcularMaes(nos: Map<String, No>): Map<String, String?> {
            val maes = HashMap<String, String?>()
            for (n in nos.values) {
                val m = n.maeGravada?.let { nos[it] }
                maes[n.id] = if (m != null && !m.apagado && m.tipo == TipoNo.PASTA && m.id != n.id) m.id else null
            }
            // Ciclos: segue cada cadeia; ao reencontrar um nó da cadeia atual, a raiz recebe o menor id do ciclo.
            val estado = HashMap<String, Int>() // 1 = na cadeia atual, 2 = resolvido
            for (inicio in nos.keys.sorted()) {
                if (estado[inicio] == 2) continue
                val cadeia = ArrayList<String>()
                var atual: String? = inicio
                while (atual != null && estado[atual] == null) {
                    estado[atual] = 1
                    cadeia += atual
                    atual = maes[atual]
                }
                if (atual != null && estado[atual] == 1) {
                    val ciclo = cadeia.subList(cadeia.indexOf(atual), cadeia.size)
                    maes[ciclo.min()] = null
                }
                for (c in cadeia) estado[c] = 2
            }
            return maes
        }
    }
}

/** As edições da árvore: cada uma devolve os valores `Meta` (chave, valor) a gravar. */
object EdicaoArvore {
    fun criar(id: String, tipo: TipoNo, nome: String, mae: String?): List<Pair<String, String>> = listOf(
        Arvore.chave(id, Arvore.CAMPO_TIPO) to tipo.codigo,
        Arvore.chave(id, Arvore.CAMPO_NOME) to limparNome(nome),
        Arvore.chave(id, Arvore.CAMPO_MAE) to (mae ?: ""),
    )

    fun renomear(id: String, nome: String) = listOf(Arvore.chave(id, Arvore.CAMPO_NOME) to limparNome(nome))

    fun mover(a: Arvore, id: String, destino: String?): List<Pair<String, String>> {
        if (!a.podeMover(id, destino) || a.mae(id) == destino) return emptyList()
        return listOf(Arvore.chave(id, Arvore.CAMPO_MAE) to (destino ?: ""))
    }

    fun paraLixeira(id: String, agoraMs: Long) = listOf(Arvore.chave(id, Arvore.CAMPO_LIXEIRA) to agoraMs.toString())

    /** Tira da Lixeira; se a pasta-mãe não estiver mais ativa, volta para a raiz. */
    fun restaurar(a: Arvore, id: String): List<Pair<String, String>> {
        val saida = mutableListOf(Arvore.chave(id, Arvore.CAMPO_LIXEIRA) to "")
        val mae = a.mae(id)
        if (mae != null && !a.ativo(mae)) saida += Arvore.chave(id, Arvore.CAMPO_MAE) to ""
        return saida
    }

    /** Apaga de vez [ids] e tudo abaixo deles. Devolve os valores e os cadernos cujos arquivos podem sair. */
    fun apagarDeVez(a: Arvore, ids: Collection<String>): Pair<List<Pair<String, String>>, List<String>> {
        val todos = LinkedHashMap<String, No>()
        for (id in ids) {
            val n = a.no(id) ?: continue
            todos[n.id] = n
            for (d in a.descendentes(id)) todos[d.id] = d
        }
        val valores = todos.keys.map { Arvore.chave(it, Arvore.CAMPO_APAGADO) to "1" }
        val cadernos = todos.values.filter { it.tipo == TipoNo.CADERNO }.map { it.id }
        return valores to cadernos
    }

    fun esvaziarLixeira(a: Arvore) = apagarDeVez(a, a.lixeira().map { it.id })

    /** Cadernos que existem no disco sem nó na árvore (o da fase 1, ou criados antes): entram na raiz. */
    fun adotar(a: Arvore, idsNoDisco: Collection<String>, nome: (String) -> String): List<Pair<String, String>> =
        idsNoDisco.sorted().filter { a.nos[it] == null }.flatMap { criar(it, TipoNo.CADERNO, nome(it), null) }

    fun limparNome(nome: String): String =
        nome.replace(Regex("\\s+"), " ").trim().take(MAX_NOME).ifEmpty { Arvore.SEM_TITULO }

    const val MAX_NOME = 120
}
