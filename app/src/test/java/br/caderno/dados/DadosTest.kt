package br.caderno.dados

import br.caderno.modelo.Afim
import br.caderno.modelo.Cena
import br.caderno.modelo.Editor
import br.caderno.modelo.Entradas
import br.caderno.modelo.Estilo
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Props
import br.caderno.modelo.Registro
import br.caderno.modelo.Retangulo
import br.caderno.modelo.TipoPincel
import br.caderno.modelo.Versao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

class DadosTest {
    @get:Rule val tmp = TemporaryFolder()

    private val A = 0x1234_5678_9ABC_DEF0L
    private val B = -42L

    private fun entradas(n: Int = 20, comTudo: Boolean = true): Entradas {
        val xs = FloatArray(n) { it * 3.25f - 1000f }
        val ys = FloatArray(n) { (it % 5) * -2.5f + 77.125f }
        val ts = LongArray(n) { it * 7L }
        return if (comTudo) {
            Entradas(xs, ys, ts, FloatArray(n) { 0.5f }, FloatArray(n) { 0.25f }, FloatArray(n) { 1.5f }, Entradas.FERRAMENTA_CANETA, 0.0125f, 99)
        } else {
            Entradas(xs, ys, ts, ferramenta = Entradas.FERRAMENTA_MOUSE)
        }
    }

    private val estilo = Estilo(TipoPincel.LAPIS, 0xFF2E7D32.toInt(), 3f, 0.2f)

    @Test
    fun registrosIdaEVolta() {
        val regs = listOf(
            Registro.Cria(IdElemento(A, 1), Versao(1, A), -5, estilo, Codec.quantizar(entradas()), Props(cor = 7)),
            Registro.Cria(IdElemento(B, 300), Versao(1L shl 40, B), 9, estilo, Codec.quantizar(entradas(3, false)),
                Props(Afim(1.5f, 0.1f, -0.1f, 1.5f, 33f, -44f), cor = -1, apagado = true)),
            Registro.Altera(IdElemento(A, 1), Versao(2, B), Props(Afim.translacao(3f, 4f), cor = 0x66FFFF00)),
            Registro.Meta("fundo", "quadriculado ç", Versao(3, A)),
            Registro.NaCamada(IdElemento(A, 1), Versao(4, B), "1a2b:7"),
            Registro.NaCamada(IdElemento(B, 2), Versao(5, A), "base"),
        )
        for (r in regs) assertEquals(r, Codec.decodificar(Codec.codificar(r)))
    }

    @Test
    fun registrosGrandesIdaEVolta() {
        // Passa do buffer inicial do codificador várias vezes (texto longo e traço com muitos pontos).
        val texto = "ç".repeat(5000) + "fim"
        val meta = Registro.Meta("nota", texto, Versao(9, A))
        assertEquals(meta, Codec.decodificar(Codec.codificar(meta)))
        val cria = Registro.Cria(IdElemento(A, 9), Versao(10, A), 1, estilo, Codec.quantizar(entradas(4000)), Props(cor = 1))
        assertEquals(cria, Codec.decodificar(Codec.codificar(cria)))
    }

    @Test
    fun todosOsPinceisIdaEVolta() {
        for (t in TipoPincel.entries) {
            val r = Registro.Cria(IdElemento(A, 2), Versao(1, A), 0, estilo.copy(tipo = t), Codec.quantizar(entradas()), Props(cor = 7))
            assertEquals(r, Codec.decodificar(Codec.codificar(r)))
        }
    }

    @Test
    fun quantizarEhEstavel() {
        val bruta = Entradas(floatArrayOf(0.1234567f, 1000.3333f), floatArrayOf(-5.55555f, 7f), longArrayOf(0, 16),
            floatArrayOf(0.123456f, 0.9f), null, null)
        val q = Codec.quantizar(bruta)
        assertEquals(q, Codec.quantizar(q))
        assertEquals(0.1234567f, q.xs[0], 1f / 64f)
        assertEquals(0.123456f, q.pressoes!![0], 1f / 65535f)
    }

    @Test(expected = FormatoInvalido::class)
    fun tipoDesconhecidoEhRecusado() {
        Codec.decodificar(byteArrayOf(99))
    }

    @Test
    fun logGravaLeEToleraFimCortado() {
        val f = File(tmp.root, "a.log")
        val r1 = Registro.Meta("fundo", "linhas", Versao(1, A))
        val r2 = Registro.Meta("fundo", "liso", Versao(2, A))
        ArquivoLog.anexar(f, listOf(r1))
        ArquivoLog.anexar(f, listOf(r2))
        assertEquals(listOf(r1, r2), ArquivoLog.ler(f).registros)

        // Corta 3 bytes do último quadro: só o primeiro sobrevive, e o truncado é detectado.
        RandomAccessFile(f, "rw").use { it.setLength(it.length() - 3) }
        val l = ArquivoLog.ler(f)
        assertEquals(listOf(r1), l.registros)
        assertTrue(l.truncado)
        ArquivoLog.truncar(f, l.bytesValidos)
        ArquivoLog.anexar(f, listOf(r2))
        assertEquals(listOf(r1, r2), ArquivoLog.ler(f).registros)
    }

    @Test
    fun crcErradoParaALeitura() {
        val f = File(tmp.root, "b.log")
        ArquivoLog.anexar(f, listOf(Registro.Meta("x", "1", Versao(1, A)), Registro.Meta("x", "2", Versao(2, A))))
        RandomAccessFile(f, "rw").use { it.seek(ArquivoLog.CABECALHO + 6L); it.write(0x7F) } // estraga o 1º quadro
        assertTrue(ArquivoLog.ler(f).registros.isEmpty())
    }

    /** Dois aparelhos editando a mesma pasta (como depois de sincronizar) convergem para o mesmo estado. */
    @Test
    fun doisAparelhosMesclamPelaPasta() {
        val pasta = tmp.newFolder("caderno")
        val repoA = Repositorio(pasta, A).also { it.garantirCriado("id-teste") }
        val repoB = Repositorio(pasta, B)
        val edA = Editor(Cena(A), gravar = repoA::anexar, aoMudar = {})
        val id = edA.adicionar(estilo, Codec.quantizar(entradas()))

        // B carrega, recolore; A, sem ver B, move o mesmo traço. Depois os dois relêem tudo.
        val edB = Editor(Cena(B).also { it.aplicarTodos(repoB.carregar().registros) }, gravar = repoB::anexar, aoMudar = {})
        edB.recolorir(listOf(id), 0xFFD32F2F.toInt())
        edA.transformar(listOf(id), Afim.translacao(10f, 0f))

        assertEquals(2, repoA.logs().size)
        val cenaA = Cena(A).also { it.aplicarTodos(repoA.carregar().registros) }
        val cenaB = Cena(B).also { it.aplicarTodos(repoB.carregar().registros) }
        assertEquals(cenaA.traco(id)!!.props, cenaB.traco(id)!!.props)
        // Mesmo Lamport (2): desempata pelo aparelho maior (A > B), então vence a mudança de A inteira.
        assertEquals(10f, cenaA.traco(id)!!.props.transformacao.e, 0f)
    }

    @Test
    fun compactarMantemOEstadoEEncolheOLog() {
        val pasta = tmp.newFolder("c2")
        val repo = Repositorio(pasta, A).also { it.garantirCriado("x") }
        val ed = Editor(Cena(A), gravar = repo::anexar, aoMudar = {})
        val ids = (0 until 30).map { ed.adicionar(estilo, Codec.quantizar(entradas())) }
        repeat(20) { ed.transformar(ids, Afim.translacao(1f, 0f)) }
        ed.apagar(ids.take(5))
        ed.definirMeta("fundo", "linhas")
        val camada = ed.criarCamada("Tinta")
        ed.moverParaCamada(ids.drop(25), camada)
        ed.definirOpacidade(camada, 0.5f)
        // Registros de outro aparelho na mesma pasta não podem ser tocados.
        Repositorio(pasta, B).anexar(listOf(Registro.Meta("outra", "coisa", Versao(1, B))))

        val antes = Cena(A).also { it.aplicarTodos(repo.carregar().registros) }
        val bytesAntes = repo.logs().filter { it.name.startsWith("%016x".format(A)) }.sumOf { it.length() }
        repo.compactar(antes)
        val depois = Cena(A).also { it.aplicarTodos(repo.carregar().registros) }

        val tudo = Retangulo(-1e5f, -1e5f, 1e5f, 1e5f)
        assertEquals(antes.visiveisEm(tudo).map { it.id to it.props }, depois.visiveisEm(tudo).map { it.id to it.props })
        assertEquals(25, depois.quantidadeVisivel)
        assertEquals("linhas", depois.meta("fundo"))
        assertEquals("coisa", depois.meta("outra"))
        assertEquals(antes.camadas, depois.camadas)
        assertEquals(ids.drop(25).toSet(), depois.elementosDaCamada(camada).map { it.id }.toSet())
        val bytesDepois = repo.logs().filter { it.name.startsWith("%016x".format(A)) }.sumOf { it.length() }
        assertTrue("$bytesDepois < $bytesAntes", bytesDepois < bytesAntes)
        assertEquals(1, repo.logs().count { it.name.startsWith("%016x".format(A)) })
    }

    @Test
    fun segmentoNovoQuandoOAtualEnche() {
        val pasta = tmp.newFolder("c3")
        val repo = Repositorio(pasta, A, tamanhoSegmento = 200)
        repeat(20) { repo.anexar(listOf(Registro.Meta("k", "v".repeat(30), Versao(it.toLong(), A)))) }
        assertTrue(repo.logs().size > 1)
        assertEquals(20, repo.carregar().registros.size)
    }
}
