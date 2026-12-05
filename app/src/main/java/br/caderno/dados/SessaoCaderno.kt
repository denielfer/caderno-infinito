package br.caderno.dados

import br.caderno.modelo.Alteracao
import br.caderno.modelo.Cena
import br.caderno.modelo.Editor
import br.caderno.modelo.Registro
import br.caderno.modelo.Traco
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Um caderno aberto: carrega os logs numa thread de fundo, monta a [Cena] e o [Editor] e
 * grava cada edição no log deste aparelho, também em segundo plano e na ordem em que aconteceu.
 */
class SessaoCaderno(
    val pasta: File,
    val idCaderno: String,
    val disp: Long,
    /** Executa na thread principal (no app, Handler.post). */
    private val principal: (Runnable) -> Unit,
) {
    private val repo = Repositorio(pasta, disp)
    private val gravador: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "gravador-caderno") }

    @Volatile var erroGravacao: Throwable? = null
        private set

    lateinit var editor: Editor
        private set
    val cena: Cena get() = editor.cena

    /**
     * Carrega em segundo plano. [preparar] roda ainda no fundo, para cada traço visível
     * (montar a malha do Ink fora da thread principal); [pronto] roda na principal.
     */
    fun abrir(
        aoMudar: (List<Alteracao>) -> Unit,
        preparar: (Traco) -> Unit,
        pronto: (SessaoCaderno, Throwable?) -> Unit,
    ) {
        gravador.execute {
            try {
                repo.garantirCriado(idCaderno)
                val carga = repo.carregar()
                val cena = Cena(disp)
                cena.aplicarTodos(carga.registros)
                if (Compactacao.valeAPena(carga.meusRegistros, cena)) repo.compactar(cena)
                for (t in cena.todos) if (t is Traco && t.visivel) preparar(t)
                editor = Editor(cena, gravar = ::gravar, aoMudar = aoMudar)
                principal(Runnable { pronto(this, null) })
            } catch (t: Throwable) {
                principal(Runnable { pronto(this, t) })
            }
        }
    }

    private fun gravar(registros: List<Registro>) {
        gravador.execute {
            try {
                repo.anexar(registros)
            } catch (t: Throwable) {
                erroGravacao = t
            }
        }
    }

    /** Espera as gravações pendentes (ao sair do app). */
    fun fechar(esperarMs: Long = 2000) {
        gravador.shutdown()
        gravador.awaitTermination(esperarMs, TimeUnit.MILLISECONDS)
    }
}
