package br.caderno.dados

import br.caderno.modelo.Destino
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Fotos dos destinos dos links internos: como cada caderno estava quando foi deixado (é onde um
 * link para o caderno inteiro abre) e como cada lugar estava quando o link foi feito ou visitado.
 * O cartão mostra a foto na caixa da esquerda e a espiada com a caneta a mostra grande.
 *
 * Ficam só no aparelho, em `filesDir/miniaturas/<h>.jpg` (`<h>`: 16 dígitos hexadecimais do
 * SHA-256 do destino codificado), e não vão para a cópia no PC: são refeitas ao usar o app.
 * O índice ([existe]) fica na memória para o desenho dos cartões não ler o disco.
 */
class MiniaturasDestino(val pasta: File) {
    private val existentes: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    @Volatile private var lido = false

    /** Lê a lista do disco (fora da thread principal, uma vez). */
    fun carregar() {
        val nomes = pasta.list().orEmpty().filter { it.endsWith(".jpg") }.map { it.removeSuffix(".jpg") }
        existentes += nomes
        lido = true
    }

    fun existe(destino: Destino.Caderno): Boolean = lido && hash(destino) in existentes

    /** A chave de [destino] para o cache de bitmaps ([PREFIXO] + hash). */
    fun chave(destino: Destino.Caderno) = PREFIXO + hash(destino)

    /** O arquivo de uma [chave] feita por [chave]; null se a chave não for daqui. */
    fun arquivo(chave: String): File? {
        if (!chave.startsWith(PREFIXO)) return null
        val h = chave.removePrefix(PREFIXO)
        return if (HASH.matches(h)) File(pasta, "$h.jpg") else null
    }

    /**
     * Grava a foto (bytes JPEG) de [destino], trocando a anterior sem nunca deixar uma pela metade.
     * Faz disco: fora da thread principal.
     */
    fun gravar(destino: Destino.Caderno, jpeg: ByteArray) {
        pasta.mkdirs()
        val h = hash(destino)
        val tmp = File(pasta, "$h.tmp")
        tmp.writeBytes(jpeg)
        val final = File(pasta, "$h.jpg")
        if (!tmp.renameTo(final)) {
            final.delete()
            if (!tmp.renameTo(final)) { tmp.delete(); throw IOException("não consegui gravar a miniatura") }
        }
        existentes += h
    }

    companion object {
        const val PREFIXO = "destino:"
        private val HASH = Regex("[0-9a-f]{16}")

        /** O caderno inteiro é `caderno:<id>`; um lugar, o destino codificado com o lugar. */
        fun hash(destino: Destino.Caderno): String =
            MessageDigest.getInstance("SHA-256").digest(destino.codificar().toByteArray(Charsets.UTF_8))
                .take(8).joinToString("") { "%02x".format(it) }
    }
}
