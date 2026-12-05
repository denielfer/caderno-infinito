package br.caderno.dados

/**
 * Liga o "modo de jogo" do HyperOS (Settings.Secure gb_boosting = 1) enquanto o app está na frente,
 * para o sistema não tomar o aperto longo dos botões da Xiaomi Focus Pen (print parcial e nota
 * rápida), e devolve o valor anterior ao sair. Kotlin puro: o acesso ao ajuste e o lugar onde
 * guardar o valor anterior vêm de fora.
 *
 * O valor anterior fica guardado (não só na memória) para o caso de o app morrer sem passar pelo
 * onPause: na volta, ele não lê o 1 que ele mesmo deixou como se fosse o valor original.
 */
class ModoJogo(
    private val ler: () -> Int?,
    private val gravar: (Int) -> Boolean,
    private val memoria: Memoria,
) {
    interface Memoria {
        /** Valor que havia antes de o app ligar, ou null se o app não ligou. */
        var anterior: Int?
    }

    /** Devolve false se não conseguiu gravar (permissão não concedida). */
    fun ativar(): Boolean {
        if (memoria.anterior == null) {
            val atual = ler() ?: DESLIGADO
            if (!gravar(LIGADO)) return false
            memoria.anterior = atual
            return true
        }
        // Já ligado por nós (talvez antes de o app morrer): garante que continua 1.
        if (ler() != LIGADO) return gravar(LIGADO)
        return true
    }

    fun restaurar() {
        val antes = memoria.anterior ?: return
        if (gravar(antes)) memoria.anterior = null
    }

    companion object {
        const val CHAVE = "gb_boosting"
        const val LIGADO = 1
        const val DESLIGADO = 0
    }
}
