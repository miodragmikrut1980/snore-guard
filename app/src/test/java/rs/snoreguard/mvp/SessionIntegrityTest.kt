package rs.snoreguard.mvp

import org.junit.Assert.*
import org.junit.Test

class SessionIntegrityTest {
    @Test fun recoveryUsesLastObservedTimeNotNextLaunch() {
        assertEquals(9000L,SessionIntegrity.recoveredEnd(1000,8000,9000))
        assertEquals(1000L,SessionIntegrity.recoveredEnd(1000,500,700))
        assertEquals(1000L+SessionIntegrity.MAX_SESSION_MS,
            SessionIntegrity.recoveredEnd(1000,Long.MAX_VALUE,9000))
    }
    @Test fun backupReadUsesUtf8ByteLimit() {
        val raw="čćš".toByteArray(Charsets.UTF_8)
        assertEquals("čćš",SessionIntegrity.readBackup(raw.inputStream(),raw.size))
        try {
            SessionIntegrity.readBackup(raw.inputStream(),raw.size-1)
            fail("Oversized input accepted")
        } catch (_:IllegalArgumentException) {}
    }
}
