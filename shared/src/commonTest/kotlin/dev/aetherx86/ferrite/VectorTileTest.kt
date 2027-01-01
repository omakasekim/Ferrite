package dev.omakasekim.ferrite

import dev.omakasekim.ferrite.map.VectorTileReader
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class VectorTileTest {
    private fun varint(value: Long): ByteArray {
        val out = ArrayList<Byte>()
        var rest = value
        do {
            val low = (rest and 0x7F).toInt()
            rest = rest ushr 7
            out += (if (rest != 0L) low or 0x80 else low).toByte()
        } while (rest != 0L)
        return out.toByteArray()
    }

    private fun number(field: Int, value: Long) = varint(field * 8L) + varint(value)
    private fun block(field: Int, content: ByteArray) = varint(field * 8L + 2) + varint(content.size.toLong()) + content
    private fun packed(vararg values: Int) = values.fold(ByteArray(0)) { all, value -> all + varint(value.toLong()) }

    /** A point at (5, 7) called 서울역. */
    private val feature = block(2, packed(0, 0)) + number(3, 1) + block(4, packed(9, 10, 14))
    private val layer = block(1, "poi".encodeToByteArray()) + block(2, feature) + block(3, "name".encodeToByteArray()) +
        block(4, block(1, "서울역".encodeToByteArray())) + number(5, 4096)

    private fun assertReadsThePoint(tile: ByteArray) {
        val point = VectorTileReader.read(tile, setOf("poi")).single().features.single()
        assertEquals(mapOf("name" to "서울역"), point.tags)
        assertContentEquals(intArrayOf(5, 7), point.parts.single())
    }

    @Test
    fun aLayerIsReadWithItsNamesAndShapes() = assertReadsThePoint(block(3, layer))

    /** The format lets anyone add fields, which a reader has to pass over whatever they hold. */
    @Test
    fun unknownFieldsArePassedOver() {
        val long = ByteArray(300) { 0x22 }
        val unknown = block(9, long) + number(10, 1L shl 40) + varint(11 * 8L + 5) + ByteArray(4) + varint(12 * 8L + 1) + ByteArray(8)
        assertReadsThePoint(unknown + block(3, unknown + layer + unknown) + unknown)
    }

    @Test
    fun aDamagedTileEndsQuicklyAndWithoutGoingBack() {
        val started = TimeSource.Monotonic.markNow()
        // A length that is negative as a 32-bit number, and a command for 268 million points that are not there.
        val backwards = varint(3 * 8L + 2) + varint(0xFFFFFFF6L) + ByteArray(20)
        assertTrue(VectorTileReader.read(backwards, setOf("poi")).size <= 1)
        val command = (0x0FFFFFFF shl 3) or 2
        repeat(200) { assertEquals(1, VectorTileReader.decodeGeometry(intArrayOf(9, 10, 14, command)).size) }

        val random = Random(3)
        val tile = block(3, layer)
        repeat(20_000) {
            val damaged = tile.copyOf(random.nextInt(tile.size) + 1)
            repeat(random.nextInt(4)) { damaged[random.nextInt(damaged.size)] = random.nextInt().toByte() }
            VectorTileReader.read(damaged, setOf("poi"))
        }
        assertTrue(started.elapsedNow() < 20.seconds, "took ${started.elapsedNow()}")
    }
}
