package br.caderno.modelo

/**
 * Um passo desfazível: as propriedades de um elemento antes e depois e, se [mudaDono], também a
 * página de visualizador a que ele pertence ([donoAntes] -> [donoDepois]).
 */
data class Passo(
    val id: IdElemento,
    val antes: Props,
    val depois: Props,
    val mudaDono: Boolean = false,
    val donoAntes: Dono? = null,
    val donoDepois: Dono? = null,
)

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
class Comando(val passos: List<Passo>)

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

    /** Chamado quando podeDesfazer/podeRefazer podem ter mudado. */
    var aoMudarHistorico: () -> Unit = {}

    val podeDesfazer get() = pilhaDesfazer.isNotEmpty()
    val podeRefazer get() = pilhaRefazer.isNotEmpty()

    /** Junta as edições até [fecharGrupo] num só passo de desfazer (ex.: uma passada da borracha). */
    fun abrirGrupo() {
        if (grupo == null) grupo = ArrayList()
    }

    fun fecharGrupo() {
        val g = grupo ?: return
        grupo = null
        if (g.isNotEmpty()) empilhar(Comando(g))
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
        executar(comDono(listOf(r to dono)))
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
        executar(listOf(r))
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
        executar(comDono(registros))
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
        executar(comDono(listOf(r to dono)))
        registrar(listOf(Passo(r.id, r.props.copy(apagado = true), r.props)))
        return r.id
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
     * Borracha parcial num ponto do mundo: os traços tocados viram pedaços.
     * Devolve quantos traços mudaram.
     */
    fun apagarParcial(x: Float, y: Float, raio: Float): Int {
        val ids = cena.indice.consultar(Retangulo.centrado(x, y, raio))
        var mudaram = 0
        for (id in ids.sorted()) {
            val t = cena.traco(id) ?: continue
            // O que é de uma página só se apaga onde se vê (dentro dela).
            if (!cena.cortePermite(t, x, y)) continue
            val pedacos = Borracha.cortar(t, x, y, raio) ?: continue
            val dono = cena.dono(id)
            mudaram++
            val passos = ArrayList<Passo>()
            val registros = ArrayList<Registro>()
            passos += Passo(id, t.props, t.props.copy(apagado = true))
            registros += Registro.Altera(id, cena.novaVersao(), t.props.copy(apagado = true))
            for (p in pedacos) {
                val r = criar(t.estilo, p, t.props.transformacao, t.z, t.props.cor)
                registros += r
                if (dono != null) registros += Registro.NaPagina(r.id, cena.novaVersao(), dono)
                passos += Passo(r.id, r.props.copy(apagado = true), r.props)
            }
            executar(registros)
            registrar(passos)
        }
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

    /** Troca a cor dos traços (imagens e links não têm cor); no marca-texto mantém a transparência que ele já tinha. */
    fun recolorir(ids: Collection<IdElemento>, cor: Int) {
        val passos = ids.mapNotNull { id ->
            val t = cena.traco(id)?.takeIf { it.visivel } ?: return@mapNotNull null
            val nova = corParaPincel(t.estilo.tipo, cor, t.props.cor)
            if (nova == t.props.cor) null else Passo(id, t.props, t.props.copy(cor = nova))
        }
        aplicarPassos(passos, depois = true)
        registrar(passos)
    }

    /** Copia os elementos, com [delta] aplicado às cópias (por cima de tudo). Devolve os ids novos (na mesma ordem). */
    fun duplicar(ids: Collection<IdElemento>, delta: Afim): List<IdElemento> {
        val pedidos = ids.toSet()
        val originais = comFilhosDosVisores(ids).mapNotNull { cena.elemento(it)?.takeIf { t -> t.visivel } }
            .sortedBy { it.chaveOrdem }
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
            val d = cena.dono(t.id) ?: return@forEachIndexed
            registros += Registro.NaPagina(id, cena.novaVersao(), d.copy(visor = novoVisor[d.visor] ?: d.visor))
        }
        executar(paginasAbertas + registros)
        registrar(novos.map { (_, id, p) -> Passo(id, p.copy(apagado = true), p) })
        // A seleção nova: o que foi pedido (com os filhos das páginas abertas, que aparecem junto).
        return novos.filterIndexed { i, (_, id, _) -> originais[i].id in pedidos || cena.elemento(id)?.let(cena::naTela) == true }
            .map { it.second }
    }

    fun definirMeta(chave: String, valor: String) {
        if (cena.meta(chave) == valor) return
        executar(listOf(Registro.Meta(chave, valor, cena.novaVersao())))
    }

    /** Desfaz a última ação. Devolve os elementos afetados (para a seleção), ou null se não havia. */
    fun desfazer(): List<IdElemento>? {
        fecharGrupo()
        val c = pilhaDesfazer.removeLastOrNull() ?: return null
        aplicarPassos(c.passos.asReversed(), depois = false)
        pilhaRefazer.addLast(c)
        aoMudarHistorico()
        return c.passos.map { it.id }
    }

    fun refazer(): List<IdElemento>? {
        fecharGrupo()
        val c = pilhaRefazer.removeLastOrNull() ?: return null
        aplicarPassos(c.passos, depois = true)
        pilhaDesfazer.addLast(c)
        aoMudarHistorico()
        return c.passos.map { it.id }
    }

    private fun criar(estilo: Estilo, entradas: Entradas, tr: Afim, z: Long?, cor: Int) = Registro.Cria(
        id = cena.novoId(),
        versao = cena.novaVersao(),
        z = z ?: cena.novoZ(),
        estilo = estilo,
        entradas = entradas,
        props = Props(transformacao = tr, cor = cor),
    )

    private fun aplicarPassos(passos: List<Passo>, depois: Boolean) {
        if (passos.isEmpty()) return
        val registros = ArrayList<Registro>(passos.size)
        for (p in passos) {
            registros += Registro.Altera(p.id, cena.novaVersao(), if (depois) p.depois else p.antes)
            if (p.mudaDono) registros += Registro.NaPagina(p.id, cena.novaVersao(), if (depois) p.donoDepois else p.donoAntes)
        }
        executar(registros)
    }

    /** Cada registro de criação seguido do registro da página dona dele, quando tem. */
    private fun comDono(criacoes: List<Pair<Registro, Dono?>>): List<Registro> {
        val saida = ArrayList<Registro>(criacoes.size * 2)
        for ((r, d) in criacoes) {
            saida += r
            if (d != null) saida += Registro.NaPagina(idDe(r), cena.novaVersao(), d)
        }
        return saida
    }

    private fun idDe(r: Registro) = when (r) {
        is Registro.Cria -> r.id
        is Registro.CriaImagem -> r.id
        is Registro.CriaLink -> r.id
        is Registro.CriaVisor -> r.id
        is Registro.Altera -> r.id
        is Registro.NaPagina -> r.id
        is Registro.Meta -> error("Meta não tem id")
    }

    private fun executar(registros: List<Registro>) {
        if (registros.isEmpty()) return
        val alteracoes = cena.aplicarTodos(registros)
        gravar(registros)
        if (alteracoes.isNotEmpty()) aoMudar(alteracoes)
    }

    private fun registrar(passos: List<Passo>) {
        if (passos.isEmpty()) return
        val g = grupo
        if (g != null) g += passos else empilhar(Comando(passos))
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
