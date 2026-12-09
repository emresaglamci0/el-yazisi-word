package app.elyazisi.work

fun dueForNotice(projects: List<Project>, now: Long): List<Project> =
    projects.filter { it.notifiedAt == null && it.expiresWithinDay(now) }
