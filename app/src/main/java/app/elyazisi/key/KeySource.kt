package app.elyazisi.key

interface KeySource {
    fun load(): String?
    fun save(key: String)
    fun clear()
}
