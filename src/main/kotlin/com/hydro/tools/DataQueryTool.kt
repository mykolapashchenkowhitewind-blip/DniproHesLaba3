package com.hydro.tools

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.int
import com.hydro.db.CassandraService
import com.hydro.db.SchemaType
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.*

/**
 * Tool for manually querying data from Cassandra to test and explore.
 */
class DataQueryTool : CliktCommand(name = "hydro-query") {
    private val logger = LoggerFactory.getLogger(DataQueryTool::class.java)
    
    private val host: String by option(help = "Cassandra host address").default("localhost")
    private val port: Int by option(help = "Cassandra port").int().default(9042)
    private val schemaType: SchemaType by option(help = "Schema type to query").choice(
        "simple" to SchemaType.SIMPLE,
        "hourly" to SchemaType.HOURLY,
        "daily" to SchemaType.DAILY
    ).default(SchemaType.SIMPLE)
    private val queryType: String by option(help = "Query type to run").choice(
        "latest", "range", "daily", "critical", "coordination"
    ).default("latest")
    private val plantId: String? by option(help = "Plant ID to query (UUID)")
    private val startTime: String? by option(help = "Start time for range query (ISO-8601 format)")
    private val endTime: String? by option(help = "End time for range query (ISO-8601 format)")
    private val formatOutput: Boolean by option(help = "Format output as table").flag()
    
    override fun run() {
        logger.info("Running hydro query tool with schema=$schemaType, query=$queryType")
        
        try {
            // Initialize Cassandra connection
            val cassandraService = CassandraService(host, port)
            cassandraService.initialize()
            
            // Determine which query to run
            when (queryType) {
                "latest" -> runLatestDataQuery(cassandraService)
                "range" -> runTimeRangeQuery(cassandraService)
                "daily" -> runDailyAggregationQuery(cassandraService)
                "critical" -> runCriticalLevelsQuery(cassandraService)
                "coordination" -> runCoordinationQuery(cassandraService)
                else -> println("Unknown query type: $queryType")
            }
            
            cassandraService.close()
        } catch (e: Exception) {
            logger.error("Query failed", e)
            println("Error: ${e.message}")
        }
    }
    
    /**
     * Run a query for latest data
     */
    private fun runLatestDataQuery(cassandraService: CassandraService) {
        val uuid = parseOrFindPlantId(cassandraService)
        
        println("Querying latest data for plant $uuid using $schemaType schema")
        val results = cassandraService.queryLatestData(uuid, schemaType)
        
        displayResults(results)
    }
    
    /**
     * Run a query for a time range
     */
    private fun runTimeRangeQuery(cassandraService: CassandraService) {
        val uuid = parseOrFindPlantId(cassandraService)
        
        // Parse or generate time range
        val start = if (startTime != null) {
            Instant.parse(startTime)
        } else {
            Instant.now().minus(6, ChronoUnit.HOURS)
        }
        
        val end = if (endTime != null) {
            Instant.parse(endTime)
        } else {
            Instant.now()
        }
        
        println("Querying time range for plant $uuid using $schemaType schema")
        println("Time range: $start to $end")
        
        val results = cassandraService.queryTimeRange(uuid, start, end, schemaType)
        
        displayResults(results)
    }
    
    /**
     * Run a query for daily aggregation
     */
    private fun runDailyAggregationQuery(cassandraService: CassandraService) {
        val uuid = parseOrFindPlantId(cassandraService)
        
        val day = LocalDate.now()
        println("Querying daily aggregation for plant $uuid on $day")
        
        val results = cassandraService.queryDailyAggregates(uuid, day)
        
        // Format the results as a table
        val formatter = "| %-20s | %-15s |\n"
        println("+-----------------------+-----------------+")
        println("| Metric                | Value           |")
        println("+-----------------------+-----------------+")
        
        results.forEach { (key, value) ->
            println(String.format(formatter, key, String.format("%.2f", value)))
        }
        
        println("+-----------------------+-----------------+")
    }
    
    /**
     * Run a query for critical water levels
     */
    private fun runCriticalLevelsQuery(cassandraService: CassandraService) {
        println("Querying critical water levels using materialized view")
        
        val results = cassandraService.queryCriticalWaterLevels()
        
        displayResults(results)
    }
    
    /**
     * Run a query for station coordination
     */
    private fun runCoordinationQuery(cassandraService: CassandraService) {
        val timestamp = Instant.now()
        println("Querying station coordination at $timestamp")
        
        val results = cassandraService.queryStationCoordination(timestamp)
        
        displayResults(results)
    }
    
    /**
     * Display results in a formatted table or raw format
     */
    private fun displayResults(results: List<com.hydro.model.WaterMeasurement>) {
        if (results.isEmpty()) {
            println("No results found.")
            return
        }
        
        println("Found ${results.size} results")
        
        if (formatOutput) {
            val formatter = "| %-36s | %-28s | %-12s | %-12s | %-15s |\n"
            println("+--------------------------------------+------------------------------+--------------+--------------+-----------------+")
            println("| Plant ID                             | Timestamp                    | Water Flow   | Water Level  | Turbine Type    |")
            println("+--------------------------------------+------------------------------+--------------+--------------+-----------------+")
            
            val dateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
                .withZone(ZoneId.systemDefault())
            
            results.forEach { measurement ->
                println(String.format(
                    formatter,
                    measurement.plantId,
                    dateTimeFormatter.format(measurement.timestamp),
                    String.format("%.2f", measurement.waterFlow),
                    String.format("%.2f", measurement.waterLevel),
                    measurement.turbineType
                ))
            }
            
            println("+--------------------------------------+------------------------------+--------------+--------------+-----------------+")
        } else {
            results.forEach { println(it) }
        }
    }
    
    /**
     * Parse the provided plant ID or find an existing one
     */
    private fun parseOrFindPlantId(cassandraService: CassandraService): UUID {
        if (plantId != null) {
            try {
                return UUID.fromString(plantId)
            } catch (e: IllegalArgumentException) {
                println("Invalid UUID format: $plantId. Using random UUID.")
            }
        }
        
        // Generate a random UUID if none provided
        return UUID.randomUUID()
    }
}

/**
 * Main function for the data query tool
 */
fun main(args: Array<String>) {
    DataQueryTool().main(args)
}