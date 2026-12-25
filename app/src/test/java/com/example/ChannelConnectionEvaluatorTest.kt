package com.example

import com.example.network.ChannelConnectionEvaluator
import com.example.network.ChannelStatusDto
import com.example.network.VerificationCheckDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelConnectionEvaluatorTest {

    @Test
    fun `never marks connected when verification object is missing`() {
        val status = ChannelStatusDto(connected = true, verification = null)
        val result = ChannelConnectionEvaluator.evaluate(status)
        assertTrue(result is ChannelConnectionEvaluator.Evaluation.Unverified)
    }

    @Test
    fun `never marks connected when bot is not channel admin`() {
        val status = ChannelStatusDto(
            connected = true,
            verification = VerificationCheckDto(
                verified = false,
                botOk = true,
                channelOk = true,
                botIsAdmin = false,
                botMemberStatus = "left",
                errors = listOf("Bot status is left. Add as Administrator."),
            ),
        )
        val result = ChannelConnectionEvaluator.evaluate(status)
        assertTrue(result is ChannelConnectionEvaluator.Evaluation.Unverified)
        assertTrue((result as ChannelConnectionEvaluator.Evaluation.Unverified).reason.contains("Administrator"))
    }

    @Test
    fun `marks connected only when backend connected and live verification passed`() {
        val status = ChannelStatusDto(
            connected = true,
            verification = VerificationCheckDto(
                verified = true,
                botOk = true,
                channelOk = true,
                botIsAdmin = true,
                botMemberStatus = "administrator",
            ),
        )
        val result = ChannelConnectionEvaluator.evaluate(status)
        assertTrue(result is ChannelConnectionEvaluator.Evaluation.Verified)
    }

    @Test
    fun `normalizes batch import JSON array and rejects invalid payloads`() {
        val wrapped = ChannelConnectionEvaluator.normalizeBatchImportJson("""[{"fileId":"abc"}]""").getOrThrow()
        assertEquals("""{"items":[{"fileId":"abc"}]}""", wrapped)

        val existingObj = ChannelConnectionEvaluator.normalizeBatchImportJson("""{"items":[{"fileId":"abc"}]}""").getOrThrow()
        assertEquals("""{"items":[{"fileId":"abc"}]}""", existingObj)

        assertTrue(ChannelConnectionEvaluator.normalizeBatchImportJson("not json").isFailure)
        assertTrue(ChannelConnectionEvaluator.normalizeBatchImportJson("""{"foo":[]}""").isFailure)
        assertTrue(ChannelConnectionEvaluator.normalizeBatchImportJson("   ").isFailure)
    }
}
