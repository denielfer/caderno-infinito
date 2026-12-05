package br.caderno.tela

import br.caderno.modelo.Retangulo
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Um bitmap de uma imagem: o pedaço [regiao] (coordenadas locais da imagem) em [larguraPx] x [alturaPx]. */
data class Recorte(val regiao: Retangulo, val larguraPx: Int, val alturaPx: Int) {
    /** Pixels por unidade local. */
    val pxPorUnidade get() = larguraPx / regiao.largura
    val pixels get() = larguraPx.toLong() * alturaPx
}

/**
 * Que resolução carregar de cada imagem. Kotlin puro (testado na JVM).
 *
 * Cada imagem tem uma **base**: ela inteira, com o lado maior até [BASE_MAX_PX] (fica na memória
 * enquanto a imagem está perto da tela e aparece na hora no pan e no zoom). Quando o zoom pede
 * mais do que a base tem, carrega-se um **detalhe**: só a parte visível, na resolução da tela,
 * com uma margem para o pan, até [DETALHE_MAX_PX] pixels.
 */
object NivelImagem {
    const val BASE_MAX_PX = 1024
    const val DETALHE_MAX_PX = 8_000_000L

    /** Acima disto (relativo à base) o detalhe é carregado. */
    const val FOLGA_BASE = 1.25f

    /**
     * A base de uma imagem de [largura] x [altura] unidades locais. [fontePx] é a largura da fonte
     * em pixels (imagem comum: a base nunca passa dela), ou null para vetorial (PDF).
     */
    fun base(largura: Float, altura: Float, fontePx: Int?): Recorte {
        val ladoMaior = max(largura, altura)
        var ppu = BASE_MAX_PX / ladoMaior
        if (fontePx != null) ppu = min(ppu, fontePx / largura)
        return Recorte(Retangulo(0f, 0f, largura, altura), px(largura * ppu), px(altura * ppu))
    }

    /**
     * O detalhe para a parte visível [visivelLocal] (coordenadas locais, pode passar da imagem),
     * quando a tela pede [necessario] pixels por unidade local. Null se a base basta, se nada está
     * visível ou se a fonte ([fontePpu], pixels da fonte por unidade; null = vetorial) não tem mais
     * resolução do que a base.
     */
    fun detalhe(largura: Float, altura: Float, fontePpu: Float?, visivelLocal: Retangulo, necessario: Float, base: Recorte): Recorte? {
        val alvo = if (fontePpu != null) min(necessario, fontePpu) else necessario
        if (alvo <= base.pxPorUnidade * FOLGA_BASE) return null
        val inteira = Retangulo(0f, 0f, largura, altura)
        val vis = cortar(visivelLocal, inteira) ?: return null
        // Resolução: a pedida, a menos que nem a parte visível caiba no limite.
        val ppu = min(alvo, sqrt(DETALHE_MAX_PX / (vis.largura * vis.altura).toDouble()).toFloat())
        // Margem para o pan: até metade do lado visível, enquanto couber no limite.
        var m = max(vis.largura, vis.altura) * 0.5f
        var regiao = cortar(vis.expandir(m), inteira)!!
        while (m > 1e-3f && (regiao.largura * ppu).toDouble() * (regiao.altura * ppu) > DETALHE_MAX_PX) {
            m *= 0.7f
            regiao = cortar(vis.expandir(m), inteira)!!
        }
        if (m <= 1e-3f) regiao = vis
        return Recorte(regiao, px(regiao.largura * ppu), px(regiao.altura * ppu))
    }

    /**
     * O detalhe [atual] ainda serve: cobre a parte visível e tem resolução suficiente (até 20% a
     * menos) sem sobrar demais (até 2,5x a pedida).
     */
    fun serve(atual: Recorte, largura: Float, altura: Float, fontePpu: Float?, visivelLocal: Retangulo, necessario: Float): Boolean {
        val vis = cortar(visivelLocal, Retangulo(0f, 0f, largura, altura)) ?: return true
        val tol = 0.5f / atual.pxPorUnidade
        val cobre = vis.esq >= atual.regiao.esq - tol && vis.topo >= atual.regiao.topo - tol &&
            vis.dir <= atual.regiao.dir + tol && vis.base <= atual.regiao.base + tol
        val alvo = if (fontePpu != null) min(necessario, fontePpu) else necessario
        val ppu = atual.pxPorUnidade
        return cobre && ppu >= alvo * 0.8f && ppu <= necessario * 2.5f
    }

    private fun cortar(r: Retangulo, limite: Retangulo): Retangulo? {
        val c = Retangulo(max(r.esq, limite.esq), max(r.topo, limite.topo), min(r.dir, limite.dir), min(r.base, limite.base))
        return if (c.largura <= 0f || c.altura <= 0f) null else c
    }

    private fun px(v: Float) = ceil(v).toInt().coerceAtLeast(1)
}
