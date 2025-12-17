package com.hydro.model

import java.util.UUID

/**
 * Data class representing a hydroelectric power plant.
 */
data class HydroPlant(
    val id: UUID,
    val name: String,
    val location: String,
    val maxCapacity: Float,      // Maximum power capacity in MW
    val numberOfTurbines: Int,   // Number of turbines in the plant
    val yearBuilt: Int,          // Year when the plant was built
    val riverName: String        // Name of the river on which the plant is located
)