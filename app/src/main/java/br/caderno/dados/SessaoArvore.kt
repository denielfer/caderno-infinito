package br.caderno.dados

import br.caderno.modelo.Arvore
import br.caderno.modelo.Cena
import br.caderno.modelo.Registro
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * A árvore de pastas e cadernos guardada em disco: o mesmo log só de acréscimo dos cadernos
 * (um por aparelho, mescla LWW), só com registros `Meta` (ver [Arvore]). Carrega em segundo
 * plano; depois disso a [Cena] e a [arvore] são da thread principal, e as gravações vão para
 * uma thread de fundo, na ordem.
 */
class SessaoArvore(
    val pasta: File,
    val disp: Long,
    /** Executa na thread principal (no app, Handler.post). */
    private val principal: (Runnable) -> Unit,
) {
    private val repo = Repositorio(pasta, disp, manifesto = "arvore.json")
    private val gravador: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "gravador-arvore") }
    private var cena: Cena? = null

    var arvore: Arvore = Arvore(emptyMap())
        private set

    /** Chamado na thread principal a cada mudança feita por [aplicar]. */
    var aoMudar: (Arvore) -> Unit = {}

    @Volatile var erroGravacao: Throwable? = null
        private set

    val carregada: Boolean get() = cena != null

    fun abrir(pronto: (Throwable?) -> Unit) {
        gravador.execute {
            try {
                repo.garantirCriado(ID)
                val carga = repo.carregar()
                val c = Cena(disp)
                c.aplicarTodos(carga.registros)
                if (Compactacao.valeAPena(carga.meusRegistros, c)) repo.compactar(c)
                val a = Arvore(valores(c))
                principal(Runnable {
                    cena = c
                    arvore = a
                    pronto(null)
                })
            } catch (t: Throwable) {
                principal(Runnable { pronto(t) })
            }
        }
    }

    /** Grava os valores (de [br.caderno.modelo.EdicaoArvore]) e avisa [aoMudar]. Antes de carregar, não faz nada. */
    fun aplicar(valores: List<Pair<String, String>>) {
        val c = cena ?: return
        if (valores.isEmpty()) return
        val registros = valores.map { (k, v) -> Registro.Meta(k, v, c.novaVersao()) }
        c.aplicarTodos(registros)
        arvore = Arvore(valores(c))
        gravador.execute {
            try {
                repo.anexar(registros)
            } catch (t: Throwable) {
                erroGravacao = t
            }
        }
        aoMudar(arvore)
    }

    /** Espera as gravações pendentes. */
    fun fechar(esperarMs: Long = 2000) {
        gravador.shutdown()
        gravador.awaitTermination(esperarMs, TimeUnit.MILLISECONDS)
    }

    private companion object {
        const val ID = "arvore"

        fun valores(c: Cena): Map<String, String> = c.registrosMeta().associate { it.chave to it.valor }
    }
}
