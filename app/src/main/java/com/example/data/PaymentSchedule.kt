package com.example.data

enum class PaymentScheduleMode {
    WEEKDAYS,
    MONTH_DAYS
}

data class PaymentSchedule(
    val mode: PaymentScheduleMode = PaymentScheduleMode.WEEKDAYS,
    val selectedWeekdays: Set<Int> = ALL_WEEKDAYS,
    val selectedMonthDays: Set<Int> = DEFAULT_MONTH_DAYS
) {
    val isEveryDay: Boolean
        get() = when (mode) {
            PaymentScheduleMode.WEEKDAYS -> selectedWeekdays == ALL_WEEKDAYS
            PaymentScheduleMode.MONTH_DAYS -> selectedMonthDays.size == 31
        }

    fun isPaymentDay(dateKey: DateKey): Boolean = when (mode) {
        PaymentScheduleMode.WEEKDAYS -> DateUtils.isoWeekday(dateKey) in selectedWeekdays
        PaymentScheduleMode.MONTH_DAYS -> dateKey.day in selectedMonthDays
    }

    fun scheduledDaysCountInMonth(yearMonth: YearMonthKey): Int {
        val total = yearMonth.daysInMonth()
        var count = 0
        for (day in 1..total) {
            if (isPaymentDay(DateKey(yearMonth.year, yearMonth.month, day))) {
                count++
            }
        }
        return count
    }

    fun summarySpanish(): String = when (mode) {
        PaymentScheduleMode.WEEKDAYS -> when {
            selectedWeekdays.isEmpty() -> "Ningún día seleccionado"
            selectedWeekdays == ALL_WEEKDAYS -> "Todos los días"
            selectedWeekdays == MON_TO_FRI -> "Lunes a viernes"
            selectedWeekdays == MON_TO_SAT -> "Lunes a sábado"
            else -> selectedWeekdays.sorted().joinToString(", ") { shortWeekdayName(it) }
        }

        PaymentScheduleMode.MONTH_DAYS -> when {
            selectedMonthDays.isEmpty() -> "Ningún día seleccionado"
            selectedMonthDays.size == 31 -> "Todos los días del mes"
            selectedMonthDays.size <= 5 -> "Días ${selectedMonthDays.sorted().joinToString(", ")}"
            else -> "${selectedMonthDays.size} días del mes"
        }
    }

    companion object {
        val ALL_WEEKDAYS: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7)
        val MON_TO_FRI: Set<Int> = setOf(1, 2, 3, 4, 5)
        val MON_TO_SAT: Set<Int> = setOf(1, 2, 3, 4, 5, 6)
        val DEFAULT_MONTH_DAYS: Set<Int> = (1..31).toSet()
        val BIWEEKLY_MONTH_DAYS: Set<Int> = setOf(1, 15, 30)

        fun shortWeekdayName(isoDay: Int): String = when (isoDay) {
            1 -> "Lun"
            2 -> "Mar"
            3 -> "Mié"
            4 -> "Jue"
            5 -> "Vie"
            6 -> "Sáb"
            7 -> "Dom"
            else -> ""
        }

        fun initialLetter(isoDay: Int): String = when (isoDay) {
            1 -> "L"
            2 -> "M"
            3 -> "M"
            4 -> "J"
            5 -> "V"
            6 -> "S"
            7 -> "D"
            else -> ""
        }

        fun fullWeekdayName(isoDay: Int): String = when (isoDay) {
            1 -> "Lunes"
            2 -> "Martes"
            3 -> "Miércoles"
            4 -> "Jueves"
            5 -> "Viernes"
            6 -> "Sábado"
            7 -> "Domingo"
            else -> ""
        }
    }
}
