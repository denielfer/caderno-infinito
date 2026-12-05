package br.caderno.modelo

import kotlin.math.max

/** O que mudou na tela: caixa visível antes e depois (null = não estava/não está visível). */
data class Alteracao(val id: IdElemento, val antes: Retangulo?, val depois: Retangulo?)

/**
 * Estado de um caderno: a mescla de todos os registros de todos os aparelhos.
 * Aplicar é idempotente e não depende da ordem: em cada elemento vence a maior [Versao]
 * (last-writer-wins por elemento, como a reconciliação do Excalidraw).
 *
 * O [indice] guarda só o que está **na tela**: não apagado e, se pertence a uma página de
 * visualizador ([Dono]), com essa página aberta e o visualizador na tela.
 */
class Cena(val disp: Long) {
    private val elementos = HashMap<IdElemento, Elemento>()
    private val listaImagens = ArrayList<Imagem>()
    private val listaVisores = ArrayList<Visor>()
    private val pendentes = HashMap<IdElemento, Registro.Altera>()
    private val meta = HashMap<String, Registro.Meta>()
    private val donos = HashMap<IdElemento, Registro.NaPagina>()
    /** Visualizador -> elementos que pertencem a alguma página dele (existindo ou não ainda). */
    private val filhos = HashMap<IdElemento, HashSet<IdElemento>>()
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

    /** Todos os visualizadores de PDF (inclusive apagados). */
    val visores: List<Visor> get() = listaVisores

    fun elemento(id: IdElemento): Elemento? = elementos[id]
    fun traco(id: IdElemento): Traco? = elementos[id] as? Traco
    fun imagem(id: IdElemento): Imagem? = elementos[id] as? Imagem
    fun visor(id: IdElemento): Visor? = elementos[id] as? Visor

    fun meta(chave: String): String? = meta[chave]?.valor
    fun registrosMeta(): Collection<Registro.Meta> = meta.values

    /** Alterações de elementos cujo Cria ainda não chegou (de outro aparelho, sincronizando). */
    fun pendentes(): Collection<Registro.Altera> = pendentes.values

    /** Os registros de página que valem agora (para a compactação). */
    fun registrosDono(): Collection<Registro.NaPagina> = donos.values

    /** A página de visualizador a que [id] pertence, ou null (solto no caderno). */
    fun dono(id: IdElemento): Dono? = donos[id]?.dono

    /** Os elementos (que existem) de todas as páginas do visualizador [visor]. */
    fun filhosDe(visor: IdElemento): List<Elemento> =
        filhos[visor].orEmpty().mapNotNull { elementos[it] }.filter { dono(it.id)?.visor == visor }

    /** A página aberta do visualizador (0 se nunca mudou ou se o valor gravado não serve). */
    fun paginaAtual(v: Visor): Int {
        val p = meta(Visor.chavePagina(v.id))?.toIntOrNull() ?: 0
        return p.coerceIn(0, max(0, v.numPaginas - 1))
    }

    /** O elemento aparece na tela? (não apagado e, se for de uma página, com ela aberta). */
    fun naTela(el: Elemento): Boolean {
        if (!el.visivel) return false
        if (el is Visor) return true
        val d = dono(el.id) ?: return true
        val v = elementos[d.visor] as? Visor ?: return false
        return v.visivel && paginaAtual(v) == d.pagina
    }

    fun novaVersao() = Versao(++relogio, disp)
    fun novoId() = IdElemento(disp, proximoN++)
    fun novoZ() = ++maiorZ

    fun aplicarTodos(registros: Iterable<Registro>): List<Alteracao> {
        val saida = ArrayList<Alteracao>()
        for (r in registros) aplicar(r, saida)
        return saida
    }

    fun aplicar(r: Registro): List<Alteracao> = ArrayList<Alteracao>().also { aplicar(r, it) }

    private fun aplicar(r: Registro, saida: MutableList<Alteracao>) {
        relogio = max(relogio, r.versao.lamport)
        when (r) {
            is Registro.Cria -> aplicarCria(r.id, r.z, r.versao, saida) {
                Traco(r.id, r.z, r.estilo, r.entradas, r.props, r.versao, r.versao)
            }
            is Registro.CriaImagem -> aplicarCria(r.id, r.z, r.versao, saida) {
                Imagem(r.id, r.z, r.fonte, r.largura, r.altura, r.props, r.versao, r.versao)
            }
            is Registro.CriaLink -> aplicarCria(r.id, r.z, r.versao, saida) {
                Link(r.id, r.z, r.destino, r.largura, r.altura, r.props, r.versao, r.versao)
            }
            is Registro.CriaVisor -> aplicarCria(r.id, r.z, r.versao, saida) {
                Visor(r.id, r.z, r.anexo, r.paginasPt, r.largura, r.altura, r.props, r.versao, r.versao)
            }
            is Registro.Altera -> aplicarAltera(r, saida)
            is Registro.NaPagina -> aplicarNaPagina(r, saida)
            is Registro.Meta -> {
                val atual = meta[r.chave]
                if (atual == null || r.versao > atual.versao) {
                    meta[r.chave] = r
                    val idVisor = Visor.idDaChave(r.chave)
                    val v = idVisor?.let { elementos[it] as? Visor }
                    if (v != null) {
                        // Trocou a página: a imagem do visualizador muda e os filhos entram ou saem.
                        indice.limites(v.id)?.let { saida += Alteracao(v.id, it, it) }
                        reindexarFilhos(v.id, saida)
                    }
                }
            }
        }
    }

    private inline fun aplicarCria(id: IdElemento, z: Long, versao: Versao, saida: MutableList<Alteracao>, novo: () -> Elemento) {
        if (id.disp == disp) proximoN = max(proximoN, id.n + 1)
        maiorZ = max(maiorZ, z)
        if (elementos.containsKey(id)) return
        val t = novo()
        val pend = pendentes.remove(id)
        if (pend != null && pend.versao > versao) {
            t.props = pend.props
            t.versaoProps = pend.versao
        }
        elementos[id] = t
        if (t is Imagem) listaImagens += t
        if (t is Visor) listaVisores += t
        reindexar(t, sempre = false)?.let { saida += it }
        if (t is Visor) reindexarFilhos(t.id, saida)
    }

    private fun aplicarAltera(r: Registro.Altera, saida: MutableList<Alteracao>) {
        val t = elementos[r.id]
        if (t == null) {
            val p = pendentes[r.id]
            if (p == null || r.versao > p.versao) pendentes[r.id] = r
            return
        }
        if (r.versao <= t.versaoProps) return
        t.props = r.props
        t.versaoProps = r.versao
        reindexar(t, sempre = true)?.let { saida += it }
        if (t is Visor) reindexarFilhos(t.id, saida)
    }

    private fun aplicarNaPagina(r: Registro.NaPagina, saida: MutableList<Alteracao>) {
        val atual = donos[r.id]
        if (atual != null && r.versao <= atual.versao) return
        atual?.dono?.let { filhos[it.visor]?.remove(r.id) }
        donos[r.id] = r
        r.dono?.let { filhos.getOrPut(it.visor) { HashSet() } += r.id }
        elementos[r.id]?.let { el -> reindexar(el, sempre = false)?.let { saida += it } }
    }

    /**
     * Põe [el] no índice ou o tira de lá conforme [naTela]. Devolve a alteração na tela, ou null
     * se nada mudou ([sempre]: devolve mesmo com a caixa igual, porque o desenho pode ter mudado).
     */
    private fun reindexar(el: Elemento, sempre: Boolean): Alteracao? {
        val antes = indice.limites(el.id)
        val depois = if (naTela(el)) el.limitesMundo else null
        if (depois != null) indice.inserir(el.id, depois) else if (antes != null) indice.remover(el.id)
        if (!sempre && antes == depois) return null
        if (antes == null && depois == null) return null
        return Alteracao(el.id, antes, depois)
    }

    private fun reindexarFilhos(visor: IdElemento, saida: MutableList<Alteracao>) {
        for (id in filhos[visor].orEmpty()) {
            val el = elementos[id] ?: continue
            reindexar(el, sempre = false)?.let { saida += it }
        }
    }

    /** Elementos na tela cuja caixa toca [area], na ordem de desenho. */
    fun visiveisEm(area: Retangulo): List<Elemento> =
        indice.consultar(area).mapNotNull { elementos[it] }.sortedBy { it.chaveOrdem }

    /** O elemento retangular (imagem, link ou visualizador) na tela mais de cima no ponto (x, y) do mundo, ou null. */
    fun retangularEm(x: Float, y: Float): Retangular? =
        indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Retangular }
            .filter { it.contem(x, y) && cortePermite(it, x, y) }.maxByOrNull { it.chaveOrdem }

    /**
     * O link no ponto (x, y), se for ele o elemento retangular mais de cima ali (uma imagem posta
     * por cima tapa o link). Traços por cima não tapam: escrever sobre o cartão não o desliga.
     */
    fun linkEm(x: Float, y: Float): Link? = retangularEm(x, y) as? Link

    /** O visualizador na tela mais de cima no ponto (x, y) do mundo (página ou faixa), ou null. */
    fun visorEm(x: Float, y: Float): Visor? =
        indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Visor }
            .filter { it.contem(x, y) }.maxByOrNull { it.chaveOrdem }

    /**
     * A página aberta em que o ponto (x, y) do mundo cai, do visualizador mais de cima ali, ou
     * null: é a página dona do que for criado nesse ponto.
     */
    fun paginaEm(x: Float, y: Float): Dono? {
        val v = indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Visor }
            .filter { it.naPagina(x, y, paginaAtual(it)) }.maxByOrNull { it.chaveOrdem } ?: return null
        return Dono(v.id, paginaAtual(v))
    }

    /**
     * O ponto (x, y) está dentro do que se vê de [el]? Quem pertence a uma página é cortado na
     * borda dela: a parte de fora não se toca, não se apaga e não se seleciona.
     */
    fun cortePermite(el: Elemento, x: Float, y: Float): Boolean {
        val d = dono(el.id) ?: return true
        val v = elementos[d.visor] as? Visor ?: return false
        return v.naPagina(x, y, d.pagina)
    }

    /** O visualizador que corta [el] (o dono dele, se estiver na tela), ou null. */
    fun visorQueCorta(el: Elemento): Visor? {
        val d = dono(el.id) ?: return null
        return elementos[d.visor] as? Visor
    }
}
