package br.caderno.modelo

/**
 * Um passo desfazível: as propriedades de um elemento antes e depois e, se [mudaDono], também a
 * página de visualizador a que ele pertence ([donoAntes] -> [donoDepois]); se [mudaCamada], a
 * camada ([camadaAntes] -> [camadaDepois]).
 */
data class Passo(
    val id: IdElemento,
    val antes: Props,
    val depois: Props,
    val mudaDono: Boolean = false,
    val donoAntes: Dono? = null,
    val donoDepois: Dono? = null,
    val mudaCamada: Boolean = false,
    val camadaAntes: String = Camadas.BASE,
    val camadaDepois: String = Camadas.BASE,
)

/** Um valor do caderno (Meta) antes e depois, para desfazer (ex.: uma camada apagada). */
data class PassoMeta(val chave: String, val antes: String, val depois: String)

/** O conteúdo de uma caixa de texto antes e depois, para desfazer. */
data class PassoTexto(val id: IdElemento, val antes: ConteudoTexto, val depois: ConteudoTexto)

/**
 * Imagem a criar: [largura] x [altura] nas coordenadas locais, posta no mundo por [transformacao];
 * [dono]: a página de visualizador em que ela entra (null = solta no caderno).
 */
data class NovaImagem(
    val fonte: FonteImagem,
    val largura: Float,
    val altura: Float,
    val transformacao: Afim,
    val dono: Dono? = null,
)

/** Uma ação do usuário (um traço, uma passada de borracha, um arrasto da seleção). */
class Comando(val passos: List<Passo>, val metas: List<PassoMeta> = emptyList(), val textos: List<PassoTexto> = emptyList()) {
    val ids get() = passos.map { it.id } + textos.map { it.id }
}

/**
 * Toda edição passa por aqui: cria os registros, aplica na [Cena], manda gravar e guarda o
 * histórico de desfazer. Desfazer não apaga registros: grava novas propriedades (com versão
 * nova), então também funciona com edições vindas de outro aparelho.
 */
class Editor(
    val cena: Cena,
    private val gravar: (List<Registro>) -> Unit,
    private val aoMudar: (List<Alteracao>) -> Unit,
    private val limiteHistorico: Int = 500,
) {
    private val pilhaDesfazer = ArrayDeque<Comando>()
    private val pilhaRefazer = ArrayDeque<Comando>()
    private var grupo: MutableList<Passo>? = null
    private var grupoTextos: MutableList<PassoTexto>? = null

    /** Chamado quando podeDesfazer/podeRefazer podem ter mudado. */
    var aoMudarHistorico: () -> Unit = {}

    /** Chamado quando as camadas (ou quem está nelas) mudaram. */
    var aoMudarCamadas: () -> Unit = {}

    /** A camada em que entra o que for criado e a única que a borracha e o laço alcançam. */
    var camadaAtiva: String = Camadas.BASE

    val podeDesfazer get() = pilhaDesfazer.isNotEmpty()
    val podeRefazer get() = pilhaRefazer.isNotEmpty()

    /** Junta as edições até [fecharGrupo] num só passo de desfazer (ex.: uma passada da borracha). */
    fun abrirGrupo() {
        if (grupo == null) {
            grupo = ArrayList()
            grupoTextos = ArrayList()
        }
    }

    fun fecharGrupo() {
        val g = grupo ?: return
        val gt = grupoTextos ?: emptyList()
        grupo = null
        grupoTextos = null
        if (g.isNotEmpty() || gt.isNotEmpty()) empilhar(Comando(g, textos = gt))
    }

    /** Cria um traço; com [dono], ele pertence àquela página de visualizador. */
    fun adicionar(
        estilo: Estilo,
        entradas: Entradas,
        transformacao: Afim = Afim.IDENTIDADE,
        z: Long? = null,
        dono: Dono? = null,
    ): IdElemento {
        val r = criar(estilo, entradas, transformacao, z, estilo.cor)
        executar(comDono(listOf(r to dono), camadaAtiva))
        registrar(listOf(Passo(r.id, r.props.copy(apagado = true), r.props)))
        return r.id
    }

    /**
     * Cria um visualizador de PDF por cima de tudo, num passo de desfazer: quadro de
     * [largura] x [altura] (faixa de navegação à parte), posto no mundo por [transformacao].
     */
    fun adicionarVisor(anexo: String, paginasPt: List<Pair<Float, Float>>, largura: Float, altura: Float, transformacao: Afim): IdElemento {
        val r = Registro.CriaVisor(
            id = cena.novoId(), versao = cena.novaVersao(), z = cena.novoZ(),
            anexo = anexo, paginasPt = paginasPt, largura = largura, altura = altura,
            props = Props(transformacao = transformacao, cor = 0),
        )
        executar(comDono(listOf(r to null), camadaAtiva))
        registrar(listOf(Passo(r.id, r.props.copy(apagado = true), r.props)))
        return r.id
    }

    /** Abre a página [pagina] do visualizador (não entra no desfazer: é navegação, como o zoom). */
    fun mudarPagina(visor: IdElemento, pagina: Int) {
        val v = cena.visor(visor) ?: return
        val p = pagina.coerceIn(0, maxOf(0, v.numPaginas - 1))
        if (p == cena.paginaAtual(v)) return
        executar(listOf(Registro.Meta(Visor.chavePagina(visor), p.toString(), cena.novaVersao())))
    }

    /**
     * Cria imagens (ou páginas de PDF) num só passo de desfazer, por cima de tudo, na ordem dada.
     * Cada uma: fonte, tamanho local e posição no mundo. Devolve os ids na mesma ordem.
     */
    fun adicionarImagens(novas: List<NovaImagem>): List<IdElemento> {
        val registros = novas.map { n ->
            Registro.CriaImagem(
                id = cena.novoId(), versao = cena.novaVersao(), z = cena.novoZ(),
                fonte = n.fonte, largura = n.largura, altura = n.altura,
                props = Props(transformacao = n.transformacao, cor = 0),
            ) to n.dono
        }
        executar(comDono(registros, camadaAtiva))
        val criados = registros.map { it.first }
        registrar(criados.map { Passo(it.id, it.props.copy(apagado = true), it.props) })
        return criados.map { it.id }
    }

    /** Cria um link (cartão) para [destino] por cima de tudo, num passo de desfazer. */
    fun adicionarLink(destino: Destino, largura: Float, altura: Float, transformacao: Afim, dono: Dono? = null): IdElemento {
        val r = Registro.CriaLink(
            id = cena.novoId(), versao = cena.novaVersao(), z = cena.novoZ(),
            destino = destino.codificar(), largura = largura, altura = altura,
            props = Props(transformacao = transformacao, cor = 0),
        )
        executar(comDono(listOf(r to dono), camadaAtiva))
        registrar(listOf(Passo(r.id, r.props.copy(apagado = true), r.props)))
        return r.id
    }

    /**
     * Cria uma caixa de texto por cima de tudo, num passo de desfazer: [conteudo] (já medido),
     * posta no mundo por [transformacao], com o texto na cor [cor].
     */
    fun adicionarTexto(conteudo: ConteudoTexto, transformacao: Afim, cor: Int, dono: Dono? = null): IdElemento {
        val r = Registro.CriaTexto(
            id = cena.novoId(), versao = cena.novaVersao(), z = cena.novoZ(),
            conteudo = conteudo.normalizado(),
            props = Props(transformacao = transformacao, cor = cor or (0xFF shl 24)),
        )
        executar(comDono(listOf(r to dono), camadaAtiva))
        registrar(listOf(Passo(r.id, r.props.copy(apagado = true), r.props)))
        return r.id
    }

    /**
     * Troca o conteúdo da caixa de texto [id] (e, com [props], também a posição ou a cor) num
     * passo de desfazer. Não faz nada se nada mudou.
     */
    fun editarTexto(id: IdElemento, conteudo: ConteudoTexto, props: Props? = null) {
        val t = cena.caixaTexto(id)?.takeIf { it.visivel } ?: return
        val novo = conteudo.normalizado()
        val textos = if (novo != t.conteudo) listOf(PassoTexto(id, t.conteudo, novo)) else emptyList()
        val passos = if (props != null && props != t.props) listOf(Passo(id, t.props, props)) else emptyList()
        if (textos.isEmpty() && passos.isEmpty()) return
        aplicarPassos(passos, depois = true, textos = textos)
        registrar(passos, textos)
    }

    fun apagar(ids: Collection<IdElemento>) {
        val passos = ids.mapNotNull { id ->
            val t = cena.elemento(id)?.takeIf { it.visivel } ?: return@mapNotNull null
            Passo(id, t.props, t.props.copy(apagado = true))
        }
        aplicarPassos(passos, depois = true)
        registrar(passos)
    }

    /** Apaga todos os elementos visíveis (traços, imagens e links) num só passo de desfazer. Devolve quantos apagou. */
    fun limparTudo(): Int {
        val ids = cena.todos.filter { it.visivel }.map { it.id }
        if (ids.isEmpty()) return 0
        apagar(ids)
        return ids.size
    }

    /**
     * Borracha parcial num ponto do mundo: os traços tocados viram pedaços (na mesma camada), e
     * caixas de texto tocadas são cortadas por [cortarTexto] (ou apagadas inteiras, se null).
     * Com [camada], só os elementos dela. Devolve quantos elementos mudaram.
     */
    fun apagarParcial(
        x: Float,
        y: Float,
        raio: Float,
        camada: String? = null,
        cortarTexto: ((CaixaTexto, Float, Float, Float) -> ConteudoTexto?)? = null,
    ): Int {
        val ids = cena.indice.consultar(Retangulo.centrado(x, y, raio))
        var mudaram = 0
        // Tudo o que este ponto cortou vai num só lote (uma aplicação, uma gravação).
        val passos = ArrayList<Passo>()
        val textos = ArrayList<PassoTexto>()
        val registros = ArrayList<Registro>()
        for (id in ids.sorted()) {
            val el = cena.elemento(id)?.takeIf { it.visivel } ?: continue
            if (camada != null && cena.camadaDe(id) != camada) continue
            // O que é de uma página só se apaga onde se vê (dentro dela).
            if (!cena.cortePermite(el, x, y)) continue
            when (el) {
                is Traco -> {
                    val pedacos = Borracha.cortar(el, x, y, raio) ?: continue
                    val dono = cena.dono(id)
                    val camadaDoTraco = cena.camadaDe(id)
                    mudaram++
                    passos += Passo(id, el.props, el.props.copy(apagado = true))
                    registros += Registro.Altera(id, cena.novaVersao(), el.props.copy(apagado = true))
                    for (p in pedacos) {
                        val r = criar(el.estilo, p, el.props.transformacao, el.z, el.props.cor)
                        registros += r
                        if (dono != null) registros += Registro.NaPagina(r.id, cena.novaVersao(), dono)
                        if (camadaDoTraco != Camadas.BASE) registros += Registro.NaCamada(r.id, cena.novaVersao(), camadaDoTraco)
                        passos += Passo(r.id, r.props.copy(apagado = true), r.props)
                    }
                }
                is CaixaTexto -> {
                    if (!Borracha.toca(el, x, y, raio)) continue
                    if (cortarTexto == null) {
                        mudaram++
                        passos += Passo(id, el.props, el.props.copy(apagado = true))
                        registros += Registro.Altera(id, cena.novaVersao(), el.props.copy(apagado = true))
                    } else {
                        val novo = cortarTexto(el, x, y, raio)?.normalizado() ?: continue
                        if (novo == el.conteudo) continue
                        mudaram++
                        if (novo.vazio) {
                            passos += Passo(id, el.props, el.props.copy(apagado = true))
                            registros += Registro.Altera(id, cena.novaVersao(), el.props.copy(apagado = true))
                        } else {
                            textos += PassoTexto(id, el.conteudo, novo)
                            registros += Registro.AlteraTexto(id, cena.novaVersao(), novo)
                        }
                    }
                }
                else -> continue
            }
        }
        executar(registros)
        registrar(passos, textos)
        return mudaram
    }

    /**
     * Aplica [delta] por cima da transformação atual de cada elemento. Um visualizador leva junto
     * tudo o que é das páginas dele (também das páginas fechadas). O resto passa a pertencer à
     * página em que o seu [pontoDeReferencia] cair depois de mover (ou a nenhuma, fora delas).
     */
    fun transformar(ids: Collection<IdElemento>, delta: Afim) {
        if (delta.identidade) return
        val movidos = comFilhosDosVisores(ids)
        val visoresMovidos = movidos.filter { cena.elemento(it) is Visor }.toSet()
        val passos = movidos.mapNotNull { id ->
            val t = cena.elemento(id)?.takeIf { it.visivel } ?: return@mapNotNull null
            val depois = t.props.copy(transformacao = delta.apos(t.props.transformacao))
            val donoAntes = cena.dono(id)
            if (t is Visor || donoAntes?.visor in visoresMovidos) return@mapNotNull Passo(id, t.props, depois)
            val ref = pontoDeReferencia(t, depois.transformacao)
            val donoDepois = cena.paginaEm(ref[0], ref[1])
            if (donoDepois == donoAntes) Passo(id, t.props, depois)
            else Passo(id, t.props, depois, mudaDono = true, donoAntes = donoAntes, donoDepois = donoDepois)
        }
        aplicarPassos(passos, depois = true)
        registrar(passos)
    }

    /** [ids] mais o que é das páginas (todas) dos visualizadores entre eles, sem repetir. */
    fun comFilhosDosVisores(ids: Collection<IdElemento>): List<IdElemento> {
        val saida = LinkedHashSet(ids)
        for (id in ids) if (cena.elemento(id) is Visor) for (f in cena.filhosDe(id)) if (f.visivel) saida += f.id
        return saida.toList()
    }

    /**
     * Troca a cor dos traços e das caixas de texto (imagens e links não têm cor); no marca-texto
     * mantém a transparência que ele já tinha. Numa caixa de texto, o texto inteiro fica na cor
     * nova (os trechos com cor própria perdem a cor).
     */
    fun recolorir(ids: Collection<IdElemento>, cor: Int) {
        val passos = ArrayList<Passo>()
        val textos = ArrayList<PassoTexto>()
        for (id in ids) {
            val el = cena.elemento(id)?.takeIf { it.visivel } ?: continue
            when (el) {
                is Traco -> {
                    val nova = corParaPincel(el.estilo.tipo, cor, el.props.cor)
                    if (nova != el.props.cor) passos += Passo(id, el.props, el.props.copy(cor = nova))
                }
                is CaixaTexto -> {
                    val nova = cor or (0xFF shl 24)
                    if (nova != el.props.cor) passos += Passo(id, el.props, el.props.copy(cor = nova))
                    val semCor = el.conteudo.semCor()
                    if (semCor != el.conteudo) textos += PassoTexto(id, el.conteudo, semCor)
                }
                else -> Unit
            }
        }
        if (textos.isEmpty()) {
            aplicarPassos(passos, depois = true)
            registrar(passos)
            return
        }
        fecharGrupo()
        aplicarPassos(passos, depois = true, textos = textos)
        empilhar(Comando(passos, textos = textos))
    }

    /** Copia os elementos, com [delta] aplicado às cópias (por cima de tudo). Devolve os ids novos (na mesma ordem). */
    fun duplicar(ids: Collection<IdElemento>, delta: Afim): List<IdElemento> {
        val pedidos = ids.toSet()
        val originais = comFilhosDosVisores(ids).mapNotNull { cena.elemento(it)?.takeIf { t -> t.visivel } }
            .sortedBy { cena.chaveDesenho(it) }
        // Visualizadores primeiro (os filhos precisam do id novo do visualizador).
        val novoVisor = HashMap<IdElemento, IdElemento>()
        for (t in originais) if (t is Visor) novoVisor[t.id] = cena.novoId()
        val novos = originais.map { t ->
            val tr = delta.apos(t.props.transformacao)
            when (t) {
                is Traco -> criar(t.estilo, t.entradas, tr, null, t.props.cor).let { Triple(it, it.id, it.props) }
                is Imagem -> Registro.CriaImagem(
                    cena.novoId(), cena.novaVersao(), cena.novoZ(), t.fonte, t.largura, t.altura,
                    t.props.copy(transformacao = tr),
                ).let { Triple(it, it.id, it.props) }
                is Link -> Registro.CriaLink(
                    cena.novoId(), cena.novaVersao(), cena.novoZ(), t.destino, t.largura, t.altura,
                    t.props.copy(transformacao = tr),
                ).let { Triple(it, it.id, it.props) }
                is Visor -> Registro.CriaVisor(
                    novoVisor.getValue(t.id), cena.novaVersao(), cena.novoZ(), t.anexo, t.paginasPt,
                    t.largura, t.alturaQuadro, t.props.copy(transformacao = tr),
                ).let { Triple(it, it.id, it.props) }
                is CaixaTexto -> Registro.CriaTexto(
                    cena.novoId(), cena.novaVersao(), cena.novoZ(), t.conteudo, t.props.copy(transformacao = tr),
                ).let { Triple(it, it.id, it.props) }
            }
        }
        val registros = ArrayList<Registro>()
        val paginasAbertas = ArrayList<Registro>()
        novos.forEachIndexed { i, (r, id, _) ->
            registros += r
            val t = originais[i]
            if (t is Visor) {
                val p = cena.paginaAtual(t)
                if (p != 0) paginasAbertas += Registro.Meta(Visor.chavePagina(id), p.toString(), cena.novaVersao())
            }
            if (t is Link) {
                // A cópia mostra o destino do mesmo jeito.
                cena.meta(ExibicaoLink.chave(t.id))?.takeIf { it.isNotEmpty() }?.let {
                    paginasAbertas += Registro.Meta(ExibicaoLink.chave(id), it, cena.novaVersao())
                }
            }
            val camada = cena.camadaDe(t.id)
            if (camada != Camadas.BASE) registros += Registro.NaCamada(id, cena.novaVersao(), camada)
            val d = cena.dono(t.id) ?: return@forEachIndexed
            registros += Registro.NaPagina(id, cena.novaVersao(), d.copy(visor = novoVisor[d.visor] ?: d.visor))
        }
        executar(paginasAbertas + registros)
        registrar(novos.map { (_, id, p) -> Passo(id, p.copy(apagado = true), p) })
        // A seleção nova: o que foi pedido (com os filhos das páginas abertas, que aparecem junto).
        return novos.filterIndexed { i, (_, id, _) -> originais[i].id in pedidos || cena.elemento(id)?.let(cena::naTela) == true }
            .map { it.second }
    }

    /**
     * Troca como os cartões de link em [ids] mostram o destino ([modo] null: volta ao padrão dos
     * Ajustes), num passo de desfazer. O que não é link fica de fora.
     */
    fun definirExibicao(ids: Collection<IdElemento>, modo: ExibicaoLink?) {
        val novo = modo?.codigo.orEmpty()
        val metas = ids.filter { cena.elemento(it) is Link }
            .map { id -> ExibicaoLink.chave(id).let { k -> PassoMeta(k, cena.meta(k).orEmpty(), novo) } }
            .filter { it.antes != it.depois }
        if (metas.isEmpty()) return
        fecharGrupo()
        aplicarPassos(emptyList(), depois = true, metas = metas)
        empilhar(Comando(emptyList(), metas))
    }

    fun definirMeta(chave: String, valor: String) {
        if (cena.meta(chave) == valor) return
        executar(listOf(Registro.Meta(chave, valor, cena.novaVersao())))
    }

    /** Desfaz a última ação. Devolve os elementos afetados (para a seleção), ou null se não havia. */
    fun desfazer(): List<IdElemento>? {
        fecharGrupo()
        val c = pilhaDesfazer.removeLastOrNull() ?: return null
        aplicarPassos(c.passos.asReversed(), depois = false, metas = c.metas.asReversed(), textos = c.textos.asReversed())
        pilhaRefazer.addLast(c)
        aoMudarHistorico()
        return c.ids
    }

    fun refazer(): List<IdElemento>? {
        fecharGrupo()
        val c = pilhaRefazer.removeLastOrNull() ?: return null
        aplicarPassos(c.passos, depois = true, metas = c.metas, textos = c.textos)
        pilhaDesfazer.addLast(c)
        aoMudarHistorico()
        return c.ids
    }

    private fun criar(estilo: Estilo, entradas: Entradas, tr: Afim, z: Long?, cor: Int) = Registro.Cria(
        id = cena.novoId(),
        versao = cena.novaVersao(),
        z = z ?: cena.novoZ(),
        estilo = estilo,
        entradas = entradas,
        props = Props(transformacao = tr, cor = cor),
    )

    private fun aplicarPassos(
        passos: List<Passo>,
        depois: Boolean,
        metas: List<PassoMeta> = emptyList(),
        textos: List<PassoTexto> = emptyList(),
    ) {
        if (passos.isEmpty() && metas.isEmpty() && textos.isEmpty()) return
        val registros = ArrayList<Registro>(passos.size + metas.size + textos.size)
        for (t in textos) registros += Registro.AlteraTexto(t.id, cena.novaVersao(), if (depois) t.depois else t.antes)
        // Ao refazer, a camada volta a existir antes do que é dela; ao desfazer, some depois.
        if (depois) for (m in metas) registros += Registro.Meta(m.chave, m.depois, cena.novaVersao())
        for (p in passos) {
            registros += Registro.Altera(p.id, cena.novaVersao(), if (depois) p.depois else p.antes)
            if (p.mudaDono) registros += Registro.NaPagina(p.id, cena.novaVersao(), if (depois) p.donoDepois else p.donoAntes)
            if (p.mudaCamada) registros += Registro.NaCamada(p.id, cena.novaVersao(), if (depois) p.camadaDepois else p.camadaAntes)
        }
        if (!depois) for (m in metas) registros += Registro.Meta(m.chave, m.antes, cena.novaVersao())
        executar(registros)
    }

    /**
     * Cada registro de criação seguido do registro da página dona dele, quando tem, e do da
     * [camada] (a base não precisa de registro).
     */
    private fun comDono(criacoes: List<Pair<Registro, Dono?>>, camada: String): List<Registro> {
        val saida = ArrayList<Registro>(criacoes.size * 3)
        for ((r, d) in criacoes) {
            saida += r
            if (d != null) saida += Registro.NaPagina(idDe(r), cena.novaVersao(), d)
            if (camada != Camadas.BASE) saida += Registro.NaCamada(idDe(r), cena.novaVersao(), camada)
        }
        return saida
    }

    private fun idDe(r: Registro) = when (r) {
        is Registro.Cria -> r.id
        is Registro.CriaImagem -> r.id
        is Registro.CriaLink -> r.id
        is Registro.CriaVisor -> r.id
        is Registro.CriaTexto -> r.id
        is Registro.AlteraTexto -> r.id
        is Registro.Altera -> r.id
        is Registro.NaPagina -> r.id
        is Registro.NaCamada -> r.id
        is Registro.Meta -> error("Meta não tem id")
    }

    private fun executar(registros: List<Registro>) {
        if (registros.isEmpty()) return
        val versaoCamadas = cena.versaoCamadas
        val alteracoes = cena.aplicarTodos(registros)
        gravar(registros)
        if (alteracoes.isNotEmpty()) aoMudar(alteracoes)
        if (cena.versaoCamadas != versaoCamadas) aoMudarCamadas()
    }

    private fun registrar(passos: List<Passo>, textos: List<PassoTexto> = emptyList()) {
        if (passos.isEmpty() && textos.isEmpty()) return
        val g = grupo
        if (g != null) {
            g += passos
            grupoTextos?.addAll(textos)
        } else {
            empilhar(Comando(passos, textos = textos))
        }
    }

    // ------------------------------------------------------------------ camadas

    /**
     * Cria uma camada logo acima de [acimaDe] (ou no topo), num passo de desfazer, e a deixa
     * ativa. Devolve o id dela.
     */
    fun criarCamada(nome: String? = null, acimaDe: String? = camadaAtiva): String {
        fecharGrupo()
        val lista = cena.camadas
        val i = lista.indexOfFirst { it.id == acimaDe }.takeIf { it >= 0 } ?: (lista.size - 1)
        val ordem = Camadas.ordemEntre(lista.getOrNull(i)?.ordem, lista.getOrNull(i + 1)?.ordem)
        val id = cena.novoId().toString()
        val nomeFinal = nome?.trim()?.takeIf { it.isNotEmpty() } ?: Camadas.nomeNovo(lista.map { it.nome })
        executar(listOf(
            Registro.Meta(Camadas.chave(id, Camadas.NOME), nomeFinal, cena.novaVersao()),
            Registro.Meta(Camadas.chave(id, Camadas.ORDEM), ordem.toString(), cena.novaVersao()),
        ))
        // Desfazer a criação = apagar a camada (vazia).
        empilhar(Comando(emptyList(), listOf(PassoMeta(Camadas.chave(id, Camadas.APAGADA), "1", "0"))))
        camadaAtiva = id
        if (precisaRenumerar()) renumerar()
        return id
    }

    /**
     * Apaga a camada [id] e tudo o que é dela, num passo de desfazer (o desfazer traz tudo de
     * volta). Não apaga a última camada. Devolve quantos elementos foram apagados, ou -1 se não apagou.
     */
    fun apagarCamada(id: String): Int {
        if (cena.camada(id) == null || cena.camadas.size <= 1) return -1
        fecharGrupo()
        val passos = cena.elementosDaCamada(id).map { Passo(it.id, it.props, it.props.copy(apagado = true)) }
        val metas = listOf(PassoMeta(Camadas.chave(id, Camadas.APAGADA), "0", "1"))
        aplicarPassos(passos, depois = true, metas = metas)
        empilhar(Comando(passos, metas))
        if (camadaAtiva == id) camadaAtiva = cena.camadaValida(null)
        return passos.size
    }

    /** Quantos elementos (não apagados) a camada [id] tem. */
    fun quantosNaCamada(id: String) = cena.elementosDaCamada(id).size

    /** Leva os elementos [ids] para a camada [camada], num passo de desfazer. */
    fun moverParaCamada(ids: Collection<IdElemento>, camada: String) {
        if (cena.camada(camada) == null) return
        val passos = ids.mapNotNull { id ->
            val t = cena.elemento(id)?.takeIf { it.visivel } ?: return@mapNotNull null
            val antes = cena.camadaDe(id)
            if (antes == camada) null
            else Passo(id, t.props, t.props, mudaCamada = true, camadaAntes = antes, camadaDepois = camada)
        }
        aplicarPassos(passos, depois = true)
        registrar(passos)
    }

    fun renomearCamada(id: String, nome: String) {
        val n = nome.trim()
        if (n.isEmpty()) return
        definirMeta(Camadas.chave(id, Camadas.NOME), n)
    }

    fun definirOculta(id: String, oculta: Boolean) = definirMeta(Camadas.chave(id, Camadas.OCULTA), if (oculta) "1" else "0")

    fun definirTravada(id: String, travada: Boolean) = definirMeta(Camadas.chave(id, Camadas.TRAVADA), if (travada) "1" else "0")

    fun definirOpacidade(id: String, opacidade: Float) =
        definirMeta(Camadas.chave(id, Camadas.OPACIDADE), ((opacidade.coerceIn(0f, 1f) * 100f).toInt() / 100f).toString())

    /** Põe a camada [id] na posição [posicao] da lista de baixo para cima (0 = embaixo de todas). */
    fun reordenarCamada(id: String, posicao: Int) {
        val outras = cena.camadas.filter { it.id != id }
        if (outras.size == cena.camadas.size) return
        val p = posicao.coerceIn(0, outras.size)
        val ordem = Camadas.ordemEntre(outras.getOrNull(p - 1)?.ordem, outras.getOrNull(p)?.ordem)
        definirMeta(Camadas.chave(id, Camadas.ORDEM), ordem.toString())
        if (precisaRenumerar()) renumerar()
    }

    /** Duas camadas vizinhas com ordens quase iguais (muitas inserções no mesmo lugar). */
    private fun precisaRenumerar(): Boolean =
        cena.camadas.zipWithNext().any { (a, b) -> b.ordem - a.ordem < 1e-6 }

    private fun renumerar() {
        val registros = cena.camadas.mapIndexed { i, c ->
            Registro.Meta(Camadas.chave(c.id, Camadas.ORDEM), i.toDouble().toString(), cena.novaVersao())
        }
        executar(registros)
    }

    private fun empilhar(c: Comando) {
        pilhaDesfazer.addLast(c)
        while (pilhaDesfazer.size > limiteHistorico) pilhaDesfazer.removeFirst()
        pilhaRefazer.clear()
        aoMudarHistorico()
    }

    companion object {
        /**
         * O ponto que decide a página dona de um elemento posto com a transformação [tr]: num
         * traço, onde ele começa; numa imagem ou link, o centro.
         */
        fun pontoDeReferencia(el: Elemento, tr: Afim = el.props.transformacao): FloatArray = when (el) {
            is Traco -> if (el.entradas.tamanho == 0) floatArrayOf(tr.x(0f, 0f), tr.y(0f, 0f))
                else floatArrayOf(tr.x(el.entradas.xs[0], el.entradas.ys[0]), tr.y(el.entradas.xs[0], el.entradas.ys[0]))
            is Retangular -> floatArrayOf(tr.x(el.largura / 2f, el.altura / 2f), tr.y(el.largura / 2f, el.altura / 2f))
        }

        /** Opacidade do marca-texto (0–255). */
        const val ALFA_MARCA_TEXTO = 0x66

        fun corParaPincel(tipo: TipoPincel, cor: Int, corAtual: Int? = null): Int {
            if (tipo != TipoPincel.MARCA_TEXTO) return cor or (0xFF shl 24)
            val alfa = corAtual?.let { (it ushr 24) and 0xFF } ?: ALFA_MARCA_TEXTO
            return (alfa shl 24) or (cor and 0xFFFFFF)
        }
    }
}
