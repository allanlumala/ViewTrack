package com.example.ui

import android.content.Context
import com.example.data.local.AlertEventEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.GeofenceDeviceStateEntity
import com.example.data.local.GeofenceEntity
import com.example.data.local.PositionEntity
import com.example.data.local.ViewTrackRepository
import com.example.data.remote.TraccarApi
import com.example.domain.TrackingMath
import com.example.model.AlertEventType
import com.example.model.ParsedGeofenceArea
import com.example.model.TraccarDevice
import com.example.model.TraccarEvent
import com.example.model.TraccarGeofence
import com.example.model.TraccarPosition
import com.example.util.NotificationHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class TelemetrySyncEngine(
    private val context: Context,
    private val repository: ViewTrackRepository,
    private val traccarApi: TraccarApi,
    private val onFeedback: (String) -> Unit
) {
    private val dedupeMap = ConcurrentHashMap<String, Long>()
    @Volatile
    var hasInitialSync = false

    fun reset() {
        hasInitialSync = false
        dedupeMap.clear()
    }

    fun markDedupe(key: String) {
        dedupeMap[key] = System.currentTimeMillis()
    }

    private fun shouldEmitEvent(key: String, cooldownMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val prev = dedupeMap[key]
        if (prev != null && now - prev < cooldownMs) return false
        dedupeMap[key] = now
        if (dedupeMap.size > 300) {
            val cutoff = now - 120_000L
            dedupeMap.entries.removeIf { it.value < cutoff }
        }
        return true
    }

    suspend fun emitRealtimeAlert(alert: AlertEventEntity, notifyTitle: String? = null) {
        repository.insertAlert(alert)
        onFeedback("${alert.eventType.label}: ${alert.message}")
        if (!notifyTitle.isNullOrBlank()) {
            NotificationHelper.postAlertNotification(context, notifyTitle, alert.message)
        }
    }

    suspend fun syncOnce(baseUrl: String, basicAuth: String?, syncGeofences: Boolean) = coroutineScope {
        val devicesDeferred = async { traccarApi.getDevices(baseUrl, basicAuth) }
        val positionsDeferred = async { traccarApi.getLatestPositions(baseUrl, basicAuth) }
        val remoteDevices = devicesDeferred.await()
        val remotePositions = positionsDeferred.await()

        val remoteIdSet = remoteDevices.map { it.id }.toSet()
        val existingBeforeSync = repository.getAllDevices()
        val removedDevices = existingBeforeSync.filter { it.id !in remoteIdSet }

        if (removedDevices.isNotEmpty()) {
            val keptDevices = existingBeforeSync.filter { it.id in remoteIdSet }
            repository.replaceAllDevices(keptDevices)
            val now = System.currentTimeMillis()
            for (removed in removedDevices) {
                emitRealtimeAlert(
                    alert = AlertEventEntity(
                        deviceId = removed.id,
                        deviceName = removed.name,
                        geofenceId = null,
                        geofenceName = null,
                        eventType = AlertEventType.DEVICE_REMOVED,
                        message = "${removed.name} was deleted from Traccar",
                        latitude = if (removed.latitude != 0.0) removed.latitude else null,
                        longitude = if (removed.longitude != 0.0) removed.longitude else null,
                        timestampMs = now,
                        isRead = false
                    ),
                    notifyTitle = "${AlertEventType.DEVICE_REMOVED.label}: ${removed.name}"
                )
            }
        }

        val reportDiffs = hasInitialSync
        if (syncGeofences) {
            runCatching {
                val remoteZones = traccarApi.getGeofences(baseUrl, basicAuth)
                mergeRemoteGeofences(remoteZones, reportDiffs)
            }
        }

        val activePositions = remotePositions.filter { it.deviceId in remoteIdSet }
        mergeDevicesAndPositions(remoteDevices, activePositions, reportDiffs)
        hasInitialSync = true
        repository.pruneOldLivePositions(System.currentTimeMillis() - 24L * 3_600_000L)
    }

    private suspend fun evaluateLocalGeofences(device: DeviceEntity) {
        val activeZones = repository.getAllGeofences().filter { it.isEnabled }
        val now = System.currentTimeMillis()
        val statesToSave = mutableListOf<GeofenceDeviceStateEntity>()

        for (zone in activeZones) {
            if (zone.assignedDeviceId != null && zone.assignedDeviceId != device.id) continue
            val isInsideNow = TrackingMath.isPointInsideGeofence(device.latitude, device.longitude, zone)
            val prev = repository.getGeofenceState(device.id, zone.id)

            if (prev == null) {
                statesToSave.add(
                    GeofenceDeviceStateEntity(
                        deviceId = device.id,
                        geofenceId = zone.id,
                        isInside = isInsideNow,
                        lastTransitionMs = now
                    )
                )
            } else if (prev.isInside != isInsideNow) {
                statesToSave.add(
                    GeofenceDeviceStateEntity(
                        deviceId = device.id,
                        geofenceId = zone.id,
                        isInside = isInsideNow,
                        lastTransitionMs = now
                    )
                )
                val shouldNotify = (isInsideNow && zone.alertOnEnter) || (!isInsideNow && zone.alertOnExit)
                if (shouldNotify) {
                    val eventType =
                        if (isInsideNow) AlertEventType.GEOFENCE_ENTER else AlertEventType.GEOFENCE_EXIT
                    val msg =
                        if (isInsideNow) "${device.name} entered ${zone.name}" else "${device.name} left ${zone.name}"
                    emitRealtimeAlert(
                        alert = AlertEventEntity(
                            deviceId = device.id,
                            deviceName = device.name,
                            geofenceId = zone.id,
                            geofenceName = zone.name,
                            eventType = eventType,
                            message = msg,
                            latitude = device.latitude,
                            longitude = device.longitude,
                            timestampMs = now,
                            isRead = false
                        ),
                        notifyTitle = "${eventType.label}: ${zone.name}"
                    )
                }
            }
        }

        if (statesToSave.isNotEmpty()) {
            repository.upsertGeofenceStates(statesToSave)
        }
    }

    private suspend fun mergeRemoteGeofences(remoteList: List<TraccarGeofence>, reportLiveChanges: Boolean) {
        val now = System.currentTimeMillis()
        val remoteIds = remoteList.map { it.id }.toSet()
        val currentZones = repository.getAllGeofences().toMutableList()

        val removedLocalRemote = currentZones.filter { it.remoteId != null && it.remoteId !in remoteIds }
        if (removedLocalRemote.isNotEmpty()) {
            val removedIds = removedLocalRemote.map { it.id }
            repository.deleteGeofencesByIds(removedIds)
            currentZones.removeAll { it.id in removedIds }
            if (reportLiveChanges) {
                for (local in removedLocalRemote) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = local.assignedDeviceId ?: 0,
                            deviceName = "Traccar Geofences",
                            geofenceId = local.id,
                            geofenceName = local.name,
                            eventType = AlertEventType.SERVER_EVENT,
                            message = "Geofence '${local.name}' was deleted on Traccar",
                            latitude = local.centerLat,
                            longitude = local.centerLng,
                            timestampMs = now,
                            isRead = false
                        )
                    )
                }
            }
        }

        val toUpsert = mutableListOf<GeofenceEntity>()
        for (remote in remoteList) {
            val area = remote.area ?: continue
            val parsed = TrackingMath.parseWktGeofence(area) ?: continue
            val existing = currentZones.firstOrNull { it.remoteId == remote.id }
            val zoneName = remote.name?.takeIf { it.isNotBlank() } ?: "Zone #${remote.id}"

            var centerLat = 0.0
            var centerLng = 0.0
            var radius = 200.0
            var polyJson: String? = null

            when (parsed) {
                is ParsedGeofenceArea.Circle -> {
                    centerLat = parsed.centerLat
                    centerLng = parsed.centerLng
                    radius = parsed.radiusMeters
                }
                is ParsedGeofenceArea.Polygon -> {
                    centerLat = parsed.points.sumOf { it.lat } / parsed.points.size
                    centerLng = parsed.points.sumOf { it.lng } / parsed.points.size
                    polyJson = TrackingMath.serializePolygonPoints(parsed.points)
                }
            }

            val entity = GeofenceEntity(
                id = existing?.id ?: 0L,
                remoteId = remote.id,
                name = zoneName,
                description = remote.description.orEmpty(),
                areaWkt = area,
                centerLat = centerLat,
                centerLng = centerLng,
                radiusMeters = radius,
                polygonPointsJson = polyJson,
                alertOnEnter = existing?.alertOnEnter ?: true,
                alertOnExit = existing?.alertOnExit ?: true,
                isEnabled = existing?.isEnabled ?: true,
                assignedDeviceId = existing?.assignedDeviceId
            )
            toUpsert.add(entity)

            if (reportLiveChanges) {
                if (existing == null) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = 0,
                            deviceName = "Traccar Geofences",
                            geofenceId = null,
                            geofenceName = zoneName,
                            eventType = AlertEventType.SERVER_EVENT,
                            message = "Geofence '$zoneName' was added on Traccar",
                            latitude = centerLat,
                            longitude = centerLng,
                            timestampMs = now,
                            isRead = false
                        )
                    )
                } else if (existing.name != zoneName || existing.areaWkt != area) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = existing.assignedDeviceId ?: 0,
                            deviceName = "Traccar Geofences",
                            geofenceId = existing.id,
                            geofenceName = zoneName,
                            eventType = AlertEventType.SERVER_EVENT,
                            message = "Geofence '$zoneName' was updated on Traccar",
                            latitude = centerLat,
                            longitude = centerLng,
                            timestampMs = now,
                            isRead = false
                        )
                    )
                }
            }
        }
        if (toUpsert.isNotEmpty()) {
            repository.upsertGeofences(toUpsert)
        }
    }

    suspend fun mergeDevicesAndPositions(
        remoteDevices: List<TraccarDevice>,
        remotePositions: List<TraccarPosition>,
        reportLiveChanges: Boolean
    ) {
        val existingDevices = repository.getAllDevices()
        val existingMap = existingDevices.associateBy { it.id }.toMutableMap()
        val posByDevice = remotePositions.associateBy { it.deviceId }

        val newPositions = remotePositions.map { pos ->
            val fixMs = TrackingMath.parseIsoTimestamp(pos.fixTime)
                ?: TrackingMath.parseIsoTimestamp(pos.deviceTime)
                ?: TrackingMath.parseIsoTimestamp(pos.serverTime)
                ?: System.currentTimeMillis()
            val motionAttr = pos.attributes?.get("motion")?.jsonPrimitive?.booleanOrNull ?: false
            val ignitionAttr = pos.attributes?.get("ignition")?.jsonPrimitive?.booleanOrNull
            PositionEntity(
                traccarId = pos.id ?: 0,
                deviceId = pos.deviceId,
                latitude = pos.latitude,
                longitude = pos.longitude,
                speedKnots = pos.speed ?: 0.0,
                course = pos.course ?: 0.0,
                altitude = pos.altitude ?: 0.0,
                fixTimeMs = fixMs,
                motion = motionAttr,
                ignition = ignitionAttr,
                isHistoricalCache = false
            )
        }
        if (newPositions.isNotEmpty()) {
            repository.insertPositionsIgnore(newPositions)
        }

        val remoteDeviceMap = remoteDevices.associateBy { it.id }
        val targetDeviceIds = (remoteDevices.map { it.id } + posByDevice.keys).distinct()
        val now = System.currentTimeMillis()

        for (deviceId in targetDeviceIds) {
            val existing = existingMap[deviceId]
            val remote = remoteDeviceMap[deviceId]
            val pos = posByDevice[deviceId]

            val name = remote?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: existing?.name
                ?: "Device #$deviceId"
            val uniqueId = remote?.uniqueId?.trim()?.takeIf { it.isNotEmpty() }
                ?: existing?.uniqueId
                ?: deviceId.toString()
            val status = remote?.status ?: existing?.status ?: "online"
            val category = remote?.category ?: existing?.category
            val symbol = TrackingMath.vehicleSymbolFromCategory(category)

            val lat = pos?.latitude ?: existing?.latitude ?: 0.0
            val lng = pos?.longitude ?: existing?.longitude ?: 0.0
            val speedKnots = pos?.speed ?: existing?.speedKnots ?: 0.0
            val course = pos?.course ?: existing?.course ?: 0.0
            val altitude = pos?.altitude ?: existing?.altitude ?: 0.0
            val motionAttr = pos?.attributes?.get("motion")?.jsonPrimitive?.booleanOrNull
            val ignitionAttr = pos?.attributes?.get("ignition")?.jsonPrimitive?.booleanOrNull
                ?: existing?.ignition
            val batteryAttr = pos?.attributes?.get("batteryLevel")?.jsonPrimitive?.doubleOrNull
                ?: existing?.batteryLevel
            val blockedAttr = pos?.attributes?.get("blocked")?.jsonPrimitive?.booleanOrNull
            val address = pos?.address ?: existing?.address

            val fixMs = (pos?.let {
                TrackingMath.parseIsoTimestamp(it.fixTime)
                    ?: TrackingMath.parseIsoTimestamp(it.deviceTime)
                    ?: TrackingMath.parseIsoTimestamp(it.serverTime)
            }) ?: TrackingMath.parseIsoTimestamp(remote?.lastUpdate)
                ?: existing?.lastUpdateMs
                ?: now

            val currentlyMoving = TrackingMath.isMoving(speedKnots, motionAttr)
            val parkedSinceMs: Long? = if (currentlyMoving) {
                null
            } else {
                existing?.parkedSinceMs ?: run {
                    val devHist = repository.getRecentForDevice(deviceId, 40)
                    val lastMoving = devHist.firstOrNull { TrackingMath.isMoving(it.speedKnots, it.motion) }
                    lastMoving?.fixTimeMs ?: devHist.lastOrNull()?.fixTimeMs ?: fixMs
                }
            }

            val updated = DeviceEntity(
                id = deviceId,
                name = name,
                uniqueId = uniqueId,
                status = status,
                category = category,
                vehicleSymbol = symbol,
                lastUpdateMs = fixMs,
                latitude = lat,
                longitude = lng,
                speedKnots = speedKnots,
                course = course,
                altitude = altitude,
                motion = currentlyMoving,
                parkedSinceMs = parkedSinceMs,
                engineCut = blockedAttr ?: existing?.engineCut ?: false,
                ignition = ignitionAttr,
                batteryLevel = batteryAttr,
                address = address
            )
            existingMap[deviceId] = updated

            if (reportLiveChanges) {
                if (existing == null && remote != null) {
                    emitRealtimeAlert(
                        AlertEventEntity(
                            deviceId = deviceId,
                            deviceName = name,
                            geofenceId = null,
                            geofenceName = null,
                            eventType = AlertEventType.DEVICE_ADDED,
                            message = "$name was added on Traccar",
                            latitude = if (lat != 0.0) lat else null,
                            longitude = if (lng != 0.0) lng else null,
                            timestampMs = now,
                            isRead = false
                        )
                    )
                } else if (existing != null) {
                    if (!remote?.name.isNullOrBlank() && name != existing.name) {
                        emitRealtimeAlert(
                            AlertEventEntity(
                                deviceId = deviceId,
                                deviceName = name,
                                geofenceId = null,
                                geofenceName = null,
                                eventType = AlertEventType.DEVICE_UPDATED,
                                message = "${existing.name} was renamed to $name",
                                latitude = if (lat != 0.0) lat else null,
                                longitude = if (lng != 0.0) lng else null,
                                timestampMs = now,
                                isRead = false
                            )
                        )
                    }
                    if (remote != null && updated.vehicleSymbol != existing.vehicleSymbol) {
                        emitRealtimeAlert(
                            AlertEventEntity(
                                deviceId = deviceId,
                                deviceName = name,
                                geofenceId = null,
                                geofenceName = null,
                                eventType = AlertEventType.DEVICE_UPDATED,
                                message = "$name vehicle type updated to ${updated.vehicleSymbol.label}",
                                latitude = if (lat != 0.0) lat else null,
                                longitude = if (lng != 0.0) lng else null,
                                timestampMs = now,
                                isRead = false
                            )
                        )
                    }
                    val stLower = status.lowercase(Locale.ROOT)
                    if (remote != null &&
                        stLower != existing.status.lowercase(Locale.ROOT) &&
                        stLower != "online" &&
                        stLower != "offline"
                    ) {
                        if (shouldEmitEvent("status:$deviceId:$stLower", 15_000L)) {
                            emitRealtimeAlert(
                                AlertEventEntity(
                                    deviceId = deviceId,
                                    deviceName = name,
                                    geofenceId = null,
                                    geofenceName = null,
                                    eventType = AlertEventType.SERVER_EVENT,
                                    message = "$name status changed to $status",
                                    latitude = if (lat != 0.0) lat else null,
                                    longitude = if (lng != 0.0) lng else null,
                                    timestampMs = now,
                                    isRead = false
                                )
                            )
                        }
                    }
                    if (blockedAttr != null && blockedAttr != existing.engineCut) {
                        if (shouldEmitEvent("engine:$deviceId:$blockedAttr", 15_000L)) {
                            emitRealtimeAlert(
                                AlertEventEntity(
                                    deviceId = deviceId,
                                    deviceName = name,
                                    geofenceId = null,
                                    geofenceName = null,
                                    eventType = if (blockedAttr) AlertEventType.ENGINE_CUT else AlertEventType.ENGINE_START,
                                    message = if (blockedAttr) "$name engine cut active on Traccar" else "$name engine restored on Traccar",
                                    latitude = if (lat != 0.0) lat else null,
                                    longitude = if (lng != 0.0) lng else null,
                                    timestampMs = now,
                                    isRead = false
                                )
                            )
                        }
                    }
                }
            }

            if (pos != null && (lat != 0.0 || lng != 0.0)) {
                evaluateLocalGeofences(updated)
            }
        }

        repository.replaceAllDevices(existingMap.values.toList())
    }

    suspend fun handleSocketEvents(events: List<TraccarEvent>) {
        val currentDevices = repository.getAllDevices()
        val currentZones = repository.getAllGeofences()

        for (ev in events) {
            val evId = ev.id ?: 0
            if (evId > 0 && !shouldEmitEvent("ws_ev:$evId", 60_000L)) continue
            val evType = ev.type?.trim().orEmpty()
            if (evType.isEmpty()) continue

            val evDeviceId = ev.deviceId ?: 0
            val device = if (evDeviceId > 0) currentDevices.firstOrNull { it.id == evDeviceId } else null
            val devName = device?.name ?: if (evDeviceId > 0) "Vehicle #$evDeviceId" else "Traccar"
            val ts = TrackingMath.parseIsoTimestamp(ev.eventTime) ?: System.currentTimeMillis()
            val lower = evType.lowercase(Locale.ROOT)

            if (lower == "geofenceenter" || lower == "geofenceexit") {
                val geofence = ev.geofenceId?.let { gid -> currentZones.firstOrNull { it.remoteId == gid } }
                val isEnter = lower == "geofenceenter"
                val alertType =
                    if (isEnter) AlertEventType.GEOFENCE_ENTER else AlertEventType.GEOFENCE_EXIT
                val zoneName = geofence?.name ?: "Zone #${ev.geofenceId ?: 0}"
                val msg = if (isEnter) "$devName entered $zoneName" else "$devName exited $zoneName"
                emitRealtimeAlert(
                    alert = AlertEventEntity(
                        deviceId = evDeviceId,
                        deviceName = devName,
                        geofenceId = geofence?.id,
                        geofenceName = zoneName,
                        eventType = alertType,
                        message = msg,
                        latitude = device?.latitude,
                        longitude = device?.longitude,
                        timestampMs = ts,
                        isRead = false
                    ),
                    notifyTitle = alertType.label
                )
                continue
            }

            if (lower == "deviceonline" || lower == "deviceoffline") continue

            var notifyTitle: String? = null
            val message = when (lower) {
                "deviceunknown" -> {
                    markDedupe("status:$evDeviceId:unknown")
                    "$devName connection status is unknown"
                }
                "devicemoving" -> "$devName started moving"
                "devicestopped" -> "$devName stopped"
                "ignitionon" -> "$devName ignition turned ON"
                "ignitionoff" -> "$devName ignition turned OFF"
                "alarm" -> {
                    val alarmName = ev.attributes?.get("alarm")?.jsonPrimitive?.contentOrNull?.trim()
                        ?.takeIf { it.isNotEmpty() } ?: "general"
                    notifyTitle = "Alarm: $devName"
                    "$devName triggered $alarmName alarm"
                }
                "deviceoverspeed" -> {
                    notifyTitle = "Overspeed: $devName"
                    "$devName exceeded speed limit"
                }
                "commandresult" -> {
                    val resultText = ev.attributes?.get("result")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    notifyTitle = "Command Update: $devName"
                    if (resultText.isNotEmpty()) "$devName command result: $resultText"
                    else "$devName command acknowledged"
                }
                "maintenance" -> "$devName maintenance alert"
                "driverchanged" -> "$devName driver changed"
                else -> {
                    val spaced = evType.replace(Regex("([a-z])([A-Z])"), "$1 $2").trim()
                    val humanized = spaced.replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
                    }
                    "$devName: $humanized"
                }
            }

            emitRealtimeAlert(
                alert = AlertEventEntity(
                    deviceId = evDeviceId,
                    deviceName = devName,
                    geofenceId = null,
                    geofenceName = null,
                    eventType = AlertEventType.SERVER_EVENT,
                    message = message,
                    latitude = device?.latitude?.takeIf { it != 0.0 },
                    longitude = device?.longitude?.takeIf { it != 0.0 },
                    timestampMs = ts,
                    isRead = false
                ),
                notifyTitle = notifyTitle
            )
        }
    }
}
