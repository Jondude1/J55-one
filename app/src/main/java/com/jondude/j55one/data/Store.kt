package com.jondude.j55one.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Every recording lives in its own folder: recordings/<id>/recording.json plus the audio.
 * Writes go to a temp file first and are renamed into place, so a crash never leaves half a file.
 */
class Store(private val root: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val recDir = File(root, "recordings").apply { mkdirs() }
    private val templatesFile = File(root, "templates.json")
    private val lock = Any()

    private val _recordings = MutableStateFlow<List<Recording>>(emptyList())
    val recordings: StateFlow<List<Recording>> = _recordings.asStateFlow()

    private val _custom = MutableStateFlow<List<Template>>(emptyList())
    val customTemplates: StateFlow<List<Template>> = _custom.asStateFlow()

    init { reload() }

    fun reload() = synchronized(lock) {
        val list = recDir.listFiles()?.mapNotNull { dir ->
            val f = File(dir, "recording.json")
            if (!f.exists()) null else runCatching { json.decodeFromString(Recording.serializer(), f.readText()) }.getOrNull()
        }.orEmpty()
        _recordings.value = list.sortedByDescending { it.startedAt }
        _custom.value = if (templatesFile.exists()) {
            runCatching { json.decodeFromString(ListSerializer(Template.serializer()), templatesFile.readText()) }.getOrDefault(emptyList())
        } else emptyList()
    }

    fun dir(id: String): File = File(recDir, id).apply { mkdirs() }
    fun audio(r: Recording): File = File(dir(r.id), r.audioFile)
    fun get(id: String): Recording? = _recordings.value.firstOrNull { it.id == id }

    fun newId(now: Long = System.currentTimeMillis()): String = "${now}-${UUID.randomUUID().toString().take(6)}"

    fun save(r: Recording) = synchronized(lock) {
        writeAtomic(File(dir(r.id), "recording.json"), json.encodeToString(Recording.serializer(), r))
        _recordings.value = (_recordings.value.filterNot { it.id == r.id } + r).sortedByDescending { it.startedAt }
    }

    /** Reads the newest copy and saves the change, so two writers never undo each other. */
    fun update(id: String, change: (Recording) -> Recording): Recording? = synchronized(lock) {
        val cur = get(id) ?: return null
        val next = change(cur)
        save(next)
        next
    }

    fun delete(id: String) = synchronized(lock) {
        File(recDir, id).deleteRecursively()
        _recordings.value = _recordings.value.filterNot { it.id == id }
    }

    fun saveTemplate(t: Template) = synchronized(lock) {
        val next = _custom.value.filterNot { it.id == t.id } + t.copy(builtIn = false)
        writeAtomic(templatesFile, json.encodeToString(ListSerializer(Template.serializer()), next))
        _custom.value = next
    }

    fun deleteTemplate(id: String) = synchronized(lock) {
        val next = _custom.value.filterNot { it.id == id }
        writeAtomic(templatesFile, json.encodeToString(ListSerializer(Template.serializer()), next))
        _custom.value = next
    }

    fun allTemplates(): List<Template> = Templates.builtIn + _custom.value
    fun template(id: String): Template = Templates.find(id, _custom.value)

    private fun writeAtomic(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }
}
