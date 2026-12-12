package com.techwadh.engine

data class SceneDescriptor(val id: String, val title: String, val schemaVersion: Int) {
    init { require(id.matches(Regex("[a-z][a-z0-9-]*")) && title.isNotBlank() && schemaVersion > 0) }
}

/** Engine-thread-owned independent scene; render snapshots should be immutable. */
interface Scene<out S> : AutoCloseable {
    val descriptor: SceneDescriptor
    fun reset(seed: Long)
    fun step(tick: Long, dtSeconds: Double)
    fun snapshot(): S
    override fun close()
}

class SceneRegistry<S>(entries: List<Pair<SceneDescriptor, () -> Scene<S>>>) {
    private val factories = entries.associateBy { it.first.id }
    init { require(factories.size == entries.size) { "Duplicate scene ID" } }
    val descriptors: List<SceneDescriptor> get() = factories.values.map { it.first }
    fun create(id: String): Scene<S> {
        val entry = requireNotNull(factories[id]) { "Unknown scene: $id" }
        val scene = entry.second()
        if (scene.descriptor != entry.first) {
            scene.close()
            error("Scene descriptor mismatch: $id")
        }
        return scene
    }
}
