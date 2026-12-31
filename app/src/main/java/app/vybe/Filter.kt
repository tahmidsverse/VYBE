package app.vybe

/** Decides which audio files never belong in the music library. Files are only skipped, never touched. */
object Filter {
    private val messageName = Regex("""^(PTT|AUD)-\d{8}-WA\d+.*""", RegexOption.IGNORE_CASE)

    fun isMessageAudio(path: String, fileName: String): Boolean {
        val p = path.lowercase()
        return p.split('/').any { it.startsWith("whatsapp") || it.startsWith("com.whatsapp") } ||
            messageName.matches(fileName)
    }
}
