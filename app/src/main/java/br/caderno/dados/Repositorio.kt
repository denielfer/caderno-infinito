package br.caderno.dados

import br.caderno.modelo.CaixaTexto
import br.caderno.modelo.Cena
import br.caderno.modelo.Imagem
import br.caderno.modelo.Link
import br.caderno.modelo.Registro
import br.caderno.modelo.Traco
import br.caderno.modelo.Visor
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.CRC32

/**
 * Arquivo de log: cabeçalho de 8 bytes ("MCAD", versão, 3 reservados) e depois quadros
 * [tamanho u32][registro][crc32 u32]. Um final cortado (queda de energia, cópia pela metade)
 * é detectado pelo tamanho/CRC e ignorado.
 */
object ArquivoLog {
    private val MAGICO = byteArrayOf('M'.code.toByte(), 'C'.code.toByte(), 'A'.code.toByte(), 'D'.code.toByte())
    const val VERSAO = 1
    const val CABECALHO = 8
    private const val MAX_QUADRO = 64 * 1024 * 1024

    class Leitura(val registros: List<Registro>, val bytesValidos: Long, val tamanhoArquivo: Long) {
        val truncado get() = bytesValidos < tamanhoArquivo
    }

    fun ler(f: File): Leitura {
        val tamanho = f.length()
        val registros = ArrayList<Registro>()
        var validos = 0L
        DataInputStream(FileInputStream(f).buffered(1 shl 16)).use { ent ->
            val cab = ByteArray(CABECALHO)
            try {
                ent.readFully(cab)
            } catch (_: EOFException) {
                return Leitura(registros, 0, tamanho)
            }
            if (!cab.copyOfRange(0, 4).contentEquals(MAGICO)) throw FormatoInvalido("não é um log do caderno: ${f.name}")
            if (cab[4].toInt() > VERSAO) throw FormatoInvalido("log de versão mais nova (${cab[4]}): atualize o app")
            validos = CABECALHO.toLong()
            val crc = CRC32()
            while (true) {
                val n = try { ent.readInt() } catch (_: EOFException) { break }
                if (n < 0 || n > MAX_QUADRO || validos + 8 + n > tamanho) break
                val dados = ByteArray(n)
                val esperado = try {
                    ent.readFully(dados); ent.readInt()
                } catch (_: EOFException) { break }
                crc.reset(); crc.update(dados)
                if (crc.value.toInt() != esperado) break
                val r = try { Codec.decodificar(dados) } catch (_: FormatoInvalido) { break }
                registros += r
                validos += 8 + n
            }
        }
        return Leitura(registros, validos, tamanho)
    }

    /** Acrescenta ao fim (cria com cabeçalho se não existir) e força a gravação no disco. */
    fun anexar(f: File, registros: List<Registro>) {
        if (registros.isEmpty()) return
        val novo = !f.exists() || f.length() == 0L
        FileOutputStream(f, true).use { s ->
            val b = java.io.ByteArrayOutputStream()
            if (novo) b.write(cabecalho())
            for (r in registros) b.write(quadro(r))
            s.write(b.toByteArray())
            s.fd.sync()
        }
    }

    /** Corta o arquivo no último quadro válido (só nos logs do próprio aparelho). */
    fun truncar(f: File, tamanho: Long) {
        RandomAccessFile(f, "rw").use { it.setLength(tamanho) }
    }

    private fun cabecalho() = MAGICO + byteArrayOf(VERSAO.toByte(), 0, 0, 0)

    private fun quadro(r: Registro): ByteArray {
        val dados = Codec.codificar(r)
        val crc = CRC32().apply { update(dados) }.value.toInt()
        val s = Saida()
        s.i32(dados.size)
        val cab = s.bytes()
        val fim = Saida().apply { i32(crc) }.bytes()
        return cab + dados + fim
    }
}

/**
 * Pasta de um caderno:
 *   caderno.json            id e versão do formato (escrito uma vez, ao criar)
 *   registros/<aparelho>-<segmento>.log   logs só de acréscimo; cada aparelho só escreve os seus
 *
 * Nenhum arquivo tem dois escritores, então qualquer sincronização de arquivos funciona sem
 * conflito; a mescla é feita pela [Cena] ao carregar.
 */
class Repositorio(
    val pasta: File,
    val disp: Long,
    private val tamanhoSegmento: Long = 8L * 1024 * 1024,
    /** Nome do manifesto: "caderno.json" num caderno, "arvore.json" na árvore. */
    private val manifesto: String = "caderno.json",
) {
    private val pastaRegistros = File(pasta, "registros")
    private val prefixo = "%016x-".format(disp)
    private var segmentoAtual: File? = null

    data class Carga(val registros: List<Registro>, val meusRegistros: Int, val meusBytes: Long)

    fun garantirCriado(id: String) {
        pastaRegistros.mkdirs()
        val arquivo = File(pasta, manifesto)
        if (!arquivo.exists()) {
            val tmp = File(pasta, "$manifesto.tmp")
            tmp.writeText("{\n  \"formato\": 1,\n  \"id\": \"$id\"\n}\n")
            if (!tmp.renameTo(arquivo)) throw IOException("não consegui criar ${arquivo.name}")
        }
    }

    /** Lê todos os logs de todos os aparelhos. Corta o fim estragado dos meus. */
    fun carregar(): Carga {
        val todos = ArrayList<Registro>()
        var meus = 0
        var meusBytes = 0L
        for (f in logs()) {
            val l = ArquivoLog.ler(f)
            todos += l.registros
            if (f.name.startsWith(prefixo)) {
                meus += l.registros.size
                meusBytes += l.bytesValidos
                if (l.truncado) ArquivoLog.truncar(f, l.bytesValidos)
            }
        }
        return Carga(todos, meus, meusBytes)
    }

    fun anexar(registros: List<Registro>) {
        if (registros.isEmpty()) return
        var f = segmentoAtual ?: meusSegmentos().lastOrNull() ?: novoSegmento()
        if (f.length() >= tamanhoSegmento) f = novoSegmento()
        segmentoAtual = f
        ArquivoLog.anexar(f, registros)
    }

    /**
     * Reescreve só os meus logs, guardando apenas o que ainda conta na mescla (os meus
     * registros que vencem). Grava um segmento novo inteiro antes de apagar os antigos.
     */
    fun compactar(cena: Cena) {
        val antigos = meusSegmentos()
        val registros = Compactacao.meusRegistros(cena)
        val novo = novoSegmento()
        val tmp = File(novo.path + ".tmp")
        tmp.delete()
        ArquivoLog.anexar(tmp, registros)
        if (!tmp.renameTo(novo)) throw IOException("não consegui gravar ${novo.name}")
        for (f in antigos) f.delete()
        segmentoAtual = novo
    }

    fun logs(): List<File> =
        pastaRegistros.listFiles { f -> f.isFile && f.name.endsWith(".log") }?.sortedBy { it.name } ?: emptyList()

    private fun meusSegmentos() = logs().filter { it.name.startsWith(prefixo) }

    private fun novoSegmento(): File {
        pastaRegistros.mkdirs()
        val ultimo = meusSegmentos().lastOrNull()?.name?.removePrefix(prefixo)?.removeSuffix(".log")?.toIntOrNull() ?: 0
        return File(pastaRegistros, "%s%06d.log".format(prefixo, ultimo + 1))
    }
}

/** O que o meu log precisa guardar para a mescla dar o mesmo resultado. */
object Compactacao {
    fun meusRegistros(cena: Cena): List<Registro> {
        val disp = cena.disp
        val saida = ArrayList<Registro>()
        for (t in cena.todos.sortedBy { it.versaoCria }) {
            if (t.versaoCria.disp == disp) {
                saida += when (t) {
                    is Traco -> Registro.Cria(t.id, t.versaoCria, t.z, t.estilo, t.entradas, t.props)
                    is Imagem -> Registro.CriaImagem(t.id, t.versaoCria, t.z, t.fonte, t.largura, t.altura, t.props)
                    is Link -> Registro.CriaLink(t.id, t.versaoCria, t.z, t.destino, t.largura, t.altura, t.props)
                    is Visor -> Registro.CriaVisor(t.id, t.versaoCria, t.z, t.anexo, t.paginasPt, t.largura, t.alturaQuadro, t.props)
                    // O conteúdo de agora; se um AlteraTexto mais novo o trocou, ele vem logo abaixo e vence.
                    is CaixaTexto -> Registro.CriaTexto(t.id, t.versaoCria, t.z, t.conteudo, t.props)
                }
            }
            if (t is CaixaTexto && t.versaoConteudo.disp == disp && t.versaoConteudo != t.versaoCria) {
                saida += Registro.AlteraTexto(t.id, t.versaoConteudo, t.conteudo)
            }
            if (t.versaoProps.disp == disp && t.versaoProps != t.versaoCria) {
                saida += Registro.Altera(t.id, t.versaoProps, t.props)
            }
        }
        for (p in cena.pendentes()) if (p.versao.disp == disp) saida += p
        for (p in cena.pendentesTexto()) if (p.versao.disp == disp) saida += p
        for (m in cena.registrosMeta()) if (m.versao.disp == disp) saida += m
        for (d in cena.registrosDono()) if (d.versao.disp == disp) saida += d
        for (c in cena.registrosCamada()) if (c.versao.disp == disp) saida += c
        return saida
    }

    /** Vale a pena compactar quando o log tem bem mais registros do que sobrariam. */
    fun valeAPena(meusRegistros: Int, cena: Cena): Boolean {
        if (meusRegistros < 2000) return false
        return meusRegistros > 2 * meusRegistros(cena).size
    }
}
