package br.caderno.modelo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArvoreTest {
    /** Monta a árvore aplicando as edições em sequência, como a sessão faz. */
    private class Montagem {
        val valores = LinkedHashMap<String, String>()
        var arvore = Arvore(emptyMap())
        fun aplicar(v: List<Pair<String, String>>): Montagem {
            for ((k, x) in v) valores[k] = x
            arvore = Arvore(valores)
            return this
        }
    }

    private fun exemplo(): Montagem = Montagem()
        .aplicar(EdicaoArvore.criar("p1", TipoNo.PASTA, "Escola", null))
        .aplicar(EdicaoArvore.criar("p2", TipoNo.PASTA, "matemática", "p1"))
        .aplicar(EdicaoArvore.criar("c1", TipoNo.CADERNO, "Álgebra", "p2"))
        .aplicar(EdicaoArvore.criar("c2", TipoNo.CADERNO, "diário", null))
        .aplicar(EdicaoArvore.criar("c3", TipoNo.CADERNO, "Bloco", null))
        .aplicar(EdicaoArvore.criar("p3", TipoNo.PASTA, "trabalho", null))

    @Test
    fun pastasAntesDepoisPorNomeSemDiferenciarMaiusculasEAcentos() {
        val a = exemplo().arvore
        assertEquals(listOf("p1", "p3", "c3", "c2"), a.filhos(null).map { it.id })
        assertEquals(listOf("p2"), a.filhos("p1").map { it.id })
        assertEquals(listOf("c1"), a.filhos("p2").map { it.id })
        assertEquals(listOf("p1", "p2"), a.caminho("c1").map { it.id })
    }

    @Test
    fun maeInvalidaVaiParaARaiz() {
        val m = exemplo()
            .aplicar(EdicaoArvore.criar("c4", TipoNo.CADERNO, "Solto", "nao-existe"))
            .aplicar(EdicaoArvore.criar("c5", TipoNo.CADERNO, "Dentro de caderno", "c2"))
        assertNull(m.arvore.mae("c4"))
        assertNull(m.arvore.mae("c5"))
        assertTrue(m.arvore.filhos(null).any { it.id == "c4" })
    }

    @Test
    fun noSemTipoNaoAparece() {
        val a = Arvore(mapOf(Arvore.chave("x", Arvore.CAMPO_NOME) to "Só o nome chegou"))
        assertTrue(a.filhos(null).isEmpty())
        assertNull(a.no("x"))
    }

    @Test
    fun nomeVazioViraSemTitulo() {
        val a = Montagem().aplicar(EdicaoArvore.criar("c", TipoNo.CADERNO, "   ", null)).arvore
        assertEquals(Arvore.SEM_TITULO, a.no("c")!!.nome)
        assertEquals("a b", EdicaoArvore.limparNome("  a \n  b "))
    }

    @Test
    fun moverRespeitaDestinosValidos() {
        val m = exemplo()
        val a = m.arvore
        assertTrue(a.podeMover("c2", "p2"))
        assertTrue(a.podeMover("p2", null))
        assertFalse(a.podeMover("p1", "p2")) // para dentro de si mesma (descendente)
        assertFalse(a.podeMover("p1", "p1"))
        assertFalse(a.podeMover("c2", "c3")) // destino não é pasta
        assertTrue(EdicaoArvore.mover(a, "p1", "p2").isEmpty())
        assertTrue(EdicaoArvore.mover(a, "c1", "p2").isEmpty()) // já está lá
        m.aplicar(EdicaoArvore.mover(a, "c2", "p2"))
        assertEquals("p2", m.arvore.mae("c2"))
        assertEquals(listOf("c1", "c2"), m.arvore.filhos("p2").map { it.id })
    }

    @Test
    fun cicloDeDoisAparelhosQuebraNoMenorId() {
        // Aparelho 1 moveu p3 para dentro de p1; aparelho 2 moveu p1 para dentro de p3.
        val m = exemplo()
            .aplicar(listOf(Arvore.chave("p3", Arvore.CAMPO_MAE) to "p1"))
            .aplicar(listOf(Arvore.chave("p1", Arvore.CAMPO_MAE) to "p3"))
        val a = m.arvore
        assertNull(a.mae("p1")) // menor id do ciclo vai para a raiz
        assertEquals("p1", a.mae("p3"))
        assertEquals(listOf("c3", "c2"), a.filhos(null).filter { it.tipo == TipoNo.CADERNO }.map { it.id })
        assertTrue(a.filhos(null).any { it.id == "p1" })
        // Todo nó continua alcançável a partir da raiz.
        val vistos = HashSet<String>()
        fun visitar(mae: String?) { for (n in a.filhos(mae)) if (vistos.add(n.id)) visitar(n.id) }
        visitar(null)
        assertEquals(a.nos.keys, vistos)
    }

    @Test
    fun lixeiraEscondeAPastaEOQueTemDentro() {
        val m = exemplo().aplicar(EdicaoArvore.paraLixeira("p1", 1000))
        val a = m.arvore
        assertFalse(a.filhos(null).any { it.id == "p1" })
        assertTrue(a.naLixeira("c1"))
        assertFalse(a.ativo("c1"))
        assertEquals(listOf("p1"), a.lixeira().map { it.id }) // c1 vai junto, mas não aparece sozinho
        assertEquals(setOf("c2", "c3"), a.cadernosAtivos().map { it.id }.toSet())
    }

    @Test
    fun lixeiraOrdenaDoMaisRecente() {
        val m = exemplo()
            .aplicar(EdicaoArvore.paraLixeira("c2", 1000))
            .aplicar(EdicaoArvore.paraLixeira("c3", 3000))
            .aplicar(EdicaoArvore.paraLixeira("c1", 2000))
        assertEquals(listOf("c3", "c1", "c2"), m.arvore.lixeira().map { it.id })
    }

    @Test
    fun restaurarVoltaParaAPastaOuParaARaiz() {
        val m = exemplo().aplicar(EdicaoArvore.paraLixeira("c1", 1000))
        m.aplicar(EdicaoArvore.restaurar(m.arvore, "c1"))
        assertEquals("p2", m.arvore.mae("c1"))
        assertTrue(m.arvore.ativo("c1"))

        // A pasta dele foi para a Lixeira depois: restaurar só o caderno o põe na raiz.
        m.aplicar(EdicaoArvore.paraLixeira("c1", 2000)).aplicar(EdicaoArvore.paraLixeira("p1", 3000))
        m.aplicar(EdicaoArvore.restaurar(m.arvore, "c1"))
        assertNull(m.arvore.mae("c1"))
        assertTrue(m.arvore.ativo("c1"))
        assertFalse(m.arvore.ativo("p2"))
    }

    @Test
    fun apagarDeVezLevaTudoAbaixoEDevolveOsCadernos() {
        val m = exemplo().aplicar(EdicaoArvore.paraLixeira("p1", 1000)).aplicar(EdicaoArvore.paraLixeira("c3", 1000))
        val (valores, cadernos) = EdicaoArvore.esvaziarLixeira(m.arvore)
        assertEquals(setOf("c1", "c3"), cadernos.toSet())
        m.aplicar(valores)
        val a = m.arvore
        assertTrue(a.lixeira().isEmpty())
        assertNull(a.no("p1"))
        assertNull(a.no("p2"))
        assertNull(a.no("c1"))
        assertEquals(listOf("c2"), a.cadernosAtivos().map { it.id })
        // Algo que chega depois (sincronização) apontando para uma pasta apagada fica na raiz.
        m.aplicar(EdicaoArvore.criar("c9", TipoNo.CADERNO, "Atrasado", "p2"))
        assertNull(m.arvore.mae("c9"))
    }

    @Test
    fun pastasEmOrdemComNivel() {
        val a = exemplo().arvore
        assertEquals(listOf("p1" to 0, "p2" to 1, "p3" to 0), a.pastasEmOrdem().map { it.first.id to it.second })
    }

    @Test
    fun adotaCadernosDoDiscoSemNo() {
        val m = exemplo()
        val v = EdicaoArvore.adotar(m.arvore, listOf("c1", "velho"), nome = { "Meu caderno" })
        m.aplicar(v)
        assertEquals("Meu caderno", m.arvore.no("velho")!!.nome)
        assertNull(m.arvore.mae("velho"))
        assertEquals("Álgebra", m.arvore.no("c1")!!.nome) // o que já tinha nó não muda
    }

    @Test
    fun maisRecente() {
        val a = exemplo().arvore
        val editado = mapOf("c1" to 10L, "c2" to 30L, "c3" to 20L)
        assertEquals("c2", a.maisRecente({ editado.getValue(it) })!!.id)
        assertEquals("c3", a.maisRecente({ editado.getValue(it) }, exceto = "c2")!!.id)
    }

    @Test
    fun propriedadesIndependentesNaoSeAnulam() {
        // Renomear num aparelho e mover no outro: as duas mudanças ficam.
        val m = exemplo()
            .aplicar(EdicaoArvore.renomear("c2", "Diário 2026"))
            .aplicar(listOf(Arvore.chave("c2", Arvore.CAMPO_MAE) to "p3"))
        assertEquals("Diário 2026", m.arvore.no("c2")!!.nome)
        assertEquals("p3", m.arvore.mae("c2"))
    }
}
