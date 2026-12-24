package com.example.data.local

import androidx.room.TypeConverter
import com.example.domain.VehicleSymbol

class ViewTrackConverters {
    @TypeConverter
    fun fromVehicleSymbol(value: VehicleSymbol): String = value.name

    @TypeConverter
    fun toVehicleSymbol(value: String): VehicleSymbol =
        VehicleSymbol.entries.firstOrNull { it.name == value } ?: VehicleSymbol.CAR

    @TypeConverter
    fun fromAlertEventType(value: AlertEventType): String = value.name

    @TypeConverter
    fun toAlertEventType(value: String): AlertEventType =
        AlertEventType.entries.firstOrNull { it.name == value } ?: AlertEventType.SERVER_EVENT
}
