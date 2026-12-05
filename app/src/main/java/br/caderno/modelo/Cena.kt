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
    private val elementos = HashMap<IdElemento, Elemento>()
    private val listaImagens = ArrayList<Imagem>()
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
    val todos: Collection<Elemento> get() = elementos.values

    /** Todas as imagens (inclusive apagadas), para a camada percorrer sem consultar o índice inteiro. */
    val imagens: List<Imagem> get() = listaImagens

    fun elemento(id: IdElemento): Elemento? = elementos[id]
    fun traco(id: IdElemento): Traco? = elementos[id] as? Traco
    fun imagem(id: IdElemento): Imagem? = elementos[id] as? Imagem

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
            is Registro.Cria -> aplicarCria(r.id, r.z, r.versao) {
                Traco(r.id, r.z, r.estilo, r.entradas, r.props, r.versao, r.versao)
            }
            is Registro.CriaImagem -> aplicarCria(r.id, r.z, r.versao) {
                Imagem(r.id, r.z, r.fonte, r.largura, r.altura, r.props, r.versao, r.versao)
            }
            is Registro.CriaLink -> aplicarCria(r.id, r.z, r.versao) {
                Link(r.id, r.z, r.destino, r.largura, r.altura, r.props, r.versao, r.versao)
            }
            is Registro.Altera -> aplicarAltera(r)
            is Registro.Meta -> {
                val atual = meta[r.chave]
                if (atual == null || r.versao > atual.versao) meta[r.chave] = r
                null
            }
        }
    }

    private inline fun aplicarCria(id: IdElemento, z: Long, versao: Versao, novo: () -> Elemento): Alteracao? {
        if (id.disp == disp) proximoN = max(proximoN, id.n + 1)
        maiorZ = max(maiorZ, z)
        if (elementos.containsKey(id)) return null
        val t = novo()
        val pend = pendentes.remove(id)
        if (pend != null && pend.versao > versao) {
            t.props = pend.props
            t.versaoProps = pend.versao
        }
        elementos[id] = t
        if (t is Imagem) listaImagens += t
        if (!t.visivel) return null
        val caixa = t.limitesMundo
        indice.inserir(t.id, caixa)
        return Alteracao(t.id, null, caixa)
    }

    private fun aplicarAltera(r: Registro.Altera): Alteracao? {
        val t = elementos[r.id]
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

    /** Elementos visíveis cuja caixa toca [area], na ordem de desenho. */
    fun visiveisEm(area: Retangulo): List<Elemento> =
        indice.consultar(area).mapNotNull { elementos[it] }.sortedBy { it.chaveOrdem }

    /** O elemento retangular (imagem ou link) visível mais de cima no ponto (x, y) do mundo, ou null. */
    fun retangularEm(x: Float, y: Float): Retangular? =
        indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Retangular }
            .filter { it.contem(x, y) }.maxByOrNull { it.chaveOrdem }

    /**
     * O link no ponto (x, y), se for ele o elemento retangular mais de cima ali (uma imagem posta
     * por cima tapa o link). Traços por cima não tapam: escrever sobre o cartão não o desliga.
     */
    fun linkEm(x: Float, y: Float): Link? = retangularEm(x, y) as? Link
}
