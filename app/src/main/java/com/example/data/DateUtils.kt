package com.example.data

import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

data class DateKey(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<DateKey> {
    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    override fun compareTo(other: DateKey): Int {
        if (year != other.year) return year - other.year
        if (month != other.month) return month - other.month
        return day - other.day
    }

    companion object {
        fun fromIsoString(iso: String): DateKey? {
            val parts = iso.split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            return DateKey(y, m, d)
        }
    }
}

data class YearMonthKey(
    val year: Int,
    val month: Int // 1..12
) {
    fun plusMonths(delta: Int): YearMonthKey {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun daysInMonth(): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    /** 0 = Monday .. 6 = Sunday */
    fun firstDayOfWeekMondayIndex(): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
    }

    fun displayTitleSpanish(): String {
        val months = listOf(
            "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
            "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
        )
        val name = months.getOrElse(month - 1) { "" }
        return "$name $year"
    }
}

object DateUtils {
    fun today(): DateKey {
        return dateFromMillis(System.currentTimeMillis())
    }

    fun dateFromMillis(millis: Long): DateKey {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return DateKey(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun hourOfDayFromMillis(millis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun millisUntilNextNoonOrMidnight(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (cal.get(Calendar.HOUR_OF_DAY) < 12) {
                set(Calendar.HOUR_OF_DAY, 12)
            } else {
                set(Calendar.HOUR_OF_DAY, 0)
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - nowMillis).coerceAtLeast(1_000L) + 500L
    }

    fun currentYearMonth(): YearMonthKey {
        val t = today()
        return YearMonthKey(t.year, t.month)
    }

    fun addDays(dateKey: DateKey, days: Int): DateKey {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, dateKey.year)
            set(Calendar.MONTH, dateKey.month - 1)
            set(Calendar.DAY_OF_MONTH, dateKey.day)
            add(Calendar.DAY_OF_MONTH, days)
        }
        return DateKey(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /** 1 = Monday .. 7 = Sunday */
    fun isoWeekday(dateKey: DateKey): Int {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, dateKey.year)
            set(Calendar.MONTH, dateKey.month - 1)
            set(Calendar.DAY_OF_MONTH, dateKey.day)
        }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun formatFullSpanishDate(dateKey: DateKey): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, dateKey.year)
            set(Calendar.MONTH, dateKey.month - 1)
            set(Calendar.DAY_OF_MONTH, dateKey.day)
        }
        val dayNames = mapOf(
            Calendar.MONDAY to "Lunes",
            Calendar.TUESDAY to "Martes",
            Calendar.WEDNESDAY to "Miércoles",
            Calendar.THURSDAY to "Jueves",
            Calendar.FRIDAY to "Viernes",
            Calendar.SATURDAY to "Sábado",
            Calendar.SUNDAY to "Domingo"
        )
        val monthNames = listOf(
            "enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
        )
        val dayName = dayNames[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
        val monthName = monthNames.getOrElse(dateKey.month - 1) { "" }
        return "$dayName, ${dateKey.day} de $monthName"
    }

    fun formatTime12HourSpanish(hour24: Int, minute: Int): String {
        val period = if (hour24 >= 12) "p.m." else "a.m."
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, minute, period)
    }

    fun formatCurrencyDot(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(Locale("es", "CO"))
        return "$${formatter.format(amount)}"
    }
}
