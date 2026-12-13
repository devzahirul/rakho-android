package app.rakho.data

import app.rakho.domain.model.SourceId
import app.rakho.domain.model.SourceInfo

/** Selected media. URIs and file names stay local; they never enter logs or diagnostics. */
class SourceRepository(private val db: RakhoDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.sources()

    suspend fun save(info: SourceInfo, uri: String, displayName: String?, mimeType: String?, grant: GrantState) {
        dao.upsert(SourceEntity(info.id.value, uri, displayName, mimeType, info.durationUs, info.width, info.height,
            info.rotationDegrees, info.hasVideo, info.hasAudio, info.videoMime, info.audioMime, info.isHdr, info.sizeBytes,
            info.contentDigest, grant, addedAtMs = clock()))
    }

    suspend fun get(id: SourceId): SourceEntity? = dao.get(id.value)

    suspend fun infos(ids: Collection<SourceId>): Map<SourceId, SourceInfo> =
        dao.getAll(ids.map { it.value }).associate { SourceId(it.id) to it.toInfo() }

    suspend fun entities(ids: Collection<SourceId>): List<SourceEntity> = dao.getAll(ids.map { it.value })

    suspend fun setGrant(id: SourceId, grant: GrantState) = dao.setGrant(id.value, grant)

    suspend fun setDigest(id: SourceId, digest: String) = dao.setDigest(id.value, digest)
}

fun SourceEntity.toInfo() = SourceInfo(SourceId(id), durationUs, width, height, rotationDegrees, hasVideo, hasAudio,
    videoMime, audioMime, isHdr, sizeBytes, contentDigest)
