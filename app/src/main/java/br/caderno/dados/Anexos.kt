package br.caderno.dados

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Imagens e PDFs de um caderno, em `anexos/<sha-256>.<ext>` dentro da pasta dele. Imutáveis e
 * endereçados pelo conteúdo: importar o mesmo arquivo duas vezes (ou em dois aparelhos) dá o
 * mesmo nome, e sincronizar é só copiar o que falta.
 */
class Anexos(pastaCaderno: File) {
    val pasta = File(pastaCaderno, "anexos")

    /** O arquivo de um anexo; null se o nome não tem o formato esperado (ex.: veio corrompido de outro aparelho). */
    fun arquivo(nome: String): File? = if (nomeValido(nome)) File(pasta, nome) else null

    /**
     * Copia [entrada] para os anexos e devolve o nome. [ext] é a extensão sem ponto ("png", "jpg",
     * "pdf"...). Grava num temporário e renomeia no fim, então um anexo nunca fica pela metade.
     */
    fun importar(entrada: InputStream, ext: String): String {
        val e = ext.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(5).ifEmpty { "bin" }
        pasta.mkdirs()
        val tmp = File.createTempFile("importando", ".tmp", pasta)
        try {
            val sha = MessageDigest.getInstance("SHA-256")
            tmp.outputStream().use { saida ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = entrada.read(buf)
                    if (n < 0) break
                    sha.update(buf, 0, n)
                    saida.write(buf, 0, n)
                }
                saida.fd.sync()
            }
            val nome = sha.digest().joinToString("") { "%02x".format(it) } + "." + e
            val destino = File(pasta, nome)
            if (destino.exists() && destino.length() == tmp.length()) return nome
            if (!tmp.renameTo(destino)) throw IOException("não consegui gravar o anexo $nome")
            return nome
        } finally {
            tmp.delete()
        }
    }

    companion object {
        private val FORMATO = Regex("[0-9a-f]{64}\\.[a-z0-9]{1,5}")

        fun nomeValido(nome: String) = FORMATO.matches(nome)
    }
}
