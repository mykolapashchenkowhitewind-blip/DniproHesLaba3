package com.hydro.model

import java.time.Instant
import java.util.UUID

/**
 * Data class representing a measurement of water parameters at a hydroelectric power plant.
 */
data class WaterMeasurement(
    val plantId: UUID,             // ID of the hydroelectric plant
    val timestamp: Instant,        // When the measurement was taken
    val waterFlow: Float,          // Water flow rate in cubic meters per second
    val waterLevel: Float,         // Water level in meters
    val turbineType: String        // Type of turbine being used
) {
    // Helper companion object to create hourly and daily buckets
    companion object {
        // Create a timestamp that represents the start of the hour containing the given timestamp
        fun createHourBucket(timestamp: Instant): Instant {
            val localDateTime = timestamp.atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
            return timestamp.minusNanos(timestamp.nano.toLong())
                .minusSeconds(localDateTime.second.toLong())
                .minusSeconds((localDateTime.minute * 60).toLong())
        }
        
        // Create a date that represents the start of the day containing the given timestamp
        fun createDayBucket(timestamp: Instant): Instant {
            val localDateTime = timestamp.atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
            return createHourBucket(timestamp)
                .minusSeconds((localDateTime.hour * 3600).toLong())
        }
    }
}