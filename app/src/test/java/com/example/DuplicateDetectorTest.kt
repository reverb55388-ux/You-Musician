package com.example

import com.example.data.import.DuplicateCheckResult
import com.example.data.import.DuplicateDetector
import com.example.data.model.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class DuplicateDetectorTest {

    private fun sampleTrack(
        id: Long = 1L,
        title: String = "Amazing Grace",
        artist: String = "Studio Choir",
        hash: String = "abc123",
        metaFp: String = "meta123",
        tgId: String? = null,
    ) = TrackEntity(
        id = id,
        title = title,
        artist = artist,
        album = "Sessions",
        category = "Worship",
        durationMs = 240_000L,
        uri = "content://media/$id",
        sourceType = "LOCAL",
        telegramFileId = tgId,
        contentHash = hash,
        metadataFingerprint = metaFp,
    )

    @Test
    fun `stream fingerprint is deterministic for identical bytes and size`() {
        val bytes = "you-musician-audio-frame".repeat(100).toByteArray()
        val fp1 = DuplicateDetector.computeStreamFingerprint(ByteArrayInputStream(bytes), bytes.size.toLong())
        val fp2 = DuplicateDetector.computeStreamFingerprint(ByteArrayInputStream(bytes), bytes.size.toLong())
        val fpDiffSize = DuplicateDetector.computeStreamFingerprint(ByteArrayInputStream(bytes), bytes.size.toLong() + 1L)

        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fpDiffSize)
    }

    @Test
    fun `metadata fingerprint normalizes punctuation feat and 3s bucket`() {
        val fp1 = DuplicateDetector.computeMetadataFingerprint("Grace (Official Audio)", "You Choir", 181_000L)
        val fp2 = DuplicateDetector.computeMetadataFingerprint("grace", "you choir", 182_000L)
        val fpDiff = DuplicateDetector.computeMetadataFingerprint("Grace", "You Choir", 210_000L)

        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fpDiff)
    }

    @Test
    fun `evaluate prioritizes telegram file unique id then file id then content hash then metadata`() {
        val existing = sampleTrack()
        assertTrue(
            DuplicateDetector.evaluate(
                contentHash = "h",
                metadataFingerprint = "m",
                telegramFileId = null,
                existingByHash = null,
                existingByTelegramId = null,
                existingByMetadata = null,
                telegramFileUniqueId = "AgAD_unique_1",
                existingByTelegramUniqueId = existing,
            ) is DuplicateCheckResult.TelegramFileDuplicate,
        )
        assertTrue(
            DuplicateDetector.evaluate("h", "m", "tg_1", null, existing, null)
                is DuplicateCheckResult.TelegramFileDuplicate,
        )
        assertTrue(
            DuplicateDetector.evaluate("h", "m", null, existing, null, null)
                is DuplicateCheckResult.ExactHashDuplicate,
        )
        assertTrue(
            DuplicateDetector.evaluate("h", "m", null, null, null, existing)
                is DuplicateCheckResult.MetadataDuplicate,
        )
        assertTrue(
            DuplicateDetector.evaluate("h", "m", null, null, null, null)
                is DuplicateCheckResult.Unique,
        )
    }

    @Test
    fun `findDuplicateGroups groups exact hashes and metadata matches`() {
        val t1 = sampleTrack(id = 1, hash = "same", metaFp = "m1")
        val t2 = sampleTrack(id = 2, hash = "same", metaFp = "m2")
        val t3 = sampleTrack(id = 3, hash = "h3", metaFp = "sameMeta")
        val t4 = sampleTrack(id = 4, hash = "h4", metaFp = "sameMeta")
        val t5 = sampleTrack(id = 5, hash = "unique", metaFp = "uniqueMeta")

        val groups = DuplicateDetector.findDuplicateGroups(listOf(t1, t2, t3, t4, t5))
        assertEquals(2, groups.size)
    }
}
