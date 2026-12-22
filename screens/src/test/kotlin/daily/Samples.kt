package daily

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Moment
import org.junit.rules.ExternalResource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Tuesday 10 March 2026, half past nine in the morning. */
val NOW = Moment(Instant.parse("2026-03-10T09:30:00Z"), ZoneId.of("Europe/London"))
val TODAY: LocalDate = NOW.date

val HOME = Project("home", "Home", NOW.instant)
val WORK = Project("work", "Website relaunch", NOW.instant)

fun task(
    id: String, title: String, due: LocalDate? = null, time: LocalTime? = null, priority: Priority = Priority.NONE,
    project: Project? = null, notes: String = "", done: Instant? = null,
) = Task(id, TaskFields(title, notes, due, time, priority, project?.id), NOW.instant, NOW.instant, completedAt = done)

/** A believable week: two overdue, three today, some later, some undated and some finished. The passport photos are on it twice. */
val WEEK = listOf(
    task("o1", "Renew the car insurance", TODAY.minusDays(3), priority = Priority.HIGH, project = HOME),
    task("o2", "Send Priya the signed contract", TODAY, LocalTime.of(9, 0), project = WORK),
    task("t1", "Call the dentist about Thursday", TODAY, LocalTime.of(11, 0)),
    task("t2", "Review homepage copy with the design team before it goes to the printers", TODAY, LocalTime.of(15, 30), Priority.HIGH, WORK),
    task("t3", "Order groceries", TODAY),
    task("u1", "Book train to Leeds", TODAY.plusDays(1), priority = Priority.MEDIUM),
    task("u2", "Water the plants", TODAY.plusDays(2), project = HOME),
    task("u3", "Write the launch announcement", TODAY.plusDays(6), project = WORK),
    task("u4", "Passport photos", TODAY.plusDays(40)),
    task("n1", "Fix the squeaky door", project = HOME, priority = Priority.LOW),
    task("n2", "Pasport photos"),
    task("c1", "Pay the electricity bill", TODAY, project = HOME, done = NOW.instant.minusSeconds(3600)),
    task("c2", "Reply to Sam", done = NOW.instant.minusSeconds(7200)),
    task("c3", "Order printer paper", TODAY.minusDays(2), project = WORK, done = NOW.instant.minusSeconds(200_000)),
)

fun weekStore(tasks: List<Task> = WEEK) = FakeStore(tasks, listOf(HOME, WORK))

/** Dates and times read the same on every computer. */
class BritishEnglish : ExternalResource() {
    private val before = Locale.getDefault()
    override fun before() = Locale.setDefault(Locale.UK)
    override fun after() = Locale.setDefault(before)
}
