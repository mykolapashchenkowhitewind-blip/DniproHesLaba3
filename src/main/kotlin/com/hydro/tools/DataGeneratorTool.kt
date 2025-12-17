package com.hydro.tools

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.hydro.db.CassandraService
import com.hydro.generator.HydroDataGenerator
import org.slf4j.LoggerFactory
import java.time.Instant

/**
 * Tool for generating test data and loading it into Cassandra.
 */
class DataGeneratorTool : CliktCommand(name = "hydro-generator") {
    private val logger = LoggerFactory.getLogger(DataGeneratorTool::class.java)
    
    private val host: String by option(help = "Cassandra host address").default("localhost")
    private val port: Int by option(help = "Cassandra port").int().default(9042)
    private val plantCount: Int by option(help = "Number of hydroelectric plants to generate").int().default(6)
    private val days: Int by option(help = "Number of days of data to generate").int().default(30)
    private val intervalMinutes: Int by option(help = "Measurement interval in minutes").int().default(60)
    private val batchSize: Int by option(help = "Batch size for data insertion").int().default(100)
    private val cleanupExisting: Boolean by option(help = "Clean up existing data before running").flag()
    private val optimizeTables: Boolean by option(help = "Apply TimeWindowCompactionStrategy optimizations").flag()
    
    override fun run() {
        logger.info("Starting data generator tool with plants=$plantCount, days=$days, interval=$intervalMinutes min")
        
        try {
            // Initialize Cassandra connection
            val cassandraService = CassandraService(host, port)
            cassandraService.initialize()
            
            // Clean up if requested
            if (cleanupExisting) {
                logger.info("Cleaning up existing data")
                cassandraService.cleanupAllTables()
                cassandraService.initialize() // Reinitialize after cleanup
            }
            
            // Apply optimizations if requested
            if (optimizeTables) {
                logger.info("Applying table optimizations")
                cassandraService.optimizeTables()
            }
            
            // Generate test data
            logger.info("Generating test data for $plantCount plants over $days days with $intervalMinutes minute intervals")
            val generator = HydroDataGenerator()
            val (plants, measurements) = generator.generateCompleteDataset(plantCount, days, intervalMinutes)
            
            logger.info("Generated ${measurements.size} measurements for ${plants.size} plants")
            
            // Insert data in batches
            logger.info("Inserting data into Cassandra")
            val startTime = Instant.now()
            val batchedMeasurements = measurements.chunked(batchSize)
            
            batchedMeasurements.forEachIndexed { index, batch ->
                if (index % 10 == 0) {
                    logger.info("Processing batch ${index + 1}/${batchedMeasurements.size}")
                }
                cassandraService.insertMeasurementBatch(batch)
            }
            
            val insertDuration = Instant.now().epochSecond - startTime.epochSecond
            val recordsPerSecond = if (insertDuration > 0) measurements.size / insertDuration else 0
            
            logger.info("Data insertion completed in $insertDuration seconds")
            logger.info("Insertion rate: $recordsPerSecond records/second")
            
            println("\nData Generation Summary:")
            println("- Generated ${plants.size} plants")
            println("- Generated ${measurements.size} measurements")
            println("- Inserted ${batchedMeasurements.size} batches")
            println("- Insertion time: $insertDuration seconds")
            println("- Insertion rate: $recordsPerSecond records/second")
            
            // List plant IDs for reference
            println("\nGenerated Plant IDs (for use with the query tool):")
            plants.forEach { plant ->
                println("- ${plant.id}: ${plant.name}")
            }
            
            cassandraService.close()
        } catch (e: Exception) {
            logger.error("Data generation failed", e)
            println("Error: ${e.message}")
        }
    }
}

/**
 * Main function for the data generator tool
 */
fun main(args: Array<String>) {
    DataGeneratorTool().main(args)
}