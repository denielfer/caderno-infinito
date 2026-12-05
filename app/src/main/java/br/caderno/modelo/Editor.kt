package br.caderno.modelo

/** Um passo desfazível: as propriedades de um elemento antes e depois. */
data class Passo(val id: IdElemento, val antes: Props, val depois: Props)

/** Imagem a criar: [largura] x [altura] nas coordenadas locais, posta no mundo por [transformacao]. */
data class NovaImagem(val fonte: FonteImagem, val largura: Float, val altura: Float, val transformacao: Afim)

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

    fun adicionar(estilo: Estilo, entradas: Entradas, transformacao: Afim = Afim.IDENTIDADE, z: Long? = null): IdElemento {
        val r = criar(estilo, entradas, transformacao, z, estilo.cor)
        executar(listOf(r))
        registrar(listOf(Passo(r.id, r.props.copy(apagado = true), r.props)))
        return r.id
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
            )
        }
        executar(registros)
        registrar(registros.map { Passo(it.id, it.props.copy(apagado = true), it.props) })
        return registros.map { it.id }
    }

    /** Cria um link (cartão) para [destino] por cima de tudo, num passo de desfazer. */
    fun adicionarLink(destino: Destino, largura: Float, altura: Float, transformacao: Afim): IdElemento {
        val r = Registro.CriaLink(
            id = cena.novoId(), versao = cena.novaVersao(), z = cena.novoZ(),
            destino = destino.codificar(), largura = largura, altura = altura,
            props = Props(transformacao = transformacao, cor = 0),
        )
        executar(listOf(r))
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
            val pedacos = Borracha.cortar(t, x, y, raio) ?: continue
            mudaram++
            val passos = ArrayList<Passo>()
            val registros = ArrayList<Registro>()
            passos += Passo(id, t.props, t.props.copy(apagado = true))
            registros += Registro.Altera(id, cena.novaVersao(), t.props.copy(apagado = true))
            for (p in pedacos) {
                val r = criar(t.estilo, p, t.props.transformacao, t.z, t.props.cor)
                registros += r
                passos += Passo(r.id, r.props.copy(apagado = true), r.props)
            }
            executar(registros)
            registrar(passos)
        }
        return mudaram
    }

    /** Aplica [delta] por cima da transformação atual de cada elemento. */
    fun transformar(ids: Collection<IdElemento>, delta: Afim) {
        if (delta.identidade) return
        val passos = ids.mapNotNull { id ->
            val t = cena.elemento(id)?.takeIf { it.visivel } ?: return@mapNotNull null
            Passo(id, t.props, t.props.copy(transformacao = delta.apos(t.props.transformacao)))
        }
        aplicarPassos(passos, depois = true)
        registrar(passos)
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
        val originais = ids.mapNotNull { cena.elemento(it)?.takeIf { t -> t.visivel } }.sortedBy { it.chaveOrdem }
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
            }
        }
        executar(novos.map { it.first })
        registrar(novos.map { (_, id, p) -> Passo(id, p.copy(apagado = true), p) })
        return novos.map { it.second }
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
        executar(passos.map { Registro.Altera(it.id, cena.novaVersao(), if (depois) it.depois else it.antes) })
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
        /** Opacidade do marca-texto (0–255). */
        const val ALFA_MARCA_TEXTO = 0x66

        fun corParaPincel(tipo: TipoPincel, cor: Int, corAtual: Int? = null): Int {
            if (tipo != TipoPincel.MARCA_TEXTO) return cor or (0xFF shl 24)
            val alfa = corAtual?.let { (it ushr 24) and 0xFF } ?: ALFA_MARCA_TEXTO
            return (alfa shl 24) or (cor and 0xFFFFFF)
        }
    }
}
