package br.caderno.sinc

import br.caderno.ui.Datas

/** Textos da seção "Cópia no PC" (puro, testado na JVM). */
object TextosSinc {
    /** "Última cópia: agora há pouco", "há 3 minutos", "há 2 horas", "ontem, 21:40"... */
    fun ultimaCopia(ms: Long?, agoraMs: Long): String {
        if (ms == null) return "Ainda não fez nenhuma cópia."
        val min = (agoraMs - ms).coerceAtLeast(0) / 60_000
        val quando = when {
            min < 1 -> "agora há pouco"
            min == 1L -> "há 1 minuto"
            min < 60 -> "há $min minutos"
            min < 120 -> "há 1 hora"
            min < 12 * 60 -> "há ${min / 60} horas"
            else -> Datas.editado(ms, agoraMs)
        }
        return "Última cópia: $quando"
    }
}
