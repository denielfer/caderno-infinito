package br.caderno.tela

/**
 * Qual botão da caneta uma tecla representa. Kotlin puro (testado na JVM).
 *
 * Há dois jeitos de os botões chegarem como tecla:
 * - os códigos padrão do Android (KEYCODE_STYLUS_BUTTON_PRIMARY/SECONDARY, API 34);
 * - a Xiaomi Focus Pen, que se conecta por Bluetooth como teclado ("Xiaomi Focus Pen Keyboard")
 *   e manda Page Up (botão de cima, mais longe da ponta) e Page Down (botão de baixo).
 *   O botão curto (o 3, F19 no Linux) chega como KEYCODE_BUTTON_6; fora do modo de jogo o
 *   HyperOS o consome como laser e ele não chega ao app.
 *
 * Essas teclas só contam se vierem de um dispositivo com "pen" ou "stylus" no nome, para o
 * Page Up de um teclado de verdade não virar botão de caneta.
 */
object BotoesCaneta {
    enum class Botao { PRIMARIO, SECUNDARIO, TERCEIRO }

    const val KEYCODE_PAGE_UP = 92
    const val KEYCODE_PAGE_DOWN = 93
    const val KEYCODE_BUTTON_6 = 193
    const val KEYCODE_STYLUS_PRIMARIO = 308
    const val KEYCODE_STYLUS_SECUNDARIO = 309

    fun botao(keyCode: Int, nomeDispositivo: String?): Botao? = when (keyCode) {
        KEYCODE_STYLUS_PRIMARIO -> Botao.PRIMARIO
        KEYCODE_STYLUS_SECUNDARIO -> Botao.SECUNDARIO
        // Mesma convenção do buttonState: o de baixo é o primário (borracha, por padrão).
        KEYCODE_PAGE_DOWN -> if (ehCaneta(nomeDispositivo)) Botao.PRIMARIO else null
        KEYCODE_PAGE_UP -> if (ehCaneta(nomeDispositivo)) Botao.SECUNDARIO else null
        KEYCODE_BUTTON_6 -> if (ehCaneta(nomeDispositivo)) Botao.TERCEIRO else null
        else -> null
    }

    fun ehCaneta(nomeDispositivo: String?): Boolean {
        val n = nomeDispositivo?.lowercase() ?: return false
        return "pen" in n || "stylus" in n
    }
}
