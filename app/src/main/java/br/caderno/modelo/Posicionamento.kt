package br.caderno.modelo

/**
 * Onde e com que tamanho entram imagens e páginas de PDF. Kotlin puro (testado na JVM).
 * Tamanhos no mundo: 1 unidade = 1 dp com zoom de 100%.
 */
object Posicionamento {
    /** Pontos de PDF (1/72 pol.) para unidades do mundo: 96/72, como px de CSS. A4 fica 793 x 1123. */
    const val UNIDADES_POR_PONTO = 96f / 72f

    /** Espaço entre páginas de PDF, no mundo. */
    const val ESPACO_PAGINAS = 24f

    /** Parte da área visível que uma imagem nova pode ocupar, no máximo. */
    const val FRACAO_TELA = 0.6f

    data class Lugar(val largura: Float, val altura: Float, val transformacao: Afim)

    /**
     * Imagem de [larguraPx] x [alturaPx] pixels, posta no centro de [visivel]: no tamanho natural
     * (1 px = 1/[densidade] unidade, como na tela com zoom 100%), reduzida se passar de
     * [FRACAO_TELA] da área visível. Nunca é ampliada.
     */
    fun imagem(larguraPx: Int, alturaPx: Int, densidade: Float, visivel: Retangulo): Lugar {
        var l = larguraPx.coerceAtLeast(1) / densidade
        var a = alturaPx.coerceAtLeast(1) / densidade
        val maxL = visivel.largura * FRACAO_TELA
        val maxA = visivel.altura * FRACAO_TELA
        val f = minOf(1f, maxL / l, maxA / a)
        l *= f; a *= f
        return Lugar(l, a, Afim.translacao(visivel.centroX - l / 2f, visivel.centroY - a / 2f))
    }

    /** Tamanho de um cartão de link novo, na tela (dp). */
    const val LINK_LARGURA = 300f
    const val LINK_ALTURA = 64f

    /** Tamanho de um cartão de link com a prévia de uma página (imagem em cima), na tela (dp). */
    const val LINK_GRANDE_LARGURA = 320f
    const val LINK_GRANDE_ALTURA = 290f

    /**
     * Cartão de link no centro de [visivel], com [LINK_LARGURA] x [LINK_ALTURA] na tela no [zoom]
     * atual (1 = 100%), ou [LINK_GRANDE_LARGURA] x [LINK_GRANDE_ALTURA] se [grande], reduzido se
     * passar de [FRACAO_TELA] da área visível.
     */
    fun link(visivel: Retangulo, zoom: Float, grande: Boolean = false): Lugar {
        var l = (if (grande) LINK_GRANDE_LARGURA else LINK_LARGURA) / zoom
        var a = (if (grande) LINK_GRANDE_ALTURA else LINK_ALTURA) / zoom
        val f = minOf(1f, visivel.largura * FRACAO_TELA / l, visivel.altura * FRACAO_TELA / a)
        l *= f; a *= f
        return Lugar(l, a, Afim.translacao(visivel.centroX - l / 2f, visivel.centroY - a / 2f))
    }

    /**
     * Visualizador de PDF centrado em ([cx], [cy]): o quadro tem o tamanho natural da primeira
     * página ([tamanhosPt] em pontos), e a faixa de navegação fica embaixo dele. [Lugar.altura]
     * é a do quadro (sem a faixa).
     */
    fun visor(tamanhosPt: List<Pair<Float, Float>>, cx: Float, cy: Float): Lugar {
        val (lp, ap) = tamanhosPt.first()
        val l = lp * UNIDADES_POR_PONTO
        val a = ap * UNIDADES_POR_PONTO
        val total = a + Visor.FOLGA_FAIXA + Visor.ALTURA_FAIXA
        return Lugar(l, a, Afim.translacao(cx - l / 2f, cy - total / 2f))
    }

    /**
     * Páginas de PDF ([tamanhosPt] em pontos: largura, altura), uma embaixo da outra, cada uma
     * centrada em [centroX], a primeira começando em [topo].
     */
    fun paginas(tamanhosPt: List<Pair<Float, Float>>, centroX: Float, topo: Float): List<Lugar> {
        var y = topo
        return tamanhosPt.map { (lp, ap) ->
            val l = lp * UNIDADES_POR_PONTO
            val a = ap * UNIDADES_POR_PONTO
            Lugar(l, a, Afim.translacao(centroX - l / 2f, y)).also { y += a + ESPACO_PAGINAS }
        }
    }
}
