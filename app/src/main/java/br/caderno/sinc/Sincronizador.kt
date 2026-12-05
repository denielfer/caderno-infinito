package br.caderno.sinc

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Faz a cópia do PC ficar igual aos arquivos deste aparelho, seguindo o [PlanoSinc]. Kotlin
 * puro sobre uma pasta (no app, `filesDir`): só olha [RAIZES], e ignora `*.tmp`.
 *
 * Os arquivos podem estar sendo escritos enquanto isso roda (os gravadores do caderno e da
 * árvore): cada envio lê só até o tamanho visto na listagem, e o resto vai na próxima vez. Um
 * arquivo que some no meio (compactação) é pulado. O que chega do PC é escrito num `.tmp`,
 * conferido pelo SHA-256 e só então renomeado.
 */
class Sincronizador(
    private val raiz: File,
    private val cliente: ClienteAcervo,
    /** Arquivos que só este aparelho escreve (ver [PlanoSinc.planejar]). */
    private val proprio: (String) -> Boolean = { false },
    private val bloco: Int = BLOCO_PADRAO,
) {
    class Resultado(
        val vistos: Map<String, PlanoSinc.Visto>,
        /** Caminhos que chegaram do PC (o app recarrega o que eles mudam). */
        val baixados: List<String>,
        val enviados: Int,
        val apagados: Int,
    )

    /**
     * Sincroniza tudo. [salvar] recebe os vistos de tempos em tempos e no fim, também se der
     * erro no meio: sem isso, um arquivo enviado e depois apagado aqui voltaria do PC.
     * [aoBaixar] recebe, no fim (também se der erro), o que chegou do PC.
     * Lança [ErroSinc] (rede, chave) depois de salvar o que já andou.
     */
    fun sincronizar(
        vistosAntes: Map<String, PlanoSinc.Visto>,
        salvar: (Map<String, PlanoSinc.Visto>) -> Unit,
        aoBaixar: (List<String>) -> Unit = {},
    ): Resultado {
        val locais = listarLocais()
        val remotos = cliente.listar()
        val plano = PlanoSinc.planejar(locais, remotos, vistosAntes, proprio)
        val vistos = HashMap(plano.vistosMantidos)
        // Os que vão ser refeitos continuam valendo até lá (um erro no meio não os perde).
        val pendentes = HashMap(vistosAntes.filterKeys { it !in vistos })
        val baixados = ArrayList<String>()
        var enviados = 0
        var apagados = 0
        var desdeSalvo = 0
        fun atuais() = HashMap(pendentes).apply { putAll(vistos) }
        try {
            for (a in plano.acoes) {
                val c = a.caminho
                pendentes.remove(c)
                when (a) {
                    is PlanoSinc.Acao.Enviar -> enviarOuPular(c, locais.getValue(c), 0)?.let { vistos[c] = it; enviados++ }
                    is PlanoSinc.Acao.Acrescentar -> {
                        val l = locais.getValue(c)
                        val v = try {
                            enviarOuPular(c, l, a.desde, conferir = a.conferir)
                        } catch (e: ConflitoAcervo) {
                            enviarOuPular(c, l, 0)
                        }
                        v?.let { vistos[c] = it; enviados++ }
                    }
                    is PlanoSinc.Acao.Conferir -> {
                        val l = locais.getValue(c)
                        val r = remotos.getValue(c)
                        val sha = shaLocal(c, l.tamanho)
                        val v = when {
                            sha == null -> null
                            sha == r.sha256 -> PlanoSinc.Visto(l.tamanho, l.modificado, sha)
                            else -> enviarOuPular(c, l, 0)?.also { enviados++ }
                        }
                        v?.let { vistos[c] = it }
                    }
                    is PlanoSinc.Acao.Baixar -> {
                        val v = baixar(c, remotos.getValue(c))
                        vistos[c] = v
                        baixados += c
                    }
                    is PlanoSinc.Acao.ApagarNoPc -> {
                        cliente.apagar(c)
                        apagados++
                    }
                }
                if (++desdeSalvo >= SALVAR_A_CADA) {
                    salvar(atuais())
                    desdeSalvo = 0
                }
            }
        } finally {
            salvar(atuais())
            if (baixados.isNotEmpty()) aoBaixar(baixados)
        }
        return Resultado(atuais(), baixados, enviados, apagados)
    }

    /** Arquivos daqui, pelo caminho relativo com "/". Nomes que o Hub recusaria ficam de fora. */
    fun listarLocais(): Map<String, PlanoSinc.Local> {
        val saida = HashMap<String, PlanoSinc.Local>()
        for (r in RAIZES) {
            val base = File(raiz, r)
            if (!base.isDirectory) continue
            base.walkTopDown().filter { it.isFile }.forEach { f ->
                val c = f.relativeTo(raiz).invariantSeparatorsPath
                if (c.endsWith(".tmp") || !caminhoAceito(c)) return@forEach
                val tamanho = f.length()
                val modificado = f.lastModified()
                if (f.exists()) saida[c] = PlanoSinc.Local(tamanho, modificado)
            }
        }
        return saida
    }

    /**
     * Manda [l] a partir de [desde], em blocos. Devolve o visto, ou null se o arquivo sumiu ou
     * encolheu enquanto isso (fica para a próxima). Com [conferir], o primeiro bloco leva o
     * SHA-256 dos [desde] bytes daqui.
     */
    private fun enviarOuPular(c: String, l: PlanoSinc.Local, desde: Long, conferir: Boolean = false): PlanoSinc.Visto? {
        val f = File(raiz, c)
        val sha = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(bloco)
        try {
            RandomAccessFile(f, "r").use { arq ->
                if (arq.length() < l.tamanho) return null
                var pos = 0L
                // O começo que o PC já tem entra no hash do arquivo inteiro.
                while (pos < desde) {
                    val n = arq.read(buf, 0, minOf(buf.size.toLong(), desde - pos).toInt())
                    if (n < 0) return null
                    sha.update(buf, 0, n)
                    pos += n
                }
                var anterior: String? = if (conferir && desde > 0) hex((sha.clone() as MessageDigest).digest()) else null
                var r: PlanoSinc.Remoto? = null
                while (pos < l.tamanho || r == null) {
                    val n = lerTudo(arq, buf, minOf(buf.size.toLong(), l.tamanho - pos).toInt())
                    if (n < 0) return null
                    sha.update(buf, 0, n)
                    r = cliente.enviar(c, pos, anterior, buf, n)
                    anterior = null
                    pos += n
                }
                val meu = hex(sha.digest())
                if (r.tamanho != l.tamanho || r.sha256 != meu) {
                    throw ErroSinc("O PC guardou ${c.substringAfterLast('/')} diferente do que foi mandado.")
                }
                return PlanoSinc.Visto(l.tamanho, l.modificado, meu)
            }
        } catch (e: FileNotFoundException) {
            return null
        } catch (e: IOException) {
            if (!f.exists()) return null
            throw e
        }
    }

    private fun baixar(c: String, r: PlanoSinc.Remoto): PlanoSinc.Visto {
        val destino = File(raiz, c)
        destino.parentFile?.mkdirs()
        val tmp = File(destino.path + ".tmp")
        // Continua um download cortado, se o .tmp ainda for um começo do arquivo.
        var desde = if (tmp.isFile && tmp.length() < r.tamanho) tmp.length() else 0L
        if (desde == 0L) tmp.delete()
        var atual = java.io.FileOutputStream(tmp, desde > 0).use { saida ->
            cliente.baixar(c, desde, saida).also { saida.fd.sync() }
        }
        if (atual != r || shaLocal(tmp, atual.tamanho) != atual.sha256) {
            // Mudou no PC no meio, ou o começo do .tmp era de outra versão: baixa inteiro.
            desde = 0
            atual = java.io.FileOutputStream(tmp, false).use { saida ->
                cliente.baixar(c, desde, saida).also { saida.fd.sync() }
            }
            if (shaLocal(tmp, atual.tamanho) != atual.sha256) {
                tmp.delete()
                throw ErroSinc("${c.substringAfterLast('/')} chegou do PC estragado.")
            }
        }
        if (!tmp.renameTo(destino)) {
            destino.delete()
            if (!tmp.renameTo(destino)) throw IOException("não consegui gravar ${destino.name}")
        }
        return PlanoSinc.Visto(atual.tamanho, destino.lastModified(), atual.sha256)
    }

    private fun shaLocal(c: String, tamanho: Long): String? = try {
        shaLocal(File(raiz, c), tamanho)
    } catch (e: IOException) {
        null
    }

    private fun shaLocal(f: File, tamanho: Long): String? {
        val sha = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        RandomAccessFile(f, "r").use { arq ->
            if (arq.length() < tamanho) return null
            var pos = 0L
            while (pos < tamanho) {
                val n = arq.read(buf, 0, minOf(buf.size.toLong(), tamanho - pos).toInt())
                if (n < 0) return null
                sha.update(buf, 0, n)
                pos += n
            }
        }
        return hex(sha.digest())
    }

    private fun lerTudo(arq: RandomAccessFile, buf: ByteArray, n: Int): Int {
        var lidos = 0
        while (lidos < n) {
            val k = arq.read(buf, lidos, n - lidos)
            if (k < 0) return -1
            lidos += k
        }
        return lidos
    }

    companion object {
        /** As pastas de `filesDir` que vão para o PC. */
        val RAIZES = listOf("arvore", "cadernos")

        const val BLOCO_PADRAO = 4 * 1024 * 1024
        private const val SALVAR_A_CADA = 25

        private val PARTE = Regex("^[A-Za-z0-9_-][A-Za-z0-9._-]{0,119}$")

        /** As mesmas regras de caminho do Hub (ver internal/acervo). */
        fun caminhoAceito(c: String): Boolean {
            if (c.length > 240) return false
            val partes = c.split('/')
            return partes.size <= 8 && partes.all { PARTE.matches(it) && !it.endsWith('.') }
        }

        /** Os logs que este aparelho escreve: `.../registros/<disp em 16 hex>-NNNNNN.log`. */
        fun logsDoAparelho(disp: Long): (String) -> Boolean {
            val prefixo = "%016x-".format(disp)
            return { c ->
                val partes = c.split('/')
                partes.size >= 2 && partes[partes.size - 2] == "registros" && partes.last().startsWith(prefixo)
            }
        }

        fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
    }
}
