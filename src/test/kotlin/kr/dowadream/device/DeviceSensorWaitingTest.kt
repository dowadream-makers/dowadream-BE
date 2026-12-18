package kr.dowadream.device

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeviceSensorWaitingTest {
    @Test
    fun `DEMO는 방금 온 평균을 반올림해 그대로`() {
        assertEquals(2, DeviceService.sensorWaiting(DeviceMode.DEMO, latestAvg = 1.5, recentAvg = 0.2, waitingFactor = 0.8))
        assertEquals(1, DeviceService.sensorWaiting(DeviceMode.DEMO, latestAvg = 1.4, recentAvg = 9.0, waitingFactor = 0.8))
        assertEquals(0, DeviceService.sensorWaiting(DeviceMode.DEMO, latestAvg = 0.0, recentAvg = 3.0, waitingFactor = 1.0))
    }

    @Test
    fun `NORMAL은 최근 3분 평균 곱하기 보정계수`() {
        assertEquals(3, DeviceService.sensorWaiting(DeviceMode.NORMAL, latestAvg = 9.0, recentAvg = 3.6, waitingFactor = 0.8))
        assertEquals(4, DeviceService.sensorWaiting(DeviceMode.NORMAL, latestAvg = 0.0, recentAvg = 3.6, waitingFactor = 1.0))
    }

    @Test
    fun `장치 여러 대는 장치별 평균을 더한다`() {
        assertEquals(3.5, DeviceService.combine(listOf(1.5, 2.0)))
        assertEquals(3, DeviceService.sensorWaiting(DeviceMode.NORMAL, latestAvg = 1.5, recentAvg = DeviceService.combine(listOf(1.5, 2.0)), waitingFactor = 0.8))
    }

    @Test
    fun `켜진 장치가 없으면 0`() {
        assertEquals(0.0, DeviceService.combine(emptyList()))
    }
}
