package nl.mpcjanssen.simpletask.usecase

import hirondelle.date4j.DateTime
import java.util.TimeZone

/**
 * Pure calculation of calendar reminder times, extracted from CalendarSync so it can
 * be unit tested without Android.
 */
object ReminderCalculation {
    /**
     * Compute how many minutes before the event the reminder must fire.
     *
     * Returns null when the reminder time is not strictly in the future, or when it is
     * not before the event. Android Reminders.MINUTES must be a positive count of
     * minutes before the event.
     */
    fun minutesBeforeEvent(
        eventDate: DateTime,
        reminderDays: Int,
        reminderMinutesOfDay: Int,
        zone: TimeZone
    ): Long? {
        val marginMinutes = reminderDays * 1440
        val timeOfDay = DateTime.forTimeOnly(
            reminderMinutesOfDay / 60, reminderMinutesOfDay % 60, 0, 0
        )

        var reminderDate = eventDate.minus(
            0, 0, 0, marginMinutes / 60, marginMinutes % 60, 0, 0,
            DateTime.DayOverflow.Spillover
        )
        reminderDate = reminderDate.plus(
            0, 0, 0, timeOfDay.hour, timeOfDay.minute, 0, 0,
            DateTime.DayOverflow.Spillover
        )

        if (!reminderDate.isInTheFuture(zone)) {
            return null
        }
        // date4j semantics: a.numSecondsFrom(b) == b - a. With the reminder earlier than
        // the event, reminderDate.numSecondsFrom(eventDate) is the positive seconds the
        // reminder fires before the event. Reminders.MINUTES must be that positive count.
        val secondsBefore = reminderDate.numSecondsFrom(eventDate)
        if (secondsBefore <= 0) {
            return null
        }
        return secondsBefore / 60
    }
}
