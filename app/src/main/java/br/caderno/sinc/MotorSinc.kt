package br.caderno.sinc

import android.content.Context
import android.os.Build
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * A sincronização com o PC, uma de cada vez no processo inteiro (a tela e a [TarefaSinc] passam
 * por aqui). Guarda a configuração em `noBackupFilesDir/sinc.json`.
 */
object MotorSinc {
    /** A coleção no Hub onde ficam os arquivos deste app. */
    const val COLECAO = "meu-caderno"

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "sinc-pc") }
    @Volatile private var armazem: ArmazemConfigSinc? = null

    /** Avisado (na thread da sinc) com o que chegou do PC; a tela recarrega a árvore e o caderno. */
    @Volatile var aoBaixar: ((List<String>) -> Unit)? = null

    /** Avisado (na thread da sinc) a cada mudança da configuração. */
    @Volatile var aoMudarConfig: ((ConfigSinc) -> Unit)? = null

    @Synchronized
    fun armazem(context: Context): ArmazemConfigSinc =
        armazem ?: ArmazemConfigSinc(File(context.applicationContext.noBackupFilesDir, "sinc.json")).also { armazem = it }

    fun config(context: Context): ConfigSinc = armazem(context).ler()

    private fun atualizar(context: Context, f: (ConfigSinc) -> ConfigSinc): ConfigSinc =
        armazem(context).atualizar(f).also { c -> aoMudarConfig?.invoke(c) }

    /** Como o tablet aparece no Hub. */
    fun nomeAparelho(): String = "Meu caderno (${Build.MODEL})"

    /** Pareia com o Hub e já guarda a chave. Lança [ErroSinc]. */
    fun parear(context: Context, endereco: String, codigo: String): Future<*> = executor.submit {
        val id = config(context).aparelhoId ?: UUID.randomUUID().toString()
        val token = ClienteAcervoHttp.parear(endereco, codigo, id, nomeAparelho())
        atualizar(context) { it.copy(endereco = endereco, token = token, aparelhoId = id, erro = null) }
    }

    /** Esquece a chave (a cópia que está no PC fica lá). */
    fun desligar(context: Context): Future<*> = executor.submit {
        atualizar(context) { it.copy(token = null, erro = null) }
    }

    /**
     * Sincroniza na thread da sinc. O resultado: true = deu certo ou está desligada; false =
     * falhou e vale tentar de novo depois (PC fora de alcance).
     */
    fun sincronizar(context: Context, disp: Long): Future<Boolean> = executor.submit<Boolean> {
        val cfg = config(context)
        val endereco = cfg.endereco
        val token = cfg.token
        if (endereco == null || token == null) return@submit true
        val cliente = ClienteAcervoHttp(endereco, token, COLECAO)
        val proprio = Sincronizador.logsDoAparelho(disp)
        try {
            Sincronizador(context.filesDir, cliente, proprio).sincronizar(
                cfg.vistos,
                salvar = { v -> armazem(context).atualizar { it.copy(vistos = v) } },
                aoBaixar = { aoBaixar?.invoke(it) },
            )
            atualizar(context) { it.copy(ultimaSincEm = System.currentTimeMillis(), erro = null) }
            true
        } catch (e: ErroSinc) {
            if (e.semAcesso) {
                atualizar(context) { it.copy(token = null, erro = "O Hub não reconhece mais este tablet. Pareie de novo.") }
                true
            } else {
                atualizar(context) { it.copy(erro = e.message) }
                !e.foraDeAlcance
            }
        } catch (e: Exception) {
            atualizar(context) { it.copy(erro = "A sincronização falhou: ${e.message ?: e.javaClass.simpleName}") }
            false
        }
    }
}
