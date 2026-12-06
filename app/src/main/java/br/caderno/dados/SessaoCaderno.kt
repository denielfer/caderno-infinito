package br.caderno.dados

import br.caderno.modelo.Alteracao
import br.caderno.modelo.Cena
import br.caderno.modelo.Editor
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Registro
import br.caderno.modelo.Retangulo
import br.caderno.modelo.Traco
import android.os.Trace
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

    /** Traços que o carregamento não preparou (fora da tela), do mais perto para o mais longe. */
    var tracosParaDepois: List<Traco> = emptyList()
        private set

    /**
     * Carrega em segundo plano. [preparar] roda ainda no fundo (montar a malha do Ink fora da
     * thread principal), só para os traços visíveis que tocam [areaInicial] (o que vai aparecer
     * primeiro; null = nenhum, ex.: zoom afastado, que desenha imagens); os outros ficam em
     * [tracosParaDepois]. [pronto] roda na principal.
     */
    fun abrir(
        aoMudar: (List<Alteracao>) -> Unit,
        areaInicial: Retangulo?,
        preparar: (Traco) -> Unit,
        pronto: (SessaoCaderno, Throwable?) -> Unit,
    ) {
        gravador.execute {
            try {
                val t0 = System.nanoTime()
                repo.garantirCriado(idCaderno)
                val carga = repo.carregar()
                val t1 = System.nanoTime()
                val cena = Cena(disp)
                cena.aplicarTodos(carga.registros)
                val t2 = System.nanoTime()
                val compactou = Compactacao.valeAPena(carga.meusRegistros, cena)
                if (compactou) repo.compactar(cena)
                val t3 = System.nanoTime()
                val agora = HashSet<IdElemento>()
                if (areaInicial != null) {
                    for (el in cena.visiveisEm(areaInicial)) if (el is Traco) { preparar(el); agora += el.id }
                }
                val t4 = System.nanoTime()
                val cx = areaInicial?.centroX ?: 0f
                val cy = areaInicial?.centroY ?: 0f
                tracosParaDepois = cena.todos.filterIsInstance<Traco>()
                    .filter { it.visivel && it.id !in agora }
                    .sortedBy { val r = it.limitesMundo; val dx = r.centroX - cx; val dy = r.centroY - cy; dx * dx + dy * dy }
                Diagnostico.registrar("abrir ${idCaderno.take(8)}: ler ${(t1 - t0) / 1_000_000} ms (${carga.registros.size} registros), " +
                    "aplicar ${(t2 - t1) / 1_000_000} ms, compactar ${(t3 - t2) / 1_000_000} ms ($compactou), " +
                    "preparar ${(t4 - t3) / 1_000_000} ms (${agora.size} traços já, ${tracosParaDepois.size} depois)")
                editor = Editor(cena, gravar = ::gravar, aoMudar = aoMudar)
                principal(Runnable { pronto(this, null) })
            } catch (t: Throwable) {
                Diagnostico.registrar("abrir ${idCaderno.take(8)}: falhou: ${t.stackTraceToString().take(1500)}")
                principal(Runnable { pronto(this, t) })
            }
        }
    }

    /** Registros esperando a próxima gravação (protegido por [pendentes] mesmo). */
    private val pendentes = ArrayList<Registro>()
    private var gravacaoAgendada = false

    /**
     * Junta o que chegar enquanto a gravação anterior está no disco e grava tudo de uma vez,
     * com um fsync só (a borracha gera dezenas de edições por segundo). A ordem se mantém.
     */
    private fun gravar(registros: List<Registro>) {
        synchronized(pendentes) {
            pendentes += registros
            if (gravacaoAgendada) return
            gravacaoAgendada = true
        }
        gravador.execute {
            val lote = synchronized(pendentes) {
                gravacaoAgendada = false
                ArrayList(pendentes).also { pendentes.clear() }
            }
            try {
                Trace.beginSection("caderno:gravar ${lote.size}")
                repo.anexar(lote)
            } catch (t: Throwable) {
                erroGravacao = t
            } finally {
                Trace.endSection()
            }
        }
    }

    /** Espera as gravações pendentes (ao sair do app). */
    fun fechar(esperarMs: Long = 2000) {
        gravador.shutdown()
        gravador.awaitTermination(esperarMs, TimeUnit.MILLISECONDS)
    }
}
