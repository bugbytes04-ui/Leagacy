package com.example.secureapp.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dates are STORED as ISO "yyyy-MM-dd" (so range filtering keeps working)
 * but DISPLAYED / ENTERED in the Indian format "dd-MM-yyyy".
 */
object DateUtils {

    private val isoFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val indianFormat get() = SimpleDateFormat("dd-MM-yyyy", Locale.US)
    private val dayLabelFormat get() = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val fullFormat get() = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())

    /** Today's date in ISO form (for storage). */
    fun today(): String = isoFormat.format(Date())

    /** N days ago in ISO form (0 = today). */
    fun isoDaysAgo(n: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -n)
        return isoFormat.format(cal.time)
    }

    /** Yesterday's date in ISO form. */
    fun yesterday(): String = isoDaysAgo(1)

    /** ISO → short chart label "09 Dec". */
    fun dayLabel(isoDate: String): String {
        return try {
            val parsed = isoFormat.parse(isoDate)
            if (parsed == null) isoDate else dayLabelFormat.format(parsed)
        } catch (e: Exception) {
            isoDate
        }
    }

    /** Today's date for the header chip: "Tue, 09 Dec 2026". */
    fun fullDate(): String = fullFormat.format(Date())

    /** ISO storage date → Indian display "dd-MM-yyyy". */
    fun display(isoDate: String): String {
        return try {
            val parsed = isoFormat.parse(isoDate)
            if (parsed == null) isoDate else indianFormat.format(parsed)
        } catch (e: Exception) {
            isoDate
        }
    }

    /** Indian input "dd-MM-yyyy" → ISO for storage/comparison; null when invalid. */
    fun toIso(indianDate: String): String? {
        if (!Regex("""\d{2}-\d{2}-\d{4}""").matches(indianDate)) return null
        return try {
            val parsed = indianFormat.apply { isLenient = false }.parse(indianDate) ?: return null
            isoFormat.format(parsed)
        } catch (e: Exception) {
            null
        }
    }

    fun isValidIndianDate(value: String): Boolean = toIso(value) != null
}
