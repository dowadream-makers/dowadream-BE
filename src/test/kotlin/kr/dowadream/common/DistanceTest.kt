package kr.dowadream.common

import kotlin.test.Test
import kotlin.test.assertEquals

class DistanceTest {
    @Test
    fun `같은 자리는 0m`() {
        assertEquals(0.0, distanceMeters(37.65, 127.05, 37.65, 127.05))
    }

    @Test
    fun `위도 1도는 약 111km`() {
        assertEquals(111_195.0, distanceMeters(37.0, 127.0, 38.0, 127.0), absoluteTolerance = 1.0)
    }
}
