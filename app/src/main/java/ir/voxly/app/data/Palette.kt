package ir.voxly.app.data

/** The accent colours, as ARGB, shared by the app and the floating microphone. */
enum class Palette(val title: String, val main: Long, val second: Long, val buttonStart: Long, val buttonEnd: Long) {
    Violet("Violet", 0xFF7C6CFF, 0xFF35D0E5, 0xFF6A5AF0, 0xFFC24BB4),
    Ocean("Ocean", 0xFF2563EB, 0xFF38BDF8, 0xFF2563EB, 0xFF0EA5E9),
    Sunset("Sunset", 0xFFE8618C, 0xFFFFB454, 0xFFD6456F, 0xFFD97A24),
    Forest("Forest", 0xFF1FA971, 0xFFA8E05F, 0xFF147A5C, 0xFF4E8F2A),
    Gold("Gold", 0xFFC89B2B, 0xFFFFE08A, 0xFF9C7416, 0xFFB45A2A);

    companion object {
        fun of(name: String) = entries.find { it.name.equals(name, ignoreCase = true) } ?: Ocean
    }
}
