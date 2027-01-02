package kr.dowadream.admin

import kr.dowadream.device.Device
import kr.dowadream.device.DeviceKeys
import kr.dowadream.device.DeviceMode
import kr.dowadream.device.DeviceReportRepository
import kr.dowadream.device.DeviceRepository
import kr.dowadream.hospital.HospitalRepository
import kr.dowadream.hospital.getOrNotFound
import kr.dowadream.waiting.WaitingStatus
import kr.dowadream.waiting.WaitingStatusRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Duration
import java.time.Instant

@Service
class HospitalPageService(
    private val adminService: AdminService,
    private val hospitalRepository: HospitalRepository,
    private val waitingStatusRepository: WaitingStatusRepository,
    private val deviceRepository: DeviceRepository,
    private val deviceReportRepository: DeviceReportRepository,
) {
    @Transactional(readOnly = true)
    fun page(hospitalId: Long, isSuper: Boolean): HospitalPageResponse {
        val h = hospitalRepository.getOrNotFound(hospitalId)
        val s = waitingStatusRepository.findByIdOrNull(hospitalId)
        val now = Instant.now()
        val alive = s?.overrideUntil?.isAfter(now) == true
        return HospitalPageResponse(
            hospital = adminService.hospitals(null, hospitalId).first(),
            overrideMinutes = if (alive) s?.overrideMinutes else null,
            overrideUntil = if (alive) s?.overrideUntil else null,
            waitingFactor = h.waitingFactor,
            consultBasis = h.consultBasisMethod?.let {
                ConsultBasis(ConsultMethod.valueOf(it), h.consultBasisCount, h.consultBasisFrom, h.consultBasisTo, h.consultUpdatedAt)
            },
            devices = deviceRepository.findByHospitalIdOrderById(hospitalId).map { view(it, now) },
            isSuper = isSuper,
        )
    }

    @Transactional
    fun setOverride(hospitalId: Long, req: OverrideRequest) {
        if (req.minutes != null && (req.minutes % 5 != 0 || req.holdMinutes !in setOf(30, 60, 120))) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "예상 시간은 5분 단위, 유지 시간은 30·60·120분 중에서 골라 주세요.")
        }
        val status = waitingStatusRepository.findByIdOrNull(hospitalId) ?: WaitingStatus(hospitalId = hospitalId)
        val now = Instant.now()
        status.overrideMinutes = req.minutes
        status.overrideSetAt = req.minutes?.let { now }
        status.overrideUntil = req.minutes?.let { now.plus(Duration.ofMinutes(req.holdMinutes.toLong())) }
        waitingStatusRepository.save(status)
    }

    @Transactional
    fun setWaitingFactor(hospitalId: Long, factor: Double) {
        val h = hospitalRepository.getOrNotFound(hospitalId)
        h.waitingFactor = Math.round(factor * 100) / 100.0
    }

    @Transactional
    fun createDevice(hospitalId: Long, roomName: String): DeviceCreatedResponse {
        hospitalRepository.getOrNotFound(hospitalId)
        val key = DeviceKeys.newKey()
        val id = DeviceKeys.nextId(hospitalId, deviceRepository.findByHospitalIdOrderById(hospitalId).map { it.id })
        val device = deviceRepository.save(Device(id = id, hospitalId = hospitalId, roomName = roomName.trim(), keyHash = DeviceKeys.hash(key)))
        return DeviceCreatedResponse(view(device, Instant.now()), key)
    }

    /** 장치를 찾음 (권한 확인은 컨트롤러에서 장치의 병원으로) */
    @Transactional(readOnly = true)
    fun device(deviceId: String): Device =
        deviceRepository.findByIdOrNull(deviceId) ?: throw deviceNotFound()

    private fun deviceNotFound() = ResponseStatusException(HttpStatus.NOT_FOUND, "장치를 찾지 못했어요.")

    // 바꿀 칸만 트랜잭션 안에서 고친다 (같은 때 온 장치 보고의 lastSeenAt 등을 덮어쓰지 않게)

    @Transactional
    fun rename(deviceId: String, roomName: String) {
        device(deviceId).roomName = roomName.trim()
    }

    @Transactional
    fun newKey(deviceId: String): DeviceKeyResponse {
        val key = DeviceKeys.newKey()
        device(deviceId).keyHash = DeviceKeys.hash(key)
        return DeviceKeyResponse(key)
    }

    @Transactional
    fun delete(deviceId: String) {
        // 보고 저장과 같은 줄을 먼저 잠가, 지우는 사이에 새 보고가 끼어들어 실패하지 않게
        val d = deviceRepository.findForUpdate(deviceId) ?: throw deviceNotFound()
        deviceReportRepository.deleteAllOfDevice(d.id)
        deviceRepository.delete(d)
    }

    @Transactional
    fun setMode(deviceId: String, mode: DeviceMode) {
        device(deviceId).mode = mode
    }

    private fun view(d: Device, now: Instant) = DeviceAdminView(
        id = d.id,
        roomName = d.roomName,
        mode = d.mode,
        online = d.isOnline(now),
        lastSeenAt = d.lastSeenAt,
        lastWaiting = deviceReportRepository.findTop10ByDeviceIdOrderByIdDesc(d.id).firstOrNull()?.peopleNow,
        fwVersion = d.fwVersion,
        lastRssi = d.lastRssi,
    )
}
