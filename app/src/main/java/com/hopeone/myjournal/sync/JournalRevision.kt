package com.hopeone.myjournal.sync

import com.hopeone.myjournal.data.JournalEntry
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class RevisionPhoto(val id: String, val sha256: String)

internal data class JournalRevision(
    val id: String,
    val entryId: String,
    val parent: String?,
    val entry: JournalEntry?,
    val photos: List<RevisionPhoto>,
    val deletesPrimary: Boolean = entry == null,
) {
    // 삭제도 부모 버전을 가리키는 변경 이력이다. 파일과 이전 내용은 보존한다.
    fun encode(): String = JSONObject().apply {
        put("format", 1)
        put("id", id)
        put("entryId", entryId)
        put("parent", parent ?: JSONObject.NULL)
        put("entry", entry?.let {
            JSONObject().put("date", it.date.toEpochDay()).put("title", it.title).put("body", it.body)
                .put("created", it.createdAt.toEpochMilli()).put("updated", it.updatedAt.toEpochMilli())
        } ?: JSONObject.NULL)
        put("photos", JSONArray(photos.map { JSONObject().put("id", it.id).put("sha256", it.sha256) }))
        if (entry == null) put("deletesPrimary", deletesPrimary)
    }.toString()

    companion object {
        fun decode(payload: String): JournalRevision {
            val json = JSONObject(payload)
            require(json.getInt("format") == 1)
            val id = checkedUuid(json.getString("id"))
            val entryId = checkedUuid(json.getString("entryId"))
            val parent = if (json.isNull("parent")) null else checkedUuid(json.getString("parent"))
            val entry = json.optJSONObject("entry")?.let {
                JournalEntry(
                    entryId, LocalDate.ofEpochDay(it.getLong("date")), it.getString("title"), it.getString("body"),
                    Instant.ofEpochMilli(it.getLong("created")), Instant.ofEpochMilli(it.getLong("updated")),
                )
            }
            require(json.has("entry") && (entry != null || json.isNull("entry")))
            val attachments = json.getJSONArray("photos")
            val photos = List(attachments.length()) { index ->
                val photo = attachments.getJSONObject(index)
                RevisionPhoto(checkedUuid(photo.getString("id")), photo.getString("sha256").also {
                    require(it.matches(Regex("[a-f0-9]{64}")))
                })
            }
            require(photos.distinctBy { it.id }.size == photos.size && (entry != null || photos.isEmpty()))
            require(parent != id && (entry != null || parent != null))
            return JournalRevision(id, entryId, parent, entry, photos, entry == null &&
                json.optBoolean("deletesPrimary", true))
        }
    }
}

internal fun checkedUuid(value: String): String = value.also { require(UUID.fromString(it).toString() == it) }

internal fun stableUuid(value: String): String = UUID.nameUUIDFromBytes(value.toByteArray(Charsets.UTF_8)).toString()

internal data class RevisionDisplay(val entryId: String, val revision: JournalRevision, val conflict: Boolean)

// 부모가 있는 변경만 적용한다. 삭제와 수정이 엇갈리면 수정본을 충돌본으로 남긴다.
internal fun resolveRevisions(revisions: List<JournalRevision>): List<RevisionDisplay> {
    val byId = revisions.associateBy { it.id }
    require(byId.size == revisions.size && revisions.isNotEmpty())
    val logicalId = revisions.first().entryId
    val children = revisions.groupBy { it.parent }
    val roots = children[null].orEmpty()
    val visited = mutableSetOf<String>()
    val queue = ArrayDeque(roots)
    while (queue.isNotEmpty()) {
        val revision = queue.removeFirst()
        require(revision.entryId == logicalId && visited.add(revision.id))
        queue.addAll(children[revision.id].orEmpty())
    }
    require(visited.size == byId.size)
    val heads = revisions.filter { it.id !in children }.sortedBy { it.id }
    val primary = heads.firstOrNull { it.deletesPrimary }
        ?: heads.firstOrNull { it.entry != null }
    return heads.filter { it.entry != null }.map {
        val conflict = it != primary
        RevisionDisplay(if (conflict) stableUuid("conflict:${it.id}") else logicalId, it, conflict)
    }
}
