package pm.bam.gamedeals.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.isMacOnly
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository

/** The device feature switched on, computers included, with the user's devices, the Deals switch and seen ratings in memory. */
class FakeDeviceRatingsRepository(devices: Set<PlayDevice> = emptySet(), onlyWorking: Boolean = false) : DeviceRatingsRepository {

    val enabled = MutableStateFlow(true)
    val computers = MutableStateFlow(true)
    val devices = MutableStateFlow(devices)
    val onlyWorking = MutableStateFlow(onlyWorking)
    val answered = MutableStateFlow(devices.isNotEmpty())
    var known: Map<String, DeviceRatings> = emptyMap()

    override fun observeEnabled(): Flow<Boolean> = enabled
    override fun isEnabled(): Boolean = enabled.value
    override fun observeComputersOffered(): Flow<Boolean> = computers
    override fun areComputersOffered(): Boolean = computers.value
    override fun observeMyDevices(): Flow<Set<PlayDevice>> = devices
    override suspend fun getMyDevices(): Set<PlayDevice> = devices.value
    override fun observeDevicesAnswered(): Flow<Boolean> = answered
    override suspend fun setMyDevices(devices: Set<PlayDevice>) {
        this.devices.value = devices
        answered.value = true
    }

    override fun observeOnlyWorking(): Flow<Boolean> = onlyWorking
    override suspend fun setOnlyWorking(on: Boolean) {
        onlyWorking.value = on
    }

    override fun observeMacDealsOnly(): Flow<Boolean> =
        combine(enabled, onlyWorking, devices) { enabled, on, devices -> enabled && on && devices.isMacOnly() }.distinctUntilChanged()

    override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> = known.filterKeys { it in gameIds }
    override suspend fun getChecks(gameId: String): DeviceChecks? = null
}
