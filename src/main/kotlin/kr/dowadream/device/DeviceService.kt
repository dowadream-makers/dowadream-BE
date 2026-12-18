package kr.dowadream.device

import kr.dowadream.hospital.HospitalRepository
import kr.dowadream.waiting.WaitingCalculator
import kr.dowadream.waiting.WaitingStatus
import kr.dowadream.waiting.WaitingStatusRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt

@Service
class DeviceService(
    private val deviceRepository: DeviceRepository,
    private val deviceReportRepository: DeviceReportRepository,
    private val hospitalRepository: HospitalRepository,
    private val waitingStatusRepository: WaitingStatusRepository,
) {
    @Transactional
    fun saveReport(deviceId: String, deviceKey: String, req: DeviceReportRequest): DeviceReportResponse {
        val device = deviceRepository.findByIdOrNull(deviceId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        if (!MessageDigest.isEqual(sha256Hex(deviceKey).toByteArray(), device.keyHash.lowercase().toByteArray())) {
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
        }
        if (req.deviceId != null && req.deviceId != deviceId) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "본문 deviceId가 주소의 장치 ID와 다릅니다.")
        }

        val now = Instant.now()
        device.lastSeenAt = now
        val status = waitingStatusRepository.findByIdOrNull(device.hospitalId)

        // 장치는 응답을 못 받으면 같은 보고를 다시 보낸다 → 같은 번호·같은 값이면 한 번만 저장
        if (req.seq != null && deviceReportRepository.findByDeviceIdAndSeq(deviceId, req.seq).any { sameReport(it, req) }) {
            return DeviceReportResponse(ok = true, duplicate = true, sensorWaiting = status?.sensorWaiting)
        }

        deviceReportRepository.save(
            DeviceReport(
                deviceId = deviceId,
                measuredAt = req.measuredAt ?: now.atOffset(ZoneOffset.UTC),
                measuredAtFromDevice = req.measuredAt != null,
                peopleNow = req.waiting,
                peopleAvg = req.avgWaiting,
                peopleMax = req.maxWaiting,
                dwellOver30s = req.waiting,
                receivedAt = now,
                seq = req.seq,
                samples = req.samples,
                people = req.people,
                inZone = req.inZone,
            ),
        )

        // 쌓였다가 늦게 온 보고(재전송)는 기록만 하고 '지금' 값은 바꾸지 않음
        if (req.measuredAt != null && Duration.between(req.measuredAt.toInstant(), now) > WaitingCalculator.SENSOR_FRESH) {
            return DeviceReportResponse(ok = true, duplicate = false, sensorWaiting = status?.sensorWaiting)
        }

        val hospital = hospitalRepository.findByIdOrNull(device.hospitalId)
            ?: return DeviceReportResponse(ok = true, duplicate = false, sensorWaiting = null)
        // 장치마다 자기 대기 구역을 센다고 보고, 최근 3분 안에 보고한 장치들의 평균을 더한다
        val since = now.minus(WaitingCalculator.SENSOR_FRESH).atOffset(ZoneOffset.UTC)
        val recentAvg = deviceReportRepository.averagePerDeviceSince(device.hospitalId, since, now.minus(WaitingCalculator.SENSOR_FRESH))
            .takeIf { it.isNotEmpty() }?.let(::combine) ?: req.avgWaiting
        val st = status ?: WaitingStatus(hospitalId = device.hospitalId)
        st.sensorWaiting = sensorWaiting(device.mode, req.avgWaiting, recentAvg, hospital.waitingFactor)
        st.sensorUpdatedAt = now
        waitingStatusRepository.save(st)
        return DeviceReportResponse(ok = true, duplicate = false, sensorWaiting = st.sensorWaiting)
    }

    /** 시연 병원 장치만 공개 (홈 화면 실시간 카드). 실제 병원 장치는 404 */
    @Transactional(readOnly = true)
    fun status(deviceId: String): DeviceLiveResponse {
        val device = deviceRepository.findByIdOrNull(deviceId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
        val hospital = hospitalRepository.findByIdOrNull(device.hospitalId)
        if (hospital == null || !hospital.isDemo) throw ResponseStatusException(HttpStatus.NOT_FOUND)
        val now = Instant.now()
        return DeviceLiveResponse(
            deviceId = device.id,
            mode = device.mode,
            hospitalId = hospital.id!!,
            hospitalName = hospital.name,
            lastSeenAt = device.lastSeenAt,
            online = device.lastSeenAt?.let { Duration.between(it, now) <= WaitingCalculator.SENSOR_FRESH } ?: false,
            recent = deviceReportRepository.findTop10ByDeviceIdOrderByIdDesc(deviceId).map {
                DeviceReportView(it.seq, it.measuredAt, it.receivedAt, it.peopleAvg, it.peopleMax, it.peopleNow, it.inZone, it.people, it.samples)
            },
        )
    }

    private fun sameReport(r: DeviceReport, req: DeviceReportRequest): Boolean =
        r.peopleAvg == req.avgWaiting && r.peopleMax == req.maxWaiting && r.peopleNow == req.waiting &&
            r.samples == req.samples && r.people == req.people && r.inZone == req.inZone &&
            (req.measuredAt == null || r.measuredAt.toInstant() == req.measuredAt.toInstant())

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        /** 켜진 장치들의 최근 평균 인원 합 */
        fun combine(perDeviceAvg: List<Double>): Double = perDeviceAvg.sum()

        /** 병원 센서 대기 인원. DEMO는 방금 값 그대로, NORMAL은 최근 3분 평균 × 보정계수 */
        fun sensorWaiting(mode: DeviceMode, latestAvg: Double, recentAvg: Double, waitingFactor: Double): Int = when (mode) {
            DeviceMode.DEMO -> latestAvg.roundToInt()
            DeviceMode.NORMAL -> WaitingCalculator.sensorPeople(recentAvg, waitingFactor)
        }
    }
}
