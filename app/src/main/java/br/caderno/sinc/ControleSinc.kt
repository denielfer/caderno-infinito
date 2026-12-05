package br.caderno.sinc

import android.content.Context
import android.os.Handler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.ExecutionException

/** O que a seção "Cópia no PC" dos ajustes mostra (estado do Compose). */
class EstadoSinc {
    var ligada by mutableStateOf(false)
    var endereco by mutableStateOf<String?>(null)
    var ultimaSincEm by mutableStateOf<Long?>(null)
    var erro by mutableStateOf<String?>(null)
    var sincronizando by mutableStateOf(false)
    var pareando by mutableStateOf(false)
    var erroPareamento by mutableStateOf<String?>(null)

    fun aplicar(c: ConfigSinc) {
        ligada = c.ligada
        endereco = c.endereco
        ultimaSincEm = c.ultimaSincEm
        erro = c.erro
    }
}

interface AcoesSinc {
    /** [endereco] como digitado; [codigo] o de 6 dígitos que o Hub mostra. */
    fun parear(endereco: String, codigo: String)
    fun sincronizarAgora()
    fun desligar()
}

/**
 * Liga a tela ao [MotorSinc]: sincroniza ao abrir, alguns segundos depois de cada mudança e ao
 * sair. Tudo na thread principal; o trabalho vai para a thread da sinc.
 */
class ControleSinc(
    private val context: Context,
    private val disp: Long,
    private val principal: Handler,
    /** Na thread principal, com o que chegou do PC. */
    private val aoBaixar: (List<String>) -> Unit,
) : AcoesSinc {
    val estado = EstadoSinc()
    private var rodando = false
    private var deNovo = false
    private val adiada = Runnable { sincronizarAgora() }

    init {
        estado.aplicar(MotorSinc.config(context))
        MotorSinc.aoMudarConfig = { c -> principal.post { estado.aplicar(c) } }
        MotorSinc.aoBaixar = { c -> principal.post { aoBaixar(c) } }
    }

    /** Algo mudou: sincroniza daqui a [ATRASO_MS] (mudanças seguidas empurram o prazo). */
    fun agendar() {
        if (!estado.ligada) return
        principal.removeCallbacks(adiada)
        principal.postDelayed(adiada, ATRASO_MS)
    }

    override fun sincronizarAgora() {
        principal.removeCallbacks(adiada)
        if (!estado.ligada) return
        if (rodando) {
            deNovo = true
            return
        }
        rodando = true
        estado.sincronizando = true
        val f = MotorSinc.sincronizar(context, disp)
        Thread({
            val ok = try {
                f.get()
            } catch (e: ExecutionException) {
                false
            }
            principal.post {
                rodando = false
                estado.sincronizando = false
                if (!ok) TarefaSinc.agendar(context) else TarefaSinc.cancelar(context)
                if (deNovo) {
                    deNovo = false
                    sincronizarAgora()
                }
            }
        }, "espera-sinc").start()
    }

    override fun parear(endereco: String, codigo: String) {
        val e = EnderecoHub.normalizar(endereco)
        val c = codigo.filter { it.isDigit() }
        when {
            e == null -> estado.erroPareamento = "Esse endereço não parece certo. Use o IP do PC, como 192.168.0.10."
            c.length != 6 -> estado.erroPareamento = "O código tem 6 números (aparece no Hub)."
            else -> {
                estado.pareando = true
                estado.erroPareamento = null
                val f = MotorSinc.parear(context, e, c)
                Thread({
                    val erro = try {
                        f.get()
                        null
                    } catch (x: ExecutionException) {
                        (x.cause as? ErroSinc)?.message ?: "Não consegui parear: ${x.cause?.message}"
                    }
                    principal.post {
                        estado.pareando = false
                        estado.erroPareamento = erro
                        if (erro == null) sincronizarAgora()
                    }
                }, "espera-pareamento").start()
            }
        }
    }

    override fun desligar() {
        principal.removeCallbacks(adiada)
        TarefaSinc.cancelar(context)
        MotorSinc.desligar(context)
    }

    fun fechar() {
        principal.removeCallbacks(adiada)
        MotorSinc.aoMudarConfig = null
        MotorSinc.aoBaixar = null
    }

    companion object {
        const val ATRASO_MS = 5_000L
    }
}
