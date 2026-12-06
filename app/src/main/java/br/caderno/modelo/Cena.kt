package br.caderno.modelo

import kotlin.math.max

/**
 * O que mudou na tela: caixa visível antes e depois (null = não estava/não está visível).
 * [camadaAntes]: a camada em que [antes] estava desenhada, quando o elemento trocou de camada.
 */
data class Alteracao(val id: IdElemento, val antes: Retangulo?, val depois: Retangulo?, val camadaAntes: String? = null)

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
    private val listaLinks = ArrayList<Link>()
    private val listaVisores = ArrayList<Visor>()
    private val pendentes = HashMap<IdElemento, Registro.Altera>()
    private val pendentesTexto = HashMap<IdElemento, Registro.AlteraTexto>()
    private val meta = HashMap<String, Registro.Meta>()
    private val donos = HashMap<IdElemento, Registro.NaPagina>()
    /** Visualizador -> elementos que pertencem a alguma página dele (existindo ou não ainda). */
    private val filhos = HashMap<IdElemento, HashSet<IdElemento>>()
    private val naCamada = HashMap<IdElemento, Registro.NaCamada>()
    /** Camada -> elementos dela (existindo ou não ainda); quem não tem registro está em [Camadas.BASE]. */
    private val membros = HashMap<String, HashSet<IdElemento>>()
    /** As camadas já montadas a partir dos Meta (null = não existe); limpo quando um Meta de camada muda. */
    private val camadasMontadas = HashMap<String, Camada?>()
    private var listaCamadas: List<Camada>? = null

    /** Muda a cada alteração em camadas ou em quem está nelas (para o painel saber quando reler). */
    var versaoCamadas = 0L
        private set

    /**
     * Muda quando a ordem ou a opacidade de alguma camada muda: o desenho muda sem nenhum
     * elemento mudar (essas propriedades não geram [Alteracao], a tela as lê ao compor).
     */
    var versaoAparencia = 0L
        private set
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
    val links: List<Link> get() = listaLinks

    /** Todos os visualizadores de PDF (inclusive apagados). */
    val visores: List<Visor> get() = listaVisores

    fun elemento(id: IdElemento): Elemento? = elementos[id]
    fun traco(id: IdElemento): Traco? = elementos[id] as? Traco
    fun imagem(id: IdElemento): Imagem? = elementos[id] as? Imagem
    fun visor(id: IdElemento): Visor? = elementos[id] as? Visor
    fun caixaTexto(id: IdElemento): CaixaTexto? = elementos[id] as? CaixaTexto

    fun meta(chave: String): String? = meta[chave]?.valor
    fun registrosMeta(): Collection<Registro.Meta> = meta.values

    /** Alterações de elementos cujo Cria ainda não chegou (de outro aparelho, sincronizando). */
    fun pendentes(): Collection<Registro.Altera> = pendentes.values

    /** Conteúdos de caixas de texto cujo Cria ainda não chegou. */
    fun pendentesTexto(): Collection<Registro.AlteraTexto> = pendentesTexto.values

    /** Os registros de página que valem agora (para a compactação). */
    fun registrosDono(): Collection<Registro.NaPagina> = donos.values

    /** Os registros de camada que valem agora (para a compactação). */
    fun registrosCamada(): Collection<Registro.NaCamada> = naCamada.values

    /** A camada a que o elemento [id] pertence. */
    fun camadaDe(id: IdElemento): String = naCamada[id]?.camada ?: Camadas.BASE

    /** A camada [id], ou null se não existe (apagada ou nunca criada). */
    fun camada(id: String): Camada? = camadasMontadas.getOrPut(id) {
        Camadas.montar(id, temMembros = { membros[id].orEmpty().any { elementos[it]?.visivel == true } }) { prop ->
            meta(Camadas.chave(id, prop))
        }
    }

    /** As camadas que existem, de baixo para cima. Sempre tem pelo menos uma. */
    val camadas: List<Camada>
        get() = listaCamadas ?: run {
            val ids = HashSet<String>()
            ids += Camadas.BASE
            for (k in meta.keys) Camadas.daChave(k)?.let { ids += it.first }
            for ((c, m) in membros) if (m.isNotEmpty()) ids += c
            val existentes = ids.mapNotNull { camada(it) }.sortedWith(compareBy<Camada> { it.ordem }.thenBy { it.id })
            existentes.ifEmpty { listOf(Camada(Camadas.BASE, Camadas.NOME_BASE, 0.0)) }
        }.also { listaCamadas = it }

    /** A camada [preferida], se existe; senão a de cima. */
    fun camadaValida(preferida: String?): String =
        preferida?.takeIf { camada(it) != null } ?: camadas.last().id

    /** Os elementos visíveis (não apagados) da camada [camada]. */
    fun elementosDaCamada(camada: String): List<Elemento> =
        membros[camada].orEmpty().mapNotNull { elementos[it] }.filter { it.visivel && camadaDe(it.id) == camada }

    /** A ordem de desenho de [el]: a da camada, depois a altura dele. */
    fun chaveDesenho(el: Elemento): ChaveDesenho =
        ChaveDesenho(camada(camadaDe(el.id))?.ordem ?: Double.MAX_VALUE, el.z, el.id)

    /** A opacidade (0..1) com que [el] é desenhado: a da camada dele. */
    fun opacidade(el: Elemento): Float = camada(camadaDe(el.id))?.opacidade ?: 1f

    private fun camadaVisivel(id: String) = camada(id)?.oculta == false

    /**
     * [el] apareceria se a camada dele estivesse à mostra (para a miniatura de uma camada oculta):
     * não apagado e, se é de uma página, com ela aberta.
     */
    fun visivelSeMostrada(el: Elemento): Boolean {
        if (!el.visivel || camada(camadaDe(el.id)) == null) return false
        if (el is Visor) return true
        val d = dono(el.id) ?: return true
        val v = elementos[d.visor] as? Visor ?: return false
        return v.visivel && paginaAtual(v) == d.pagina
    }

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
        if (!el.visivel || !camadaVisivel(camadaDe(el.id))) return false
        if (el is Visor) return true
        val d = dono(el.id) ?: return true
        val v = elementos[d.visor] as? Visor ?: return false
        // A página some junto com a camada do visualizador.
        return v.visivel && camadaVisivel(camadaDe(v.id)) && paginaAtual(v) == d.pagina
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
            is Registro.CriaTexto -> aplicarCria(r.id, r.z, r.versao, saida) {
                CaixaTexto(r.id, r.z, r.conteudo, r.versao, r.props, r.versao, r.versao)
            }
            is Registro.Altera -> aplicarAltera(r, saida)
            is Registro.AlteraTexto -> aplicarAlteraTexto(r, saida)
            is Registro.NaPagina -> aplicarNaPagina(r, saida)
            is Registro.NaCamada -> aplicarNaCamada(r, saida)
            is Registro.Meta -> {
                val atual = meta[r.chave]
                if (atual == null || r.versao > atual.versao) {
                    meta[r.chave] = r
                    Camadas.daChave(r.chave)?.let { (camada, prop) -> camadaMudou(camada, prop, saida) }
                    val idVisor = Visor.idDaChave(r.chave)
                    val v = idVisor?.let { elementos[it] as? Visor }
                    if (v != null) {
                        // Trocou a página: a imagem do visualizador muda e os filhos entram ou saem.
                        indice.limites(v.id)?.let { saida += Alteracao(v.id, it, it) }
                        reindexarFilhos(v.id, saida)
                    }
                    PreviaWeb.hashDaChave(r.chave)?.let { h -> previaMudou(h, saida) }
                    ExibicaoLink.idDaChave(r.chave)?.let { id ->
                        // O cartão muda de desenho (só imagem, só dados...).
                        if (elementos[id] is Link) indice.limites(id)?.let { saida += Alteracao(id, it, it) }
                    }
                }
            }
        }
    }

    /** Chegou (ou mudou) a prévia do endereço de hash [h]: os cartões dele na tela mudam de desenho. */
    private fun previaMudou(h: String, saida: MutableList<Alteracao>) {
        for (el in listaLinks) {
            if (!el.destino.startsWith("web:")) continue
            val url = (Destino.ler(el.destino) as? Destino.Web)?.url ?: continue
            if (PreviaWeb.hash(url) != h) continue
            indice.limites(el.id)?.let { saida += Alteracao(el.id, it, it) }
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
        val pendTexto = pendentesTexto.remove(id)
        if (t is CaixaTexto && pendTexto != null && pendTexto.versao > t.versaoConteudo) {
            t.conteudo = pendTexto.conteudo
            t.versaoConteudo = pendTexto.versao
        }
        elementos[id] = t
        entrarNaCamada(id, camadaDe(id))
        if (t is Imagem) listaImagens += t
        if (t is Link) listaLinks += t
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
        if (t.props.apagado != r.props.apagado) {
            camadasMontadas.remove(camadaDe(t.id))
            listaCamadas = null
            versaoCamadas++
        }
        t.props = r.props
        t.versaoProps = r.versao
        reindexar(t, sempre = true)?.let { saida += it }
        if (t is Visor) reindexarFilhos(t.id, saida)
    }

    private fun aplicarAlteraTexto(r: Registro.AlteraTexto, saida: MutableList<Alteracao>) {
        val el = elementos[r.id]
        if (el == null) {
            val p = pendentesTexto[r.id]
            if (p == null || r.versao > p.versao) pendentesTexto[r.id] = r
            return
        }
        val t = el as? CaixaTexto ?: return
        if (r.versao <= t.versaoConteudo) return
        t.conteudo = r.conteudo
        t.versaoConteudo = r.versao
        // O desenho muda mesmo com a caixa do mesmo tamanho.
        reindexar(t, sempre = true)?.let { saida += it }
    }

    private fun aplicarNaPagina(r: Registro.NaPagina, saida: MutableList<Alteracao>) {
        val atual = donos[r.id]
        if (atual != null && r.versao <= atual.versao) return
        atual?.dono?.let { filhos[it.visor]?.remove(r.id) }
        donos[r.id] = r
        r.dono?.let { filhos.getOrPut(it.visor) { HashSet() } += r.id }
        elementos[r.id]?.let { el -> reindexar(el, sempre = false)?.let { saida += it } }
    }

    private fun aplicarNaCamada(r: Registro.NaCamada, saida: MutableList<Alteracao>) {
        val atual = naCamada[r.id]
        if (atual != null && r.versao <= atual.versao) return
        val antes = camadaDe(r.id)
        naCamada[r.id] = r
        if (antes != r.camada) {
            membros[antes]?.remove(r.id)
            camadasMontadas.remove(antes)
        }
        entrarNaCamada(r.id, r.camada)
        val el = elementos[r.id] ?: return
        // Muda a ordem de desenho (e talvez a visibilidade): redesenha mesmo com a caixa igual.
        reindexar(el, sempre = true)?.let { saida += if (antes != r.camada) it.copy(camadaAntes = antes) else it }
        if (el is Visor) reindexarFilhos(el.id, saida)
    }

    private fun entrarNaCamada(id: IdElemento, camada: String) {
        membros.getOrPut(camada) { HashSet() } += id
        camadasMontadas.remove(camada)
        listaCamadas = null
        versaoCamadas++
    }

    /**
     * Um Meta da [camada] mudou. Só ocultar e apagar mudam quem está na tela (e então cada
     * elemento dela é reindexado); ordem e opacidade só mudam a composição ([versaoAparencia]);
     * nome e trava não mudam o desenho.
     */
    private fun camadaMudou(camada: String, prop: String, saida: MutableList<Alteracao>) {
        camadasMontadas.remove(camada)
        listaCamadas = null
        versaoCamadas++
        when (prop) {
            Camadas.OCULTA, Camadas.APAGADA -> versaoAparencia++
            Camadas.ORDEM, Camadas.OPACIDADE -> { versaoAparencia++; return }
            else -> return
        }
        for (id in membros[camada].orEmpty()) {
            val el = elementos[id] ?: continue
            if (camadaDe(id) != camada) continue
            reindexar(el, sempre = true)?.let { saida += it }
            if (el is Visor) reindexarFilhos(el.id, saida)
        }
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
        indice.consultar(area).mapNotNull { elementos[it] }.sortedBy { chaveDesenho(it) }

    /**
     * O elemento retangular (imagem, link ou visualizador) na tela mais de cima no ponto (x, y) do
     * mundo, ou null; com [camada], só os dessa camada.
     */
    fun retangularEm(x: Float, y: Float, camada: String? = null): Retangular? =
        indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Retangular }
            .filter { (camada == null || camadaDe(it.id) == camada) && it.contem(x, y) && cortePermite(it, x, y) }
            .maxByOrNull { chaveDesenho(it) }

    /**
     * O link no ponto (x, y), se for ele o elemento retangular mais de cima ali (uma imagem posta
     * por cima tapa o link). Traços por cima não tapam: escrever sobre o cartão não o desliga.
     */
    fun linkEm(x: Float, y: Float): Link? = retangularEm(x, y) as? Link

    /**
     * A caixa de texto da camada [camada] no ponto (x, y) do mundo, a mais de cima ali (sem
     * contar o que estiver por cima dela), com [folga] em unidades do mundo em volta, ou null.
     */
    fun caixaTextoEm(x: Float, y: Float, camada: String?, folga: Float = 0f): CaixaTexto? =
        indice.consultar(Retangulo.centrado(x, y, folga)).mapNotNull { elementos[it] as? CaixaTexto }
            .filter { (camada == null || camadaDe(it.id) == camada) && cortePermite(it, x, y) && contemComFolga(it, x, y, folga) }
            .maxByOrNull { chaveDesenho(it) }

    private fun contemComFolga(el: Retangular, x: Float, y: Float, folga: Float): Boolean {
        val inv = el.props.transformacao.inversa() ?: return false
        val lx = inv.x(x, y)
        val ly = inv.y(x, y)
        // A folga é no mundo: passa para as unidades locais pela escala da transformação.
        val f = folga / el.props.transformacao.escalaMedia.coerceAtLeast(1e-4f)
        return lx >= -f && ly >= -f && lx <= el.largura + f && ly <= el.altura + f
    }

    /** O visualizador na tela mais de cima no ponto (x, y) do mundo (página ou faixa), ou null. */
    fun visorEm(x: Float, y: Float): Visor? =
        indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Visor }
            .filter { it.contem(x, y) }.maxByOrNull { chaveDesenho(it) }

    /**
     * A página aberta em que o ponto (x, y) do mundo cai, do visualizador mais de cima ali, ou
     * null: é a página dona do que for criado nesse ponto.
     */
    fun paginaEm(x: Float, y: Float): Dono? {
        val v = indice.consultar(Retangulo(x, y, x, y)).mapNotNull { elementos[it] as? Visor }
            .filter { it.naPagina(x, y, paginaAtual(it)) }.maxByOrNull { chaveDesenho(it) } ?: return null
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
