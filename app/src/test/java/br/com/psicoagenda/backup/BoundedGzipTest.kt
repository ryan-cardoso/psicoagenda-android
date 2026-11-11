package br.com.psicoagenda.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class BoundedGzipTest {
    @Test fun roundTrip() {
        val data = "ficticio".repeat(1000).toByteArray()
        assertArrayEquals(data, BoundedGzip.decompress(BoundedGzip.compress(data,10000,10000),10000,10000))
    }
    @Test(expected=IllegalArgumentException::class)
    fun refusesZipBomb() {
        val data = "ficticio".repeat(1000).toByteArray()
        BoundedGzip.decompress(BoundedGzip.compress(data,10000,10000),10000,5)
    }
}
