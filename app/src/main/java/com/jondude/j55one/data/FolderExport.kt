package com.jondude.j55one.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Saves finished notes as Markdown in a folder you picked in Files, such as your Obsidian vault.
 * A new summary rewrites the same note instead of making another.
 */
object FolderExport {
    fun save(ctx: Context, store: Store, id: String): Uri? {
        val tree = Prefs.exportFolder.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return null
        val r = store.get(id) ?: return null
        if (r.segments.isEmpty()) return null
        val md = Exporter.markdown(r, store.template(r.summary?.template ?: r.template).name, frontMatter = true)
        val resolver = ctx.contentResolver
        val existing = r.exportedUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (existing != null) {
            val ok = runCatching { resolver.openOutputStream(existing, "wt")!!.use { it.write(md.toByteArray()) } }.isSuccess
            if (ok) return existing
        }
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = Exporter.vaultFileName(r).removeSuffix(".md")
        val doc = DocumentsContract.createDocument(resolver, parent, "text/markdown", name) ?: return null
        resolver.openOutputStream(doc, "wt")!!.use { it.write(md.toByteArray()) }
        store.update(id) { it.copy(exportedUri = doc.toString()) }
        return doc
    }
}
