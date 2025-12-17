package com.hydro

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.hydro.benchmark.QueryBenchmark
import com.hydro.db.CassandraService
import com.hydro.generator.HydroDataGenerator
import com.hydro.report.BenchmarkReporter
import org.slf4j.LoggerFactory
import java.time.Instant

/**
 * Main class for the Hydroelectric Power Plant Cassandra Benchmark application.
 */
class HydroCassandraBenchmark : CliktCommand(name = "hydro-benchmark") {
    private val logger = LoggerFactory.getLogger(HydroCassandraBenchmark::class.java)
    
    private val host: String by option(help = "Cassandra host address").default("localhost")
    private val port: Int by option(help = "Cassandra port").int().default(9042)
    private val plantCount: Int by option(help = "Number of hydroelectric plants to generate").int().default(6)
    private val days: Int by option(help = "Number of days of data to generate").int().default(30)
    private val intervalMinutes: Int by option(help = "Measurement interval in minutes").int().default(60)
    private val iterations: Int by option(help = "Number of iterations for each benchmark").int().default(20)
    private val writeBatchSize: Int by option(help = "Batch size for write operations").int().default(100)
    private val outputDirectory: String by option(help = "Output directory for reports").default("./benchmark_results")
    private val cleanupExisting: Boolean by option(help = "Clean up existing data before running").flag()
    private val optimizeTables: Boolean by option(help = "Apply TimeWindowCompactionStrategy optimizations").flag()
    
    override fun run() {
        logger.info("Starting Hydroelectric Power Plant Cassandra Benchmark")
        logger.info("Configuration: plants=$plantCount, days=$days, interval=$intervalMinutes min, iterations=$iterations")
        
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
            val batchedMeasurements = measurements.chunked(writeBatchSize)
            
            batchedMeasurements.forEachIndexed { index, batch ->
                if (index % 10 == 0) {
                    logger.info("Processing batch ${index + 1}/${batchedMeasurements.size}")
                }
                cassandraService.insertMeasurementBatch(batch)
            }
            
            val insertDuration = Instant.now().epochSecond - startTime.epochSecond
            logger.info("Data insertion completed in $insertDuration seconds")
            
            // Run benchmarks
            logger.info("Running performance benchmarks")
            val benchmark = QueryBenchmark(cassandraService)
            val results = benchmark.runCompleteBenchmark(
                plants,
                measurements.take(writeBatchSize),  // Use a subset for write benchmarks
                iterations,
                writeBatchSize
            )
            
            // Generate reports
            logger.info("Generating benchmark reports")
            val reporter = BenchmarkReporter(outputDirectory)
            reporter.generateReport(results)
            reporter.generateRecommendations(results)
            
            logger.info("Benchmark completed successfully. Results available in $outputDirectory")
        } catch (e: Exception) {
            logger.error("Benchmark failed", e)
            throw e
        }
    }
}

/**
 * Application entry point
 */
fun main(args: Array<String>) {
    HydroCassandraBenchmark().main(args)
}