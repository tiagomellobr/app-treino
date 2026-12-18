package br.com.tdm.treino.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Tone { GOOD, NEUTRAL, INFO, WARN, DANGER }

data class Item(val tone: Tone, val text: String)

object Fmt {
    private val ptBr = Locale("pt", "BR")

    /** pt-BR number: comma decimal separator, dot thousands separator. */
    fun num(v: Double, dec: Int = 1): String = String.format(ptBr, "%,.${dec}f", v)

    fun signed(v: Double, dec: Int = 1): String = (if (v > 0) "+" else "") + num(v, dec)

    fun date(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

    fun shortDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd/MM"))

    fun duration(minutes: Int): String =
        if (minutes >= 60) "${minutes / 60}h${String.format("%02d", minutes % 60)}" else "${minutes}min"

    fun distance(meters: Int): String =
        if (meters >= 1000) num(meters / 1000.0, 2) + " km" else "$meters m"
}
