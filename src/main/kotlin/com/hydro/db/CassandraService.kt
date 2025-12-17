package com.hydro.db

import com.datastax.oss.driver.api.core.CqlSession
import com.datastax.oss.driver.api.core.cql.BatchStatement
import com.datastax.oss.driver.api.core.cql.BatchType
import com.datastax.oss.driver.api.core.cql.PreparedStatement
import com.datastax.oss.driver.api.core.cql.SimpleStatement
import com.datastax.oss.driver.api.querybuilder.QueryBuilder
import com.hydro.model.WaterMeasurement
import com.hydro.schema.CassandraSchemaDefinition
import org.slf4j.LoggerFactory
import java.net.InetSocketAddress
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Service responsible for initializing and managing Cassandra connections and operations.
 */
class CassandraService(private val host: String = "localhost", private val port: Int = 9042) {
    private val logger = LoggerFactory.getLogger(CassandraService::class.java)
    private var session: CqlSession? = null
    
    // Prepared statements for data insertion
    private var psSimple: PreparedStatement? = null
    private var psHourly: PreparedStatement? = null
    private var psDaily: PreparedStatement? = null
    private var psAggregate: PreparedStatement? = null

    fun initialize() {
        logger.info("Initializing Cassandra connection to $host:$port")

        try {
            session = CqlSession.builder()
                .addContactPoint(InetSocketAddress(host, port))
                .withLocalDatacenter("datacenter1")
                .build()

            logger.info("Connected to Cassandra cluster: ${session?.metadata?.clusterName}")

            // Use the keyspace - schema should already be created by init script
            session?.execute(CassandraSchemaDefinition.USE_KEYSPACE)

            // Prepare statements for later use
            prepareStatements()

            logger.info("Connection initialized successfully")
        } catch (e: Exception) {
            logger.error("Failed to initialize Cassandra connection", e)
            throw e
        }
    }
    
    /**
     * Optimize tables with TimeWindowCompactionStrategy
     */
    fun optimizeTables() {
        logger.info("Optimizing tables with TimeWindowCompactionStrategy")
        
        try {
            session?.execute(CassandraSchemaDefinition.OPTIMIZE_SIMPLE_SCHEMA_TWCS)
            session?.execute(CassandraSchemaDefinition.OPTIMIZE_HOURLY_SCHEMA_TWCS)
            session?.execute(CassandraSchemaDefinition.OPTIMIZE_DAILY_SCHEMA_TWCS)
            
            logger.info("Table optimization completed")
        } catch (e: Exception) {
            logger.error("Failed to optimize tables", e)
            throw e
        }
    }
    
    /**
     * Prepare statements for batch inserts
     */
    private fun prepareStatements() {
        psSimple = session?.prepare("INSERT INTO hydro_measurements_simple (plant_id, timestamp, water_flow, water_level, turbine_type) VALUES (?, ?, ?, ?, ?)")
        
        psHourly = session?.prepare("INSERT INTO hydro_measurements_hourly (plant_id, hour_bucket, timestamp, water_flow, water_level, turbine_type) VALUES (?, ?, ?, ?, ?, ?)")
        
        psDaily = session?.prepare("INSERT INTO hydro_measurements_daily (plant_id, day_bucket, timestamp, water_flow, water_level, turbine_type) VALUES (?, ?, ?, ?, ?, ?)")
        
        psAggregate = session?.prepare("INSERT INTO hydro_daily_aggregates (plant_id, day_bucket, min_water_flow, max_water_flow, avg_water_flow, min_water_level, max_water_level, avg_water_level) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
    }
    
    /**
     * Insert a single measurement into all three schemas
     */
    fun insertMeasurement(measurement: WaterMeasurement) {
        val plantId = measurement.plantId
        val timestamp = measurement.timestamp
        val waterFlow = measurement.waterFlow
        val waterLevel = measurement.waterLevel
        val turbineType = measurement.turbineType
        
        // Insert into simple schema
        val simpleStatement = psSimple?.bind(plantId, timestamp, waterFlow, waterLevel, turbineType)
        simpleStatement?.let { session?.execute(it) }
        
        // Insert into hourly schema
        val hourBucket = WaterMeasurement.createHourBucket(timestamp)
        val hourlyStatement = psHourly?.bind(plantId, hourBucket, timestamp, waterFlow, waterLevel, turbineType)
        hourlyStatement?.let { session?.execute(it) }
        
        // Insert into daily schema
        val dayBucket = LocalDate.ofInstant(timestamp, ZoneId.systemDefault())
        val dailyStatement = psDaily?.bind(plantId, dayBucket, timestamp, waterFlow, waterLevel, turbineType)
        dailyStatement?.let { session?.execute(it) }
    }
    
    /**
     * Insert a batch of measurements into all schemas
     */
    fun insertMeasurementBatch(measurements: List<WaterMeasurement>) {
        if (measurements.isEmpty()) return
        
        // Group by day for aggregation
        val dailyGroups = measurements.groupBy { measurement -> 
            Pair(
                measurement.plantId,
                LocalDate.ofInstant(measurement.timestamp, ZoneId.systemDefault())
            )
        }
        
        // Create a batch statement for simple schema
        val simpleBatch = BatchStatement.builder(BatchType.UNLOGGED)
        
        // Create a batch statement for hourly schema
        val hourlyBatch = BatchStatement.builder(BatchType.UNLOGGED)
        
        // Create a batch statement for daily schema
        val dailyBatch = BatchStatement.builder(BatchType.UNLOGGED)
        
        // Process each measurement
        measurements.forEach { measurement ->
            val plantId = measurement.plantId
            val timestamp = measurement.timestamp
            val waterFlow = measurement.waterFlow
            val waterLevel = measurement.waterLevel
            val turbineType = measurement.turbineType
            
            // Add to simple schema batch
            psSimple?.bind(plantId, timestamp, waterFlow, waterLevel, turbineType)?.let { simpleBatch.addStatement(it) }
            
            // Add to hourly schema batch
            val hourBucket = WaterMeasurement.createHourBucket(timestamp)
            psHourly?.bind(plantId, hourBucket, timestamp, waterFlow, waterLevel, turbineType)?.let { hourlyBatch.addStatement(it) }
            
            // Add to daily schema batch
            val dayBucket = LocalDate.ofInstant(timestamp, ZoneId.systemDefault())
            psDaily?.bind(plantId, dayBucket, timestamp, waterFlow, waterLevel, turbineType)?.let { dailyBatch.addStatement(it) }
        }
        
        // Execute batch statements
        session?.execute(simpleBatch.build())
        session?.execute(hourlyBatch.build())
        session?.execute(dailyBatch.build())
        
        // Calculate and insert daily aggregates
        val aggregateBatch = BatchStatement.builder(BatchType.UNLOGGED)
        
        dailyGroups.forEach { (key, measurements) ->
            val (plantId, dayBucket) = key
            
            val waterFlows = measurements.map { it.waterFlow }
            val waterLevels = measurements.map { it.waterLevel }
            
            val minWaterFlow = waterFlows.minOrNull() ?: 0.0f
            val maxWaterFlow = waterFlows.maxOrNull() ?: 0.0f
            val avgWaterFlow = waterFlows.average().toFloat()
            
            val minWaterLevel = waterLevels.minOrNull() ?: 0.0f
            val maxWaterLevel = waterLevels.maxOrNull() ?: 0.0f
            val avgWaterLevel = waterLevels.average().toFloat()
            
            psAggregate?.bind(
                plantId, 
                dayBucket, 
                minWaterFlow, 
                maxWaterFlow, 
                avgWaterFlow, 
                minWaterLevel, 
                maxWaterLevel, 
                avgWaterLevel
            )?.let { aggregateBatch.addStatement(it) }
        }
        
        session?.execute(aggregateBatch.build())
    }
    
    /**
     * Query for the latest data (last hour)
     */
    fun queryLatestData(plantId: UUID, schema: SchemaType): List<WaterMeasurement> {
        val oneHourAgo = Instant.now().minusSeconds(3600)
        
        val statement = when (schema) {
            SchemaType.SIMPLE -> {
                SimpleStatement.newInstance(
                    "SELECT * FROM hydro_measurements_simple WHERE plant_id = ? AND timestamp > ? LIMIT 100",
                    plantId, oneHourAgo
                )
            }
            SchemaType.HOURLY -> {
                val hourBucket = WaterMeasurement.createHourBucket(Instant.now())
                SimpleStatement.newInstance(
                    "SELECT * FROM hydro_measurements_hourly WHERE plant_id = ? AND hour_bucket = ? LIMIT 100",
                    plantId, hourBucket
                )
            }
            SchemaType.DAILY -> {
                val dayBucket = LocalDate.now()
                SimpleStatement.newInstance(
                    "SELECT * FROM hydro_measurements_daily WHERE plant_id = ? AND day_bucket = ? AND timestamp > ? LIMIT 100",
                    plantId, dayBucket, oneHourAgo
                )
            }
        }
        
        val result = session?.execute(statement) ?: return emptyList()
        
        return result.map { row ->
            WaterMeasurement(
                plantId = row.getUuid("plant_id") ?: plantId,
                timestamp = row.getInstant("timestamp") ?: Instant.now(),
                waterFlow = row.getFloat("water_flow"),
                waterLevel = row.getFloat("water_level"),
                turbineType = row.getString("turbine_type") ?: "Unknown"
            )
        }.toList()
    }
    
    /**
     * Query for a time range (6 hours)
     */
    fun queryTimeRange(plantId: UUID, startTime: Instant, endTime: Instant, schema: SchemaType): List<WaterMeasurement> {
        val statement = when (schema) {
            SchemaType.SIMPLE -> {
                SimpleStatement.newInstance(
                    "SELECT * FROM hydro_measurements_simple WHERE plant_id = ? AND timestamp >= ? AND timestamp <= ?",
                    plantId, startTime, endTime
                )
            }
            SchemaType.HOURLY -> {
                val startHourBucket = WaterMeasurement.createHourBucket(startTime)
                val endHourBucket = WaterMeasurement.createHourBucket(endTime)
                
                if (startHourBucket == endHourBucket) {
                    SimpleStatement.newInstance(
                        "SELECT * FROM hydro_measurements_hourly WHERE plant_id = ? AND hour_bucket = ? AND timestamp >= ? AND timestamp <= ?",
                        plantId, startHourBucket, startTime, endTime
                    )
                } else {
                    // For multi-hour queries, we need to do multiple queries and combine results
                    // This is a simplified version that just queries the entire range of buckets
                    val results = mutableListOf<WaterMeasurement>()
                    var currentHourBucket = startHourBucket
                    
                    while (!currentHourBucket.isAfter(endHourBucket)) {
                        val hourQuery = SimpleStatement.newInstance(
                            "SELECT * FROM hydro_measurements_hourly WHERE plant_id = ? AND hour_bucket = ?",
                            plantId, currentHourBucket
                        )
                        
                        val hourResults = session?.execute(hourQuery) ?: return emptyList()
                        results.addAll(hourResults.map { row ->
                            WaterMeasurement(
                                plantId = row.getUuid("plant_id") ?: plantId,
                                timestamp = row.getInstant("timestamp") ?: Instant.now(),
                                waterFlow = row.getFloat("water_flow"),
                                waterLevel = row.getFloat("water_level"),
                                turbineType = row.getString("turbine_type") ?: "Unknown"
                            )
                        }.filter { it.timestamp in startTime..endTime }.toList())
                        
                        currentHourBucket = currentHourBucket.plusSeconds(3600)
                    }
                    
                    return results
                }
            }
            SchemaType.DAILY -> {
                val startDayBucket = LocalDate.ofInstant(startTime, ZoneId.systemDefault())
                val endDayBucket = LocalDate.ofInstant(endTime, ZoneId.systemDefault())
                
                if (startDayBucket == endDayBucket) {
                    SimpleStatement.newInstance(
                        "SELECT * FROM hydro_measurements_daily WHERE plant_id = ? AND day_bucket = ? AND timestamp >= ? AND timestamp <= ?",
                        plantId, startDayBucket, startTime, endTime
                    )
                } else {
                    // Similar to hourly, we need to handle multi-day queries
                    val results = mutableListOf<WaterMeasurement>()
                    var currentDayBucket = startDayBucket
                    
                    while (!currentDayBucket.isAfter(endDayBucket)) {
                        val dayQuery = SimpleStatement.newInstance(
                            "SELECT * FROM hydro_measurements_daily WHERE plant_id = ? AND day_bucket = ?",
                            plantId, currentDayBucket
                        )
                        
                        val dayResults = session?.execute(dayQuery) ?: return emptyList()
                        results.addAll(dayResults.map { row ->
                            WaterMeasurement(
                                plantId = row.getUuid("plant_id") ?: plantId,
                                timestamp = row.getInstant("timestamp") ?: Instant.now(),
                                waterFlow = row.getFloat("water_flow"),
                                waterLevel = row.getFloat("water_level"),
                                turbineType = row.getString("turbine_type") ?: "Unknown"
                            )
                        }.filter { it.timestamp in startTime..endTime }.toList())
                        
                        currentDayBucket = currentDayBucket.plusDays(1)
                    }
                    
                    return results
                }
            }
        }
        
        val result = session?.execute(statement) ?: return emptyList()
        
        return result.map { row ->
            WaterMeasurement(
                plantId = row.getUuid("plant_id") ?: UUID.randomUUID(),
                timestamp = row.getInstant("timestamp") ?: Instant.now(),
                waterFlow = row.getFloat("water_flow"),
                waterLevel = row.getFloat("water_level"),
                turbineType = row.getString("turbine_type") ?: "Unknown"
            )
        }.toList()
    }
    
    /**
     * Query for daily aggregates
     */
    fun queryDailyAggregates(plantId: UUID, day: LocalDate): Map<String, Float> {
        val statement = SimpleStatement.newInstance(
            "SELECT * FROM hydro_daily_aggregates WHERE plant_id = ? AND day_bucket = ?",
            plantId, day
        )
        
        val result = session?.execute(statement)?.one() ?: return emptyMap()
        
        return mapOf(
            "min_water_flow" to result.getFloat("min_water_flow"),
            "max_water_flow" to result.getFloat("max_water_flow"),
            "avg_water_flow" to result.getFloat("avg_water_flow"),
            "min_water_level" to result.getFloat("min_water_level"),
            "max_water_level" to result.getFloat("max_water_level"),
            "avg_water_level" to result.getFloat("avg_water_level")
        )
    }
    
    /**
     * Query using a materialized view (critical water levels)
     */
    fun queryCriticalWaterLevels(): List<WaterMeasurement> {
        val statement = SimpleStatement.newInstance(
            "SELECT * FROM critical_water_levels LIMIT 100"
        )
        
        val result = session?.execute(statement) ?: return emptyList()
        
        return result.map { row ->
            WaterMeasurement(
                plantId = row.getUuid("plant_id") ?: UUID.randomUUID(),
                timestamp = row.getInstant("timestamp") ?: Instant.now(),
                waterFlow = row.getFloat("water_flow"),
                waterLevel = row.getFloat("water_level"),
                turbineType = row.getString("turbine_type") ?: "Unknown"
            )
        }.toList()
    }
    
    /**
     * Query for coordination between stations
     */
    fun queryStationCoordination(timestamp: Instant): List<WaterMeasurement> {
        val statement = SimpleStatement.newInstance(
            "SELECT * FROM stations_coordination WHERE timestamp = ?",
            timestamp
        )
        
        val result = session?.execute(statement) ?: return emptyList()
        
        return result.map { row ->
            WaterMeasurement(
                plantId = row.getUuid("plant_id") ?: UUID.randomUUID(),
                timestamp = row.getInstant("timestamp") ?: Instant.now(),
                waterFlow = row.getFloat("water_flow"),
                waterLevel = row.getFloat("water_level"),
                turbineType = row.getString("turbine_type") ?: "Unknown"
            )
        }.toList()
    }
    
    /**
     * Close the Cassandra session
     */
    fun close() {
        logger.info("Closing Cassandra connection")
        session?.close()
    }
    
    /**
     * Clean up all tables (for testing)
     */
    fun cleanupAllTables() {
        logger.warn("Cleaning up all tables!")
        try {
            // Drop views first
            session?.execute("DROP MATERIALIZED VIEW IF EXISTS hydro_data.critical_water_levels")
            session?.execute("DROP MATERIALIZED VIEW IF EXISTS hydro_data.stations_coordination")

            // Then drop tables
            session?.execute("DROP TABLE IF EXISTS hydro_data.hydro_measurements_simple")
            session?.execute("DROP TABLE IF EXISTS hydro_data.hydro_measurements_hourly")
            session?.execute("DROP TABLE IF EXISTS hydro_data.hydro_measurements_daily")
            session?.execute("DROP TABLE IF EXISTS hydro_data.hydro_daily_aggregates")

            logger.info("Tables cleaned up successfully")
        } catch (e: Exception) {
            logger.error("Error during table cleanup", e)
            throw e
        }
    }
}

enum class SchemaType {
    SIMPLE, HOURLY, DAILY
}