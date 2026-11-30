package com.uc.caffeine.data

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class CustomDrinkImageArchiveTest {
    private val reference = "/data/old-device/custom_drinks/image.jpg"

    @Test fun decodesTheOriginalBytesForAnExistingReference() {
        val bytes = byteArrayOf(0, 1, 2, -1)
        val archive = JSONObject().put(reference, Base64.getEncoder().encodeToString(bytes))
        assertArrayEquals(bytes, decodeArchivedImages(archive, setOf(reference)).getValue(reference))
    }

    @Test fun rejectsMalformedOrUnreferencedImages() {
        val malformed = JSONObject().put(reference, "not base64!")
        val unrelated = JSONObject().put("/some/other/file.jpg", "AA==")
        assertTrue(runCatching { decodeArchivedImages(malformed, setOf(reference)) }.isFailure)
        assertTrue(runCatching { decodeArchivedImages(unrelated, setOf(reference)) }.isFailure)
        assertTrue(runCatching { decodeArchivedImages(JSONObject().put(reference, ""), setOf(reference)) }.isFailure)
    }
}
