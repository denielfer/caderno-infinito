package br.caderno.ui

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.caderno.Sensibilidade
import br.caderno.modelo.ExibicaoLink
import br.caderno.modelo.IdElemento
import br.caderno.modelo.TipoPincel
import br.caderno.tela.AtalhoBotao
import br.caderno.tela.AtalhosCaneta
import br.caderno.tela.BotoesCaneta

enum class Ferramenta { CANETA, BORRACHA, LACO, TEXTO }

enum class ModoBorracha(val rotulo: String) { INTEIRO("Traço inteiro"), PARCIAL("Parcial") }

enum class LayoutBarra(val rotulo: String) {
    TOPO("Barra no topo"),
    FLUTUANTE("Barra flutuante"),
    LATERAL_ESQUERDA("Coluna à esquerda"),
    LATERAL_DIREITA("Coluna à direita"),
}

/** Fundo do caderno; [codigo] é o valor gravado no caderno (registro Meta "fundo"). */
enum class Fundo(val codigo: String, val rotulo: String) {
    PONTOS("pontos", "Pontos"),
    LINHAS("linhas", "Linhas"),
    QUADRICULADO("quadriculado", "Quadriculado"),
    LISO("liso", "Liso");

    companion object {
        fun doCodigo(c: String?) = entries.firstOrNull { it.codigo == c } ?: LISO
    }
}

enum class EstiloVisual(val rotulo: String, val subtitulo: String) {
    ESTUDIO("Estúdio", "Minimalista e suave, inspirado em papelaria moderna"),
    MATERIAL_YOU("Material You", "Expressivo, cores dinâmicas e superfícies tonais"),
    TECNICO("Técnico", "Compacto, bordas precisas e alto contraste"),
}

enum class ModoTema(val rotulo: String) {
    SISTEMA("Sistema"),
    CLARO("Claro"),
    ESCURO("Escuro"),
}

/** Cor base do papel do caderno; [codigo] é o valor gravado no caderno (registro Meta "papel"). */
enum class PapelFundo(
    val codigo: String,
    val rotulo: String,
    val corPapel: Int,
    val corPonto: Int,
    val corLinha: Int,
    val escuro: Boolean,
) {
    BRANCO("branco", "Branco", 0xFFFFFFFF.toInt(), 0xFFCBD2D9.toInt(), 0xFFE3E8EF.toInt(), false),
    CREME("creme", "Creme", 0xFFFAF6EE.toInt(), 0xFFD0C5B4.toInt(), 0xFFE7DFCF.toInt(), false),
    CINZA("cinza", "Cinza suave", 0xFFF3F4F6.toInt(), 0xFFC4CBD3.toInt(), 0xFFDCE1E7.toInt(), false),
    GRAFITE("grafite", "Grafite", 0xFF1A1C20.toInt(), 0xFF3E4552.toInt(), 0xFF2B303A.toInt(), true);

    companion object {
        fun doCodigo(c: String?): PapelFundo = entries.firstOrNull { it.codigo == c } ?: BRANCO
    }
}

data class PdfPendente(val uri: android.net.Uri, val titulo: String?)

/** Pedido para escolher a página de um visualizador de PDF ([atual] e [total] a partir de 0 / contagem). */
data class EscolhaPagina(val visor: br.caderno.modelo.IdElemento, val atual: Int, val total: Int)

/** O que a barra pede ao canvas. */
interface AcoesCanvas {
    /** Abre a gaveta com a árvore de pastas e cadernos. */
    fun abrirArvore()
    fun desfazer()
    fun refazer()
    fun centralizar()
    fun definirFundo(fundo: Fundo)
    fun definirPapel(papel: PapelFundo)

    /** Elementos visíveis (traços e imagens) no caderno aberto (para a confirmação de limpar). */
    fun quantidadeTracos(): Int

    /** Inserir: imagem do seletor de arquivos, foto da câmera, PDF, ou a imagem copiada. */
    fun inserirImagem()
    fun tirarFoto()
    fun inserirPdf()
    fun colar()
    fun inserirLink()

    /** Apaga todos os traços do caderno aberto; o Desfazer traz de volta. */
    fun limparCaderno()

    /** Abre o anel de cores em volta de (x, y), em pixels da janela (o centro do botão Cor). */
    fun abrirAnelDeCores(x: Float, y: Float)

    /** Modo diagnóstico: enche o caderno de traços sintéticos para testar a fluidez. */
    fun gerarTracosDeTeste(quantidade: Int)
}

/**
 * Estado das ferramentas e ajustes, compartilhado entre a barra (Compose) e o canvas (View).
 * Tudo é estado do Compose (a barra recompõe sozinha) e os ajustes persistem nas preferências.
 * Só deve ser alterado na thread principal.
 */
class EstadoApp(private val prefs: SharedPreferences) {
    // --- Ferramenta atual ---
    var ferramenta by mutableStateOf(Ferramenta.CANETA)

    var pincel by mutableStateOf(TipoPincel.doCodigo(prefs.getInt("pincel", TipoPincel.CANETA.codigo)))
        private set

    /** Cor atual, sempre opaca; o marca-texto aplica a transparência ao criar o traço. */
    var cor by mutableStateOf(prefs.getInt("cor", 0xFF000000.toInt()))
        private set

    var sensibilidade by mutableStateOf(
        Sensibilidade.entries.firstOrNull { it.name == prefs.getString("sensibilidade", null) } ?: Sensibilidade.MEDIA,
    )
        private set

    /** Três atalhos de espessura (dp) por pincel, ajustáveis pelo deslizador. */
    var tamanhos by mutableStateOf(TipoPincel.entries.associateWith { lerTamanhos(it) })
        private set

    /** Qual dos três atalhos está escolhido, por pincel. */
    var indiceTamanho by mutableStateOf(TipoPincel.entries.associateWith { prefs.getInt("tam_idx_${it.name}", 1).coerceIn(0, 2) })
        private set

    var modoBorracha by mutableStateOf(
        ModoBorracha.entries.firstOrNull { it.name == prefs.getString("modo_borracha", null) } ?: ModoBorracha.PARCIAL,
    )
        private set

    /** Diâmetro da borracha em dp (na tela, não muda com o zoom). Com [borrachaPelaPressao], é o máximo. */
    var tamanhoBorracha by mutableStateOf(prefs.getFloat("tam_borracha", 24f))
        private set

    /** Tamanho da letra das caixas de texto novas (dp na tela; a escala da caixa acompanha o zoom ao criar). */
    var tamanhoTexto by mutableStateOf(prefs.getFloat("tam_texto", br.caderno.modelo.ConteudoTexto.TAMANHO_PADRAO))
        private set

    fun definirTamanhoTexto(v: Float) {
        tamanhoTexto = v
        prefs.edit().putFloat("tam_texto", v).apply()
    }

    /**
     * Caixa de texto em edição: o que está ligado no cursor e onde fica a caixa na janela (para a
     * barra de formatação), ou null sem edição.
     */
    var edicaoTexto by mutableStateOf<EstadoEdicaoTexto?>(null)

    /** O tamanho da borracha cresce com a pressão da caneta (ver Borracha.diametroPelaPressao). */
    var borrachaPelaPressao by mutableStateOf(prefs.getBoolean("borracha_pressao", false))
        private set

    /** As 8 cores rápidas do anel. */
    var coresAnel by mutableStateOf(lerCoresAnel())
        private set

    // --- Ajustes ---
    var layoutBarra by mutableStateOf(
        LayoutBarra.entries.firstOrNull { it.name == prefs.getString("layout_barra", null) } ?: LayoutBarra.TOPO,
    )
        private set

    /** Posição da barra flutuante, em fração da área livre (0..1). */
    var posicaoFlutuante by mutableStateOf(prefs.getFloat("flut_x", 0.5f) to prefs.getFloat("flut_y", 0.02f))
        private set

    /** O que cada botão da caneta faz ao clicar e ao segurar (Ajustes > Caneta). */
    var atalhosCaneta by mutableStateOf(AtalhosCaneta.ler { prefs.getString(it, null) })
        private set

    var diagnostico by mutableStateOf(prefs.getBoolean("diagnostico", false))
        private set

    /** Cópia no PC (fase 5), preenchidos pela tela ao abrir; null = a seção não aparece. */
    var sinc: br.caderno.sinc.EstadoSinc? = null
    var acoesSinc: br.caderno.sinc.AcoesSinc? = null

    var estiloVisual by mutableStateOf(
        EstiloVisual.entries.firstOrNull { it.name == prefs.getString("estilo_visual", null) } ?: EstiloVisual.ESTUDIO,
    )
        private set

    var modoTema by mutableStateOf(
        ModoTema.entries.firstOrNull { it.name == prefs.getString("modo_tema", null) } ?: ModoTema.SISTEMA,
    )
        private set

    /** Como os cartões de link mostram o destino quando o cartão não tem escolha própria. */
    var exibicaoLinks by mutableStateOf(ExibicaoLink.ler(prefs.getString("exibicao_links", null)) ?: ExibicaoLink.AMBOS)
        private set

    fun escolherExibicaoLinks(e: ExibicaoLink) {
        exibicaoLinks = e
        prefs.edit().putString("exibicao_links", e.codigo).apply()
    }

    // --- Estado de execução (não persiste) ---

    /** Escolhendo como os links selecionados mostram o destino (null = diálogo fechado). */
    var escolhaExibicao by mutableStateOf<EscolhaExibicao?>(null)
    var podeDesfazer by mutableStateOf(false)
    var podeRefazer by mutableStateOf(false)
    var fundo by mutableStateOf(Fundo.LISO)
    var papel by mutableStateOf(PapelFundo.BRANCO)
    var modoFoco by mutableStateOf(false)
    var zoomPorcento by mutableStateOf(100)
    var ultimoZoomMs by mutableStateOf(0L)
    var nomeCadernoAtual by mutableStateOf("Meu caderno")
    var pdfPendente by mutableStateOf<PdfPendente?>(null)
    var escolhaPagina by mutableStateOf<EscolhaPagina?>(null)
    var passoLink by mutableStateOf<PassoLink?>(null)
    var textoDiagnostico by mutableStateOf("")
    /** Um caderno está sendo carregado (a tela ainda não tem o conteúdo dele). */
    var abrindoCaderno by mutableStateOf(false)

    /** Última ferramenta de desenho (caneta) ou de apagar, para o botão da caneta alternar. */
    val tamanhoAtual: Float get() = tamanhos.getValue(pincel)[indiceTamanho.getValue(pincel)]

    /** A variante escolhida em cada botão de pincel (ex.: no botão Caneta, caneta ou marcador). */
    var varianteDe by mutableStateOf(
        TipoPincel.GRUPOS.associateWith { g ->
            TipoPincel.doCodigo(prefs.getInt("variante_${g.name}", if (pincel.grupo == g) pincel.codigo else g.variantePadrao.codigo)).takeIf { it.grupo == g } ?: g
        },
    )
        private set

    fun escolherPincel(p: TipoPincel) {
        pincel = p
        ferramenta = Ferramenta.CANETA
        varianteDe = varianteDe + (p.grupo to p)
        prefs.edit().putInt("pincel", p.codigo).putInt("variante_${p.grupo.name}", p.codigo).apply()
    }

    /** Escolhe o botão de pincel [grupo], na variante usada da última vez. */
    fun escolherGrupo(grupo: TipoPincel) = escolherPincel(varianteDe[grupo.grupo] ?: grupo.grupo)

    fun escolherCor(c: Int) {
        cor = c or (0xFF shl 24)
        prefs.edit().putInt("cor", cor).apply()
    }

    fun escolherSensibilidade(s: Sensibilidade) {
        sensibilidade = s
        prefs.edit().putString("sensibilidade", s.name).apply()
    }

    fun escolherIndiceTamanho(i: Int) {
        indiceTamanho = indiceTamanho + (pincel to i.coerceIn(0, 2))
        prefs.edit().putInt("tam_idx_${pincel.name}", i).apply()
    }

    /** Ajusta o valor do atalho [i] do pincel atual (o deslizador). */
    fun ajustarTamanho(i: Int, dp: Float) {
        val lista = tamanhos.getValue(pincel).toMutableList()
        lista[i] = dp.coerceIn(faixaTamanho(pincel).start, faixaTamanho(pincel).endInclusive)
        tamanhos = tamanhos + (pincel to lista)
        prefs.edit().putString("tamanhos_${pincel.name}", lista.joinToString(",")).apply()
    }

    fun escolherModoBorracha(m: ModoBorracha) {
        modoBorracha = m
        prefs.edit().putString("modo_borracha", m.name).apply()
    }

    fun escolherBorrachaPelaPressao(v: Boolean) {
        borrachaPelaPressao = v
        prefs.edit().putBoolean("borracha_pressao", v).apply()
    }

    fun ajustarTamanhoBorracha(dp: Float) {
        tamanhoBorracha = dp.coerceIn(FAIXA_BORRACHA.start, FAIXA_BORRACHA.endInclusive)
        prefs.edit().putFloat("tam_borracha", tamanhoBorracha).apply()
    }

    fun substituirCorAnel(indice: Int, c: Int) {
        if (indice !in coresAnel.indices) return
        coresAnel = coresAnel.toMutableList().also { it[indice] = c or (0xFF shl 24) }
        prefs.edit().putString("cores_anel", coresAnel.joinToString(",")).apply()
    }

    fun escolherLayoutBarra(l: LayoutBarra) {
        layoutBarra = l
        prefs.edit().putString("layout_barra", l.name).apply()
    }

    fun moverFlutuante(x: Float, y: Float) {
        posicaoFlutuante = x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
        prefs.edit().putFloat("flut_x", posicaoFlutuante.first).putFloat("flut_y", posicaoFlutuante.second).apply()
    }

    fun escolherAtalho(b: BotoesCaneta.Botao, atalho: AtalhoBotao) {
        atalhosCaneta = atalhosCaneta.com(b, atalho)
        // "trocar_botoes" era o antigo "Inverter os botões", trocado pelos atalhos.
        prefs.edit().putString(AtalhosCaneta.chave(b), atalho.codificar()).remove("trocar_botoes").apply()
    }

    fun restaurarAtalhosPadrao() {
        atalhosCaneta = AtalhosCaneta.PADRAO_TODOS
        val ed = prefs.edit().remove("trocar_botoes")
        BotoesCaneta.Botao.entries.forEach { ed.remove(AtalhosCaneta.chave(it)) }
        ed.apply()
    }

    fun escolherDiagnostico(v: Boolean) {
        diagnostico = v
        prefs.edit().putBoolean("diagnostico", v).apply()
    }

    fun escolherEstiloVisual(e: EstiloVisual) {
        estiloVisual = e
        prefs.edit().putString("estilo_visual", e.name).apply()
    }

    fun escolherModoTema(m: ModoTema) {
        modoTema = m
        prefs.edit().putString("modo_tema", m.name).apply()
    }

    private fun lerTamanhos(p: TipoPincel): List<Float> {
        val salvo = prefs.getString("tamanhos_${p.name}", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }
        return if (salvo != null && salvo.size == 3) salvo else TAMANHOS_PADRAO.getValue(p)
    }

    private fun lerCoresAnel(): List<Int> {
        val salvo = prefs.getString("cores_anel", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        return if (salvo != null && salvo.size == CORES_PADRAO.size) salvo else CORES_PADRAO
    }

    companion object {
        val CORES_PADRAO = listOf(
            0xFF000000.toInt(), // preto
            0xFF1E5BD8.toInt(), // azul
            0xFFD32F2F.toInt(), // vermelho
            0xFF2E7D32.toInt(), // verde
            0xFFEF6C00.toInt(), // laranja
            0xFF7B1FA2.toInt(), // roxo
            0xFF757575.toInt(), // cinza
            0xFFFBC02D.toInt(), // amarelo
        )

        val TAMANHOS_PADRAO = mapOf(
            TipoPincel.CANETA to listOf(2f, 4f, 9f),
            TipoPincel.MARCADOR to listOf(2f, 4f, 9f),
            TipoPincel.MARCA_TEXTO to listOf(12f, 20f, 32f),
            TipoPincel.LAPIS to listOf(1.5f, 3f, 5f),
            TipoPincel.LAPIS_SEM_PRESSAO to listOf(1.5f, 3f, 5f),
        )

        fun faixaTamanho(p: TipoPincel): ClosedFloatingPointRange<Float> =
            if (p == TipoPincel.MARCA_TEXTO) 4f..60f else 0.5f..30f

        val FAIXA_BORRACHA = 4f..80f
    }
}

/** A caixa de texto em edição, para a barra de formatação: formato no cursor e caixa na janela (px). */
data class EstadoEdicaoTexto(
    val formato: br.caderno.tela.FormatoTexto,
    val esq: Float,
    val topo: Float,
    val dir: Float,
    val base: Float,
)
