package `in`.present.attendance

import java.time.LocalDate
import java.time.LocalTime

fun endMinute(period: Period) = LocalTime.parse(period.time).toSecondOfDay()/60 + period.minutes
fun periodRange(period: Period): String = if(period.time == "—") "Previous record" else
    "${period.time}–${LocalTime.parse(period.time).plusMinutes(period.minutes.toLong())}"

fun weeklyOccurs(period: Period,date: LocalDate): Boolean {
    val start=LocalDate.parse(period.start)
    if(date<start || date.dayOfWeek.value>=6 || date.dayOfWeek.value!=period.weekday)return false
    val anchor=start.minusDays((start.dayOfWeek.value-1).toLong())
    val week=date.minusDays((date.dayOfWeek.value-1).toLong())
    return java.time.temporal.ChronoUnit.WEEKS.between(anchor,week)%period.everyWeeks==0L
}
fun overlaps(a: Period, b: Period): Boolean {
    if(a.id==b.id)return false
    val sameDate=when {
        a.once.isNotEmpty() && b.once.isNotEmpty() -> a.once==b.once
        a.once.isNotEmpty() -> weeklyOccurs(b,LocalDate.parse(a.once))
        b.once.isNotEmpty() -> weeklyOccurs(a,LocalDate.parse(b.once))
        else -> {
            val start=maxOf(LocalDate.parse(a.start),LocalDate.parse(b.start))
            (0L..13L).any { weeklyOccurs(a,start.plusDays(it)) && weeklyOccurs(b,start.plusDays(it)) }
        }
    }
    return sameDate && LocalTime.parse(a.time).toSecondOfDay()/60<endMinute(b) && LocalTime.parse(b.time).toSecondOfDay()/60<endMinute(a)
}

fun consecutivePeriods(first: Period, count: Int): List<Period> {
    require(count in 1..3 && first.minutes in 15..180)
    val start = LocalTime.parse(first.time).toSecondOfDay()/60
    require(start + first.minutes*count < 24*60) { "Periods must finish before midnight." }
    return (0 until count).map { index -> first.copy(
        id=if(index==0) first.id else java.util.UUID.randomUUID().toString(),
        time=LocalTime.of((start+index*first.minutes)/60,(start+index*first.minutes)%60).toString()
    ) }
}

fun copySchedule(data: AppData, source: List<Period>, weekdays: Set<Int>, from: LocalDate): List<Period> {
    require(inSemester(data,from)) { "Choose an effective date within the semester working days." }
    require(weekdays.isNotEmpty() && weekdays.all { it in 1..5 })
    val copies = weekdays.sorted().flatMap { day -> source.map { it.copy(id=java.util.UUID.randomUUID().toString(),weekday=day,start=from.toString(),once="") } }
    require(copies.none { copy -> data.periods.any { overlaps(copy,it) } || copies.any { overlaps(copy,it) } }) { "A destination has an overlapping period. Choose another day or edit its schedule first." }
    require(data.periods.size+copies.size <= 2000)
    return copies
}

fun dayPeriods(data: AppData, date: LocalDate): List<Period> {
    if(date.toString() in data.daysOff) return emptyList()
    val regular=periodsOn(data,date)
    val historical=data.entries.filter { it.date==date.toString() && regular.none { p -> it.key=="$date/${p.id}" && it.status!="unmarked" } }
        .map { Period(id=it.key.substringAfter('/'),subject=it.subject,time=it.time.ifEmpty { "—" },once=date.toString()) }
    return (regular+historical).sortedBy { p -> data.entries.find { it.key=="$date/${p.id}" }?.time?.ifEmpty { p.time } ?: p.time }
}

fun markUnmarkedPresent(data: AppData, date: LocalDate): List<Entry> {
    require(date <= LocalDate.now() && inSemester(data,date) && date.toString() !in data.daysOff)
    return dayPeriods(data,date).filter { p -> data.entries.none { it.key=="$date/${p.id}" && it.status!="unmarked" } }
        .map { Entry("$date/${it.id}",it.subject,date.toString(),"present",it.time) }
}

fun undoBulkMark(data: AppData, added: List<Entry>, curriculumKey: String = data.curriculumKey): AppData =
    if(data.curriculumKey==curriculumKey) data.copy(entries=data.entries.filterNot { it in added })
    else data.copy(archives=data.archives.map { if(it.key==curriculumKey) it.copy(entries=it.entries.filterNot { entry -> entry in added }) else it })
