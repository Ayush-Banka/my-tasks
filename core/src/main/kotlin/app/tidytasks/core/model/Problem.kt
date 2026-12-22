package app.tidytasks.core.model

/**
 * A failure the app can explain. [message] is written for the person using the app and never contains
 * task text, so it is safe to show and safe if it ever reaches a log.
 */
class Problem(val kind: Kind, override val message: String = kind.message, cause: Throwable? = null) : Exception(message, cause) {
    enum class Kind(val message: String) {
        INVALID("Check the task and try again."),
        NO_SPACE("Your phone is out of space, so nothing was saved. Free some space and try again."),
        CONFLICT("This task changed since you opened it, so nothing was saved. Close it, open it again and retry."),
        CORRUPT("The task file could not be read. It has been left untouched on your phone."),
        NEWER_DATA("Your tasks were saved by a newer version of this app. Update the app to open them. Nothing was changed."),
        STORAGE("Your phone could not save that. Nothing was changed. Try again."),
    }
}
