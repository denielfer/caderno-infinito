package br.caderno.modelo

import kotlin.math.max

/** O que mudou na tela: caixa visível antes e depois (null = não estava/não está visível). */
data class Alteracao(val id: IdElemento, val antes: Retangulo?, val depois: Retangulo?)

/**
 * Estado de um caderno: a mescla de todos os registros de todos os aparelhos.
 * Aplicar é idempotente e não depende da ordem: em cada elemento vence a maior [Versao]
 * (last-writer-wins por elemento, como a reconciliação do Excalidraw).
 */
class Cena(val disp: Long) {
    private val tracos = HashMap<IdElemento, Traco>()
    private val pendentes = HashMap<IdElemento, Registro.Altera>()
    private val meta = HashMap<String, Registro.Meta>()
    val indice = IndiceEspacial<IdElemento>()

    /** Relógio de Lamport: maior valor visto até agora. */
    var relogio = 0L
        private set
    private var proximoN = 1L
    var maiorZ = 0L
        private set

    val quantidadeVisivel get() = indice.tamanho
    val todos: Collection<Traco> get() = tracos.values

    fun traco(id: IdElemento): Traco? = tracos[id]

    fun meta(chave: String): String? = meta[chave]?.valor
    fun registrosMeta(): Collection<Registro.Meta> = meta.values

    /** Alterações de elementos cujo Cria ainda não chegou (de outro aparelho, sincronizando). */
    fun pendentes(): Collection<Registro.Altera> = pendentes.values

    fun novaVersao() = Versao(++relogio, disp)
    fun novoId() = IdElemento(disp, proximoN++)
    fun novoZ() = ++maiorZ

    fun aplicarTodos(registros: Iterable<Registro>): List<Alteracao> = registros.mapNotNull { aplicar(it) }

    fun aplicar(r: Registro): Alteracao? {
        relogio = max(relogio, r.versao.lamport)
        return when (r) {
            is Registro.Cria -> aplicarCria(r)
            is Registro.Altera -> aplicarAltera(r)
            is Registro.Meta -> {
                val atual = meta[r.chave]
                if (atual == null || r.versao > atual.versao) meta[r.chave] = r
                null
            }
        }
    }

    private fun aplicarCria(r: Registro.Cria): Alteracao? {
        if (r.id.disp == disp) proximoN = max(proximoN, r.id.n + 1)
        maiorZ = max(maiorZ, r.z)
        if (tracos.containsKey(r.id)) return null
        val t = Traco(r.id, r.z, r.estilo, r.entradas, r.props, r.versao, r.versao)
        val pend = pendentes.remove(r.id)
        if (pend != null && pend.versao > t.versaoProps) {
            t.props = pend.props
            t.versaoProps = pend.versao
        }
        tracos[r.id] = t
        if (!t.visivel) return null
        val caixa = t.limitesMundo
        indice.inserir(t.id, caixa)
        return Alteracao(t.id, null, caixa)
    }

    private fun aplicarAltera(r: Registro.Altera): Alteracao? {
        val t = tracos[r.id]
        if (t == null) {
            val p = pendentes[r.id]
            if (p == null || r.versao > p.versao) pendentes[r.id] = r
            return null
        }
        if (r.versao <= t.versaoProps) return null
        val antes = if (t.visivel) t.limitesMundo else null
        t.props = r.props
        t.versaoProps = r.versao
        val depois = if (t.visivel) t.limitesMundo else null
        if (depois != null) indice.inserir(t.id, depois) else indice.remover(t.id)
        return Alteracao(t.id, antes, depois)
    }

    /** Traços visíveis cuja caixa toca [area], na ordem de desenho. */
    fun visiveisEm(area: Retangulo): List<Traco> =
        indice.consultar(area).mapNotNull { tracos[it] }.sortedBy { it.chaveOrdem }
}
