package com.rietakamine.ballpensaexam.data.sync

/** Plain copies of subjects and exams (with their keys), the shape stored in the cloud. */

data class KeyRowSnap(val q: Int, val mask: Int, val points: Double?, val other: Double?, val attempt: Double?)

data class KeySetSnap(val name: String, val versionIndex: Int?, val position: Int, val rows: List<KeyRowSnap>)

data class SubjectSnap(val syncId: String, val name: String, val createdAt: Long) {
    fun fingerprint(): String = Hashing.sha256("S\u0001$name\u0001$createdAt")

    fun toMap(): Map<String, Any?> = mapOf("name" to name, "createdAt" to createdAt, "updatedAt" to System.currentTimeMillis())

    companion object {
        fun fromMap(id: String, m: Map<String, Any?>): SubjectSnap? {
            val name = m["name"] as? String ?: return null
            return SubjectSnap(id, name, (m["createdAt"] as? Number)?.toLong() ?: 0L)
        }
    }
}

data class ExamSnap(
    val syncId: String,
    val name: String,
    /** TemplateType name. */
    val template: String,
    val questionCount: Int,
    val floorAtZero: Boolean,
    val createdAt: Long,
    val subjectSyncId: String?,
    val customChoices: Int?,
    val customIdDigits: Int?,
    val customIdMinDigits: Int?,
    val customKeyVersions: Int?,
    val customRowsPerBlock: Int?,
    val keySets: List<KeySetSnap>,
) {
    fun fingerprint(): String {
        val sb = StringBuilder()
        val sep = '\u0001'
        sb.append("E").append(sep).append(name).append(sep).append(template).append(sep).append(questionCount)
            .append(sep).append(floorAtZero).append(sep).append(createdAt).append(sep).append(subjectSyncId)
            .append(sep).append(customChoices).append(sep).append(customIdDigits).append(sep).append(customIdMinDigits)
            .append(sep).append(customKeyVersions).append(sep).append(customRowsPerBlock)
        for (k in keySets.sortedWith(compareBy({ it.position }, { it.name }))) {
            sb.append('\n').append("K").append(sep).append(k.name).append(sep).append(k.versionIndex).append(sep).append(k.position)
            for (r in k.rows.sortedBy { it.q }) {
                sb.append('\n').append("r").append(sep).append(r.q).append(sep).append(r.mask).append(sep)
                    .append(r.points).append(sep).append(r.other).append(sep).append(r.attempt)
            }
        }
        return Hashing.sha256(sb.toString())
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "name" to name,
        "template" to template,
        "questionCount" to questionCount,
        "floorAtZero" to floorAtZero,
        "createdAt" to createdAt,
        "subjectSyncId" to subjectSyncId,
        "customChoices" to customChoices,
        "customIdDigits" to customIdDigits,
        "customIdMinDigits" to customIdMinDigits,
        "customKeyVersions" to customKeyVersions,
        "customRowsPerBlock" to customRowsPerBlock,
        "keySets" to keySets.map { k ->
            mapOf(
                "name" to k.name,
                "versionIndex" to k.versionIndex,
                "position" to k.position,
                "rows" to k.rows.map { r ->
                    mapOf("q" to r.q, "mask" to r.mask, "points" to r.points, "other" to r.other, "attempt" to r.attempt)
                },
            )
        },
        "updatedAt" to System.currentTimeMillis(),
    )

    companion object {
        private fun Any?.int() = (this as? Number)?.toInt()
        private fun Any?.dbl() = (this as? Number)?.toDouble()

        @Suppress("UNCHECKED_CAST")
        fun fromMap(id: String, m: Map<String, Any?>): ExamSnap? {
            val name = m["name"] as? String ?: return null
            val template = m["template"] as? String ?: return null
            val questionCount = m["questionCount"].int() ?: return null
            val keySets = (m["keySets"] as? List<Map<String, Any?>>).orEmpty().map { k ->
                KeySetSnap(
                    name = k["name"] as? String ?: "Key",
                    versionIndex = k["versionIndex"].int(),
                    position = k["position"].int() ?: 0,
                    rows = (k["rows"] as? List<Map<String, Any?>>).orEmpty().mapNotNull { r ->
                        val q = r["q"].int() ?: return@mapNotNull null
                        KeyRowSnap(q, r["mask"].int() ?: 0, r["points"].dbl(), r["other"].dbl(), r["attempt"].dbl())
                    },
                )
            }
            return ExamSnap(
                syncId = id,
                name = name,
                template = template,
                questionCount = questionCount,
                floorAtZero = m["floorAtZero"] as? Boolean ?: false,
                createdAt = (m["createdAt"] as? Number)?.toLong() ?: 0L,
                subjectSyncId = m["subjectSyncId"] as? String,
                customChoices = m["customChoices"].int(),
                customIdDigits = m["customIdDigits"].int(),
                customIdMinDigits = m["customIdMinDigits"].int(),
                customKeyVersions = m["customKeyVersions"].int(),
                customRowsPerBlock = m["customRowsPerBlock"].int(),
                keySets = keySets,
            )
        }
    }
}
