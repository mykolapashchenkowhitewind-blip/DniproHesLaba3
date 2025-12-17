package com.hydro.generator

import com.github.javafaker.Faker
import com.hydro.model.HydroPlant
import com.hydro.model.WaterMeasurement
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.*
import kotlin.math.abs
import kotlin.math.sin

/**
 * Generator for hydroelectric power plant data.
 * Creates realistic water flow and level measurements that change slowly over time.
 */
class HydroDataGenerator {
    private val logger = LoggerFactory.getLogger(HydroDataGenerator::class.java)
    private val faker = Faker()
    private val random = Random()
    
    // List of turbine types commonly used in hydroelectric power plants
    private val turbineTypes = listOf(
        "Francis", "Kaplan", "Pelton", "Bulb", "Deriaz", "Tubular"
    )
    
    // Default parameters for data generation
    private val defaultPlantCount = 6  // Dnieper Cascade has 6 major hydroelectric plants
    
    /**
     * Generate a list of hydroelectric plants based on the Dnieper Cascade
     */
    fun generateHydroPlants(count: Int = defaultPlantCount): List<HydroPlant> {
        logger.info("Generating $count hydroelectric power plants")
        
        // Real Dnieper Cascade plants for realistic data
        val realPlants = listOf(
            Triple("Kyiv Hydroelectric Station", "Vyshhorod", "Dnieper"),
            Triple("Kaniv Hydroelectric Station", "Kaniv", "Dnieper"),
            Triple("Kremenchuk Hydroelectric Station", "Kremenchuk", "Dnieper"),
            Triple("Dnipro Hydroelectric Station", "Zaporizhzhia", "Dnieper"),
            Triple("Kakhovka Hydroelectric Station", "Nova Kakhovka", "Dnieper"),
            Triple("Middle Dnieper Hydroelectric Station", "Kamianske", "Dnieper")
        )
        
        return (0 until count).map { index ->
            val plantInfo = if (index < realPlants.size) {
                realPlants[index]
            } else {
                Triple(
                    faker.company().name() + " Hydroelectric Station",
                    faker.address().city(),
                    faker.options().option("Dnieper", "Desna", "Pripyat", "Southern Bug")
                )
            }
            
            HydroPlant(
                id = UUID.randomUUID(),
                name = plantInfo.first,
                location = plantInfo.second,
                maxCapacity = faker.number().numberBetween(100, 1500).toFloat(),
                numberOfTurbines = faker.number().numberBetween(3, 12),
                yearBuilt = faker.number().numberBetween(1950, 2010),
                riverName = plantInfo.third
            )
        }
    }
    
    /**
     * Generate water measurements for a given plant over a specified time period.
     * The data changes slowly to reflect the nature of hydroelectric plants.
     * Each plant has a baseline with seasonal variations and small random fluctuations.
     */
    fun generateMeasurements(
        plant: HydroPlant,
        startTime: Instant,
        endTime: Instant,
        intervalMinutes: Int = 60  // Default to hourly measurements
    ): List<WaterMeasurement> {
        logger.info("Generating measurements for ${plant.name} from $startTime to $endTime")
        
        val measurements = mutableListOf<WaterMeasurement>()
        var currentTime = startTime
        
        // Base values with some randomization based on plant characteristics
        val baseWaterFlow = 100.0f + plant.maxCapacity / 10 + random.nextFloat() * 50
        val baseWaterLevel = 50.0f + random.nextFloat() * 30
        
        // Select a turbine type for this plant
        val turbineType = turbineTypes[random.nextInt(turbineTypes.size)]
        
        // Time-based variations
        while (currentTime.isBefore(endTime)) {
            // Calculate time-based factors (seasonal, daily, hourly variations)
            val dayOfYear = currentTime.epochSecond / (24 * 3600) % 365
            val hourOfDay = (currentTime.epochSecond / 3600) % 24
            
            // Seasonal variation - more water flow in spring
            val seasonalFactor = 1.0f + 0.3f * sin(2 * Math.PI * dayOfYear / 365).toFloat()
            
            // Daily variation - slightly lower at night
            val dailyFactor = 1.0f - 0.05f * sin(2 * Math.PI * hourOfDay / 24).toFloat()
            
            // Random small fluctuations (with consistency between consecutive readings)
            val randomFlowFactor = 1.0f + (random.nextFloat() - 0.5f) * 0.1f
            val randomLevelFactor = 1.0f + (random.nextFloat() - 0.5f) * 0.05f
            
            // Calculate the actual values
            val waterFlow = baseWaterFlow * seasonalFactor * dailyFactor * randomFlowFactor
            val waterLevel = baseWaterLevel * seasonalFactor * randomLevelFactor
            
            // Create the measurement and add it to the list
            val measurement = WaterMeasurement(
                plantId = plant.id,
                timestamp = currentTime,
                waterFlow = abs(waterFlow),  // Ensure positive values
                waterLevel = abs(waterLevel),  // Ensure positive values
                turbineType = turbineType
            )
            
            measurements.add(measurement)
            
            // Move to the next time interval
            currentTime = currentTime.plus(intervalMinutes.toLong(), ChronoUnit.MINUTES)
        }
        
        return measurements
    }
    
    /**
     * Generate a complete dataset with multiple plants and measurements.
     * Default is 30 days of hourly data for multiple plants.
     */
    fun generateCompleteDataset(
        plantCount: Int = defaultPlantCount,
        days: Int = 30,
        intervalMinutes: Int = 60
    ): Pair<List<HydroPlant>, List<WaterMeasurement>> {
        // Generate the plants
        val plants = generateHydroPlants(plantCount)
        
        // Set the time range
        val endTime = Instant.now()
        val startTime = endTime.minus(days.toLong(), ChronoUnit.DAYS)
        
        // Generate measurements for each plant
        val allMeasurements = mutableListOf<WaterMeasurement>()
        for (plant in plants) {
            val plantMeasurements = generateMeasurements(plant, startTime, endTime, intervalMinutes)
            allMeasurements.addAll(plantMeasurements)
        }
        
        logger.info("Generated complete dataset: ${plants.size} plants, ${allMeasurements.size} measurements")
        return Pair(plants, allMeasurements)
    }
}