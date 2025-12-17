package com.hydro.report

import com.hydro.benchmark.BenchmarkResult
import com.hydro.benchmark.BenchmarkResults
import com.hydro.db.SchemaType
import org.jfree.chart.ChartFactory
import org.jfree.chart.ChartUtils
import org.jfree.chart.JFreeChart
import org.jfree.chart.plot.PlotOrientation
import org.jfree.data.category.DefaultCategoryDataset
import org.slf4j.LoggerFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Class for generating benchmark reports and visualizations.
 */
class BenchmarkReporter(private val outputDirectory: String) {
    private val logger = LoggerFactory.getLogger(BenchmarkReporter::class.java)
    
    init {
        // Ensure output directory exists
        val directory = File(outputDirectory)
        if (!directory.exists()) {
            directory.mkdirs()
        }
    }
    
    /**
     * Generate a complete report from benchmark results
     */
    fun generateReport(results: BenchmarkResults) {
        logger.info("Generating benchmark report in $outputDirectory")
        
        // Generate schema comparison table
        generateSchemaComparisonTable(results)
        
        // Generate query-specific tables
        generateQueryPerformanceTable(results)
        
        // Generate charts
        generateLatencyBarChart(results)
        generateQueryTypeBarChart(results)
        
        logger.info("Report generation completed")
    }
    
    /**
     * Generate a table comparing performance metrics across schemas
     */
    private fun generateSchemaComparisonTable(results: BenchmarkResults): String {
        val tableBuilder = StringBuilder()
        
        tableBuilder.appendLine("# Schema Performance Comparison\n")
        tableBuilder.appendLine("| Schema Type | Write Speed (ops/s) | Read Latency (ms) | p95 Latency (ms) | p99 Latency (ms) | Records Count |")
        tableBuilder.appendLine("|-------------|---------------------|-------------------|------------------|------------------|--------------|")
        
        // Simple schema
        val simpleLatestData = results.latestDataQuery[SchemaType.SIMPLE] ?: throw IllegalStateException("Missing data for Simple schema")
        tableBuilder.appendLine("|Simple|${results.writePerformance.throughput}|${simpleLatestData.avgLatencyMs}|${simpleLatestData.p95LatencyMs}|${simpleLatestData.p99LatencyMs}|${simpleLatestData.recordCount}|")
        
        // Hourly schema
        val hourlyLatestData = results.latestDataQuery[SchemaType.HOURLY] ?: throw IllegalStateException("Missing data for Hourly schema")
        tableBuilder.appendLine("|Hourly|${results.writePerformance.throughput}|${hourlyLatestData.avgLatencyMs}|${hourlyLatestData.p95LatencyMs}|${hourlyLatestData.p99LatencyMs}|${hourlyLatestData.recordCount}|")
        
        // Daily schema
        val dailyLatestData = results.latestDataQuery[SchemaType.DAILY] ?: throw IllegalStateException("Missing data for Daily schema")
        tableBuilder.appendLine("|Daily|${results.writePerformance.throughput}|${dailyLatestData.avgLatencyMs}|${dailyLatestData.p95LatencyMs}|${dailyLatestData.p99LatencyMs}|${dailyLatestData.recordCount}|")
        
        // Write the table to file
        val outputFile = File("$outputDirectory/schema_comparison.md")
        outputFile.writeText(tableBuilder.toString())
        
        return tableBuilder.toString()
    }
    
    /**
     * Generate a table comparing query performance across schemas
     */
    private fun generateQueryPerformanceTable(results: BenchmarkResults): String {
        val tableBuilder = StringBuilder()
        
        tableBuilder.appendLine("# Query Performance by Schema Type\n")
        tableBuilder.appendLine("| Query Type | Simple (ms) | Hourly (ms) | Daily (ms) |")
        tableBuilder.appendLine("|------------|-------------|-------------|------------|")
        
        // Latest data query
        val latestSimple = results.latestDataQuery[SchemaType.SIMPLE]?.avgLatencyMs ?: 0
        val latestHourly = results.latestDataQuery[SchemaType.HOURLY]?.avgLatencyMs ?: 0
        val latestDaily = results.latestDataQuery[SchemaType.DAILY]?.avgLatencyMs ?: 0
        tableBuilder.appendLine("|Latest Data|$latestSimple|$latestHourly|$latestDaily|")
        
        // Time range query
        val rangeSimple = results.timeRangeQuery[SchemaType.SIMPLE]?.avgLatencyMs ?: 0
        val rangeHourly = results.timeRangeQuery[SchemaType.HOURLY]?.avgLatencyMs ?: 0
        val rangeDaily = results.timeRangeQuery[SchemaType.DAILY]?.avgLatencyMs ?: 0
        tableBuilder.appendLine("|Time Range|$rangeSimple|$rangeHourly|$rangeDaily|")
        
        // Daily aggregation query (only applies to daily schema directly)
        val aggLatency = results.dailyAggregationQuery.avgLatencyMs
        tableBuilder.appendLine("|Daily Aggregation|N/A|N/A|$aggLatency|")
        
        // Materialized view query (only applies to simple schema with materialized view)
        val mvLatency = results.materializedViewQuery.avgLatencyMs
        tableBuilder.appendLine("|Materialized View|$mvLatency|N/A|N/A|")
        
        // Write the table to file
        val outputFile = File("$outputDirectory/query_performance.md")
        outputFile.writeText(tableBuilder.toString())
        
        return tableBuilder.toString()
    }
    
    /**
     * Generate a bar chart comparing latency across schemas
     */
    private fun generateLatencyBarChart(results: BenchmarkResults) {
        val dataset = DefaultCategoryDataset()
        
        // Add avg latency data
        dataset.addValue(results.latestDataQuery[SchemaType.SIMPLE]?.avgLatencyMs?.toDouble() ?: 0.0, "Average Latency", "Simple")
        dataset.addValue(results.latestDataQuery[SchemaType.HOURLY]?.avgLatencyMs?.toDouble() ?: 0.0, "Average Latency", "Hourly")
        dataset.addValue(results.latestDataQuery[SchemaType.DAILY]?.avgLatencyMs?.toDouble() ?: 0.0, "Average Latency", "Daily")
        
        // Add p95 latency data
        dataset.addValue(results.latestDataQuery[SchemaType.SIMPLE]?.p95LatencyMs?.toDouble() ?: 0.0, "p95 Latency", "Simple")
        dataset.addValue(results.latestDataQuery[SchemaType.HOURLY]?.p95LatencyMs?.toDouble() ?: 0.0, "p95 Latency", "Hourly")
        dataset.addValue(results.latestDataQuery[SchemaType.DAILY]?.p95LatencyMs?.toDouble() ?: 0.0, "p95 Latency", "Daily")
        
        // Add p99 latency data
        dataset.addValue(results.latestDataQuery[SchemaType.SIMPLE]?.p99LatencyMs?.toDouble() ?: 0.0, "p99 Latency", "Simple")
        dataset.addValue(results.latestDataQuery[SchemaType.HOURLY]?.p99LatencyMs?.toDouble() ?: 0.0, "p99 Latency", "Hourly")
        dataset.addValue(results.latestDataQuery[SchemaType.DAILY]?.p99LatencyMs?.toDouble() ?: 0.0, "p99 Latency", "Daily")
        
        val chart = ChartFactory.createBarChart(
            "Latency Comparison by Schema Type",
            "Schema Type",
            "Latency (ms)",
            dataset,
            PlotOrientation.VERTICAL,
            true,
            true,
            false
        )
        
        saveChart(chart, "latency_comparison.png")
    }
    
    /**
     * Generate a bar chart comparing query types across schemas
     */
    private fun generateQueryTypeBarChart(results: BenchmarkResults) {
        val dataset = DefaultCategoryDataset()
        
        // Add latest data query latency
        dataset.addValue(results.latestDataQuery[SchemaType.SIMPLE]?.avgLatencyMs?.toDouble() ?: 0.0, "Simple Schema", "Latest Data")
        dataset.addValue(results.latestDataQuery[SchemaType.HOURLY]?.avgLatencyMs?.toDouble() ?: 0.0, "Hourly Schema", "Latest Data")
        dataset.addValue(results.latestDataQuery[SchemaType.DAILY]?.avgLatencyMs?.toDouble() ?: 0.0, "Daily Schema", "Latest Data")
        
        // Add time range query latency
        dataset.addValue(results.timeRangeQuery[SchemaType.SIMPLE]?.avgLatencyMs?.toDouble() ?: 0.0, "Simple Schema", "Time Range")
        dataset.addValue(results.timeRangeQuery[SchemaType.HOURLY]?.avgLatencyMs?.toDouble() ?: 0.0, "Hourly Schema", "Time Range")
        dataset.addValue(results.timeRangeQuery[SchemaType.DAILY]?.avgLatencyMs?.toDouble() ?: 0.0, "Daily Schema", "Time Range")
        
        // Add daily aggregation and materialized view queries
        dataset.addValue(results.dailyAggregationQuery.avgLatencyMs.toDouble(), "Daily Schema", "Daily Aggregation")
        dataset.addValue(results.materializedViewQuery.avgLatencyMs.toDouble(), "Simple Schema", "Materialized View")
        
        val chart = ChartFactory.createBarChart(
            "Query Performance by Type and Schema",
            "Query Type",
            "Latency (ms)",
            dataset,
            PlotOrientation.VERTICAL,
            true,
            true,
            false
        )
        
        saveChart(chart, "query_performance.png")
    }
    
    /**
     * Save a chart to a file
     */
    private fun saveChart(chart: JFreeChart, filename: String) {
        try {
            val outputFile = File("$outputDirectory/$filename")
            FileOutputStream(outputFile).use { out ->
                ChartUtils.writeChartAsPNG(out, chart, 800, 600)
            }
            logger.info("Chart saved: $filename")
        } catch (e: Exception) {
            logger.error("Failed to save chart: $filename", e)
        }
    }
    
    /**
     * Generate a summary with recommendations based on the benchmark results
     */
    fun generateRecommendations(results: BenchmarkResults): String {
        val builder = StringBuilder()
        
        builder.appendLine("# Recommendations for Hydroelectric Plant Data Storage\n")
        
        // Determine the best schema for different use cases based on benchmark results
        val latestDataPerformance = determineLowestLatencySchema(results.latestDataQuery)
        val timeRangePerformance = determineLowestLatencySchema(results.timeRangeQuery)
        
        builder.appendLine("## Performance Summary\n")
        builder.appendLine("Based on the benchmark results, we've identified the following performance characteristics:\n")
        
        builder.appendLine("- **Write Performance**: ${results.writePerformance.throughput} operations per second")
        builder.appendLine("- **Best Schema for Latest Data**: $latestDataPerformance")
        builder.appendLine("- **Best Schema for Time Range Queries**: $timeRangePerformance")
        builder.appendLine("- **Daily Aggregation Performance**: ${results.dailyAggregationQuery.avgLatencyMs} ms average latency")
        builder.appendLine("- **Materialized View Performance**: ${results.materializedViewQuery.avgLatencyMs} ms average latency\n")
        
        builder.appendLine("## Recommendations\n")
        
        // Make specific recommendations for hydroelectric plants based on variant requirements
        builder.appendLine("For Hydroelectric Plants of the Dnieper Cascade:\n")
        
        val recommendedSchema = if (timeRangePerformance == SchemaType.DAILY) {
            "Daily Schema"
        } else if (timeRangePerformance == SchemaType.HOURLY) {
            "Hourly Schema"
        } else {
            "Simple Schema with Materialized Views"
        }
        
        builder.appendLine("1. **Recommended Primary Schema**: $recommendedSchema")
        builder.appendLine("   - This schema provides the best overall performance for the slow-changing nature of hydroelectric plant data")
        builder.appendLine("   - Optimizes for the most common query patterns in hydroelectric monitoring")
        
        builder.appendLine("\n2. **Bucketing Strategy**:")
        if (recommendedSchema.contains("Daily")) {
            builder.appendLine("   - Daily bucketing is optimal for hydroelectric plants due to their stable operating parameters")
            builder.appendLine("   - This approach results in manageable partition sizes while supporting efficient time-based queries")
        } else if (recommendedSchema.contains("Hourly")) {
            builder.appendLine("   - Hourly bucketing provides a good balance between partition size and query flexibility")
            builder.appendLine("   - Suitable for plants where parameter changes need to be monitored at a finer granularity")
        }
        
        builder.appendLine("\n3. **Materialized Views**:")
        builder.appendLine("   - Maintain a materialized view for critical water levels to enable efficient alerts and monitoring")
        builder.appendLine("   - The station coordination view facilitates cross-plant analysis in the cascade")
        
        builder.appendLine("\n4. **Optimizations**:")
        builder.appendLine("   - Implement TimeWindowCompactionStrategy to optimize storage of time series data")
        builder.appendLine("   - For production, configure with a replication factor of at least 3 for data durability")
        builder.appendLine("   - Consider TTL (Time To Live) settings for older data that can be archived or aggregated")
        
        // Write recommendations to file
        val outputFile = File("$outputDirectory/recommendations.md")
        outputFile.writeText(builder.toString())
        
        return builder.toString()
    }
    
    /**
     * Determine which schema has the lowest average latency
     */
    private fun determineLowestLatencySchema(queryResults: Map<SchemaType, BenchmarkResult>): SchemaType {
        return queryResults.entries
            .minByOrNull { it.value.avgLatencyMs }
            ?.key ?: SchemaType.SIMPLE
    }
}