package rs.snoreguard.mvp

import java.io.InputStream
import java.io.ByteArrayOutputStream

/** Keep recovery times anchored to durable observations, not next launch. */
object SessionIntegrity {
    const val MAX_SESSION_MS = 48L * 60 * 60 * 1000
    const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    fun recoveredEnd(start: Long,lastUpdate: Long,lastMarker: Long): Long {
        val max = if (start > Long.MAX_VALUE-MAX_SESSION_MS) Long.MAX_VALUE else start+MAX_SESSION_MS
        return maxOf(start,lastUpdate,lastMarker).coerceAtMost(max)
    }
    fun readBackup(source: InputStream,limit: Int = MAX_BACKUP_BYTES): String {
        require(limit > 0)
        return source.use { input ->
            val out=ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            var total=0
            while (true) {
                val n=input.read(buffer)
                if(n < 0) break
                if(n == 0) continue
                require(n <= limit-total) { "Rezervna kopija je prevelika." }
                total+=n
                out.write(buffer,0,n)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }
}
