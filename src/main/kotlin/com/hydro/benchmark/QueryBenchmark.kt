package com.hydro.benchmark

import com.codahale.metrics.Histogram
import com.codahale.metrics.MetricRegistry
import com.codahale.metrics.Snapshot
import com.hydro.db.CassandraService
import com.hydro.db.SchemaType
import com.hydro.model.HydroPlant
import com.hydro.model.WaterMeasurement
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.*
import kotlin.system.measureTimeMillis

/**
 * Class for benchmarking Cassandra query performance across different schema designs.
 */
class QueryBenchmark(private val cassandraService: CassandraService) {
    private val logger = LoggerFactory.getLogger(QueryBenchmark::class.java)
    private val metrics = MetricRegistry()
    
    // Histograms for tracking latency distributions
    private val simpleSchemaLatency = metrics.histogram("simple-schema-latency")
    private val hourlySchemaLatency = metrics.histogram("hourly-schema-latency")
    private val dailySchemaLatency = metrics.histogram("daily-schema-latency")
    
    // Write performance tracking
    private val writeLatency = metrics.histogram("write-latency")
    
    /**
     * Benchmark the latest data query (last hour) for all schema types
     */
    fun benchmarkLatestDataQuery(plantId: UUID, iterations: Int = 20): Map<SchemaType, BenchmarkResult> {
        logger.info("Benchmarking latest data query for all schemas ($iterations iterations)")
        
        val results = mutableMapOf<SchemaType, BenchmarkResult>()
        
        // Benchmark each schema type
        SchemaType.values().forEach { schemaType ->
            logger.info("Testing $schemaType schema")
            
            val latencyHistogram = when (schemaType) {
                SchemaType.SIMPLE -> simpleSchemaLatency
                SchemaType.HOURLY -> hourlySchemaLatency
                SchemaType.DAILY -> dailySchemaLatency
            }
            
            var totalRecords = 0
            
            repeat(iterations) { i ->
                val timeMillis = measureTimeMillis {
                    val records = cassandraService.queryLatestData(plantId, schemaType)
                    totalRecords += records.size
                }
                
                latencyHistogram.update(timeMillis)
                logger.debug("Iteration $i for $schemaType: $timeMillis ms, ${totalRecords / (i + 1)} avg records")
            }
            
            results[schemaType] = createBenchmarkResult(
                latencyHistogram,
                totalRecords / iterations
            )
        }
        
        return results
    }
    
    /**
     * Benchmark the time range query (6 hours) for all schema types
     */
    fun benchmarkTimeRangeQuery(plantId: UUID, iterations: Int = 20): Map<SchemaType, BenchmarkResult> {
        logger.info("Benchmarking time range query for all schemas ($iterations iterations)")
        
        val results = mutableMapOf<SchemaType, BenchmarkResult>()
        
        // Define time range (6 hours ago to now)
        val endTime = Instant.now()
        val startTime = endTime.minus(Duration.ofHours(6))
        
        // Benchmark each schema type
        SchemaType.values().forEach { schemaType ->
            logger.info("Testing $schemaType schema")
            
            val latencyHistogram = when (schemaType) {
                SchemaType.SIMPLE -> simpleSchemaLatency
                SchemaType.HOURLY -> hourlySchemaLatency
                SchemaType.DAILY -> dailySchemaLatency
            }
            
            var totalRecords = 0
            
            repeat(iterations) { i ->
                val timeMillis = measureTimeMillis {
                    val records = cassandraService.queryTimeRange(plantId, startTime, endTime, schemaType)
                    totalRecords += records.size
                }
                
                latencyHistogram.update(timeMillis)
                logger.debug("Iteration $i for $schemaType: $timeMillis ms, ${totalRecords / (i + 1)} avg records")
            }
            
            results[schemaType] = createBenchmarkResult(
                latencyHistogram,
                totalRecords / iterations
            )
        }
        
        return results
    }
    
    /**
     * Benchmark the daily aggregation query
     */
    fun benchmarkDailyAggregationQuery(plantId: UUID, iterations: Int = 20): BenchmarkResult {
        logger.info("Benchmarking daily aggregation query ($iterations iterations)")
        
        val latencyHistogram = metrics.histogram("daily-aggregation-latency")
        var totalResults = 0
        
        val today = LocalDate.now()
        
        repeat(iterations) { i ->
            val timeMillis = measureTimeMillis {
                val results = cassandraService.queryDailyAggregates(plantId, today)
                totalResults += results.size
            }
            
            latencyHistogram.update(timeMillis)
            logger.debug("Iteration $i: $timeMillis ms")
        }
        
        return createBenchmarkResult(latencyHistogram, totalResults / iterations)
    }
    
    /**
     * Benchmark materialized view query
     */
    fun benchmarkMaterializedViewQuery(iterations: Int = 20): BenchmarkResult {
        logger.info("Benchmarking materialized view query ($iterations iterations)")
        
        val latencyHistogram = metrics.histogram("mv-query-latency")
        var totalRecords = 0
        
        repeat(iterations) { i ->
            val timeMillis = measureTimeMillis {
                val records = cassandraService.queryCriticalWaterLevels()
                totalRecords += records.size
            }
            
            latencyHistogram.update(timeMillis)
            logger.debug("Iteration $i: $timeMillis ms, ${totalRecords / (i + 1)} avg records")
        }
        
        return createBenchmarkResult(latencyHistogram, totalRecords / iterations)
    }
    
    /**
     * Benchmark write performance by inserting a batch of measurements
     */
    fun benchmarkWritePerformance(
        measurements: List<WaterMeasurement>,
        batchSize: Int = 100,
        iterations: Int = 10
    ): BenchmarkResult {
        logger.info("Benchmarking write performance ($iterations iterations with batch size $batchSize)")
        
        var recordsProcessed = 0
        val chunkedMeasurements = measurements.chunked(batchSize)
        
        repeat(iterations) { i ->
            val batchIndex = i % chunkedMeasurements.size
            val batch = chunkedMeasurements[batchIndex]
            
            val timeMillis = measureTimeMillis {
                cassandraService.insertMeasurementBatch(batch)
            }
            
            writeLatency.update(timeMillis)
            recordsProcessed += batch.size
            
            // Calculate ops per second
            val opsPerSecond = if (timeMillis > 0) (batch.size * 1000.0 / timeMillis).toInt() else 0
            logger.debug("Batch $i: $timeMillis ms, $opsPerSecond ops/s")
        }
        
        val result = createBenchmarkResult(writeLatency, recordsProcessed / iterations)
        
        // Add write throughput metric
        val avgWriteTimeMs = writeLatency.snapshot.mean
        val writeThroughput = if (avgWriteTimeMs > 0) (batchSize * 1000.0 / avgWriteTimeMs).toInt() else 0
        return result.copy(throughput = writeThroughput)
    }
    
    /**
     * Create a benchmark result from a histogram of latency measurements
     */
    private fun createBenchmarkResult(histogram: Histogram, recordCount: Int): BenchmarkResult {
        val snapshot = histogram.snapshot
        
        return BenchmarkResult(
            avgLatencyMs = snapshot.mean.toLong(),
            p95LatencyMs = snapshot.get95thPercentile().toLong(),
            p99LatencyMs = snapshot.get99thPercentile().toLong(),
            maxLatencyMs = snapshot.max,
            minLatencyMs = snapshot.min,
            recordCount = recordCount,
            throughput = 0  // Will be calculated separately for write benchmarks
        )
    }
    
    /**
     * Run a complete benchmark with all query types
     */
    fun runCompleteBenchmark(
        plants: List<HydroPlant>,
        measurements: List<WaterMeasurement>,
        iterations: Int = 20,
        writeBatchSize: Int = 100
    ): BenchmarkResults {
        if (plants.isEmpty()) {
            throw IllegalArgumentException("No plants provided for benchmarking")
        }
        
        logger.info("Running complete benchmark suite with $iterations iterations per test")
        
        // Select a random plant for queries
        val selectedPlant = plants.random()
        logger.info("Selected plant for benchmarks: ${selectedPlant.name}")
        
        // Run all benchmarks
        val writePerformance = benchmarkWritePerformance(measurements, writeBatchSize, iterations)
        val latestDataResults = benchmarkLatestDataQuery(selectedPlant.id, iterations)
        val timeRangeResults = benchmarkTimeRangeQuery(selectedPlant.id, iterations)
        val aggregationResult = benchmarkDailyAggregationQuery(selectedPlant.id, iterations)
        val mvQueryResult = benchmarkMaterializedViewQuery(iterations)
        
        return BenchmarkResults(
            writePerformance = writePerformance,
            latestDataQuery = latestDataResults,
            timeRangeQuery = timeRangeResults,
            dailyAggregationQuery = aggregationResult,
            materializedViewQuery = mvQueryResult
        )
    }
}

/**
 * Data class representing a benchmark result for a single query type
 */
data class BenchmarkResult(
    val avgLatencyMs: Long,
    val p95LatencyMs: Long,
    val p99LatencyMs: Long,
    val maxLatencyMs: Long,
    val minLatencyMs: Long,
    val recordCount: Int,
    val throughput: Int  // Records per second (for write benchmarks)
)

/**
 * Data class representing results from all benchmark types
 */
data class BenchmarkResults(
    val writePerformance: BenchmarkResult,
    val latestDataQuery: Map<SchemaType, BenchmarkResult>,
    val timeRangeQuery: Map<SchemaType, BenchmarkResult>,
    val dailyAggregationQuery: BenchmarkResult,
    val materializedViewQuery: BenchmarkResult
)