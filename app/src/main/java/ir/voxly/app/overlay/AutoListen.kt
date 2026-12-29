package ir.voxly.app.overlay

enum class Auto { Start, Stop, Keep }

/** What hands-free typing does next. Ported in web/public/logic.js, where it is tested. */
fun autoAction(
    auto: Boolean, keyboard: Boolean, editable: Boolean, password: Boolean,
    paused: Boolean, running: Boolean, sameField: Boolean,
): Auto {
    if (!auto) return Auto.Keep
    val wanted = keyboard && editable && !password
    return when {
        running -> if (wanted && sameField) Auto.Keep else Auto.Stop
        wanted && !paused -> Auto.Start
        else -> Auto.Keep
    }
}
