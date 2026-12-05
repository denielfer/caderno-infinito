package br.caderno.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Textos de data da árvore, em português. Puro (java.time), testado na JVM. */
object Datas {
    private val pt = Locale.forLanguageTag("pt-BR")
    private val hora = DateTimeFormatter.ofPattern("HH:mm", pt)
    private val diaMes = DateTimeFormatter.ofPattern("d 'de' MMM", pt)
    private val diaMesAno = DateTimeFormatter.ofPattern("d 'de' MMM 'de' yyyy", pt)
    private val curta = DateTimeFormatter.ofPattern("dd/MM HH:mm", pt)

    /** "hoje, 14:30", "ontem, 09:05", "5 de dez." ou "5 de dez. de 2025". */
    fun editado(ms: Long, agoraMs: Long, zona: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(ms).atZone(zona)
        val hoje = Instant.ofEpochMilli(agoraMs).atZone(zona).toLocalDate()
        val dia = d.toLocalDate()
        return when {
            dia == hoje -> "hoje, ${hora.format(d)}"
            dia == hoje.minusDays(1) -> "ontem, ${hora.format(d)}"
            dia.year == hoje.year -> diaMes.format(d)
            else -> diaMesAno.format(d)
        }
    }

    /** Nome de um caderno recém-criado: "Sem título 05/12 14:30". */
    fun nomeNovoCaderno(agoraMs: Long, zona: ZoneId = ZoneId.systemDefault()): String =
        "Sem título " + curta.format(Instant.ofEpochMilli(agoraMs).atZone(zona))
}
