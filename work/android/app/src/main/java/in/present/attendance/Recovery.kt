package `in`.present.attendance

data class ReversibleEdit(val before: AppData,val after: AppData,val label: String)
fun recoverEdit(current: AppData,edit: ReversibleEdit): AppData {
    require(current==edit.after){"Newer changes have been made. Undo is no longer available."}
    return edit.before
}
fun importantEdit(before: AppData,after: AppData): String? = when {
    before.profile==null || before==after -> null
    before.curriculumKey!=after.curriculumKey -> "Semester changed"
    before.periods!=after.periods -> "Timetable updated"
    before.subjects!=after.subjects -> "Subjects updated"
    before.semesterDates!=after.semesterDates -> "Working days updated"
    before.daysOff!=after.daysOff -> "Day off updated"
    before.target!=after.target -> "Attendance target updated"
    else -> null
}
