# Cassandra Schema Optimization for Hydroelectric Power Plants

## Overview

This project implements and benchmarks different Apache Cassandra schema designs for storing time series data from hydroelectric power plants. It is specifically designed for variant 3 (Hydroelectric Power Plants of the Dnieper Cascade) with its unique characteristics:

- Slow-changing data (predominantly hourly updates)
- Key metrics: water flow rate, water level, turbine type
- Multiple plants in a cascade that need coordination

## Features

- Three different schema designs:
  - Simple Schema (all data in one partition)
  - Hourly Schema (time-bucketed by hours)
  - Daily Schema (time-bucketed by days with aggregation)
- Materialized Views for:
  - Critical water level monitoring
  - Station coordination
- Realistic data generation for hydroelectric plants
- Comprehensive benchmarking:
  - Write throughput
  - Read latency (average, p95, p99)
  - Query performance by type and schema
  - Storage efficiency
- Performance optimization using TimeWindowCompactionStrategy
- Detailed reporting with visualizations

## Prerequisites

- Docker and Docker Compose
- JDK 17 or higher
- Gradle

## Setup and Running

### 1. Start Cassandra

Start the Cassandra container using Docker Compose:

```bash
docker-compose up -d
```

This will start a Cassandra instance accessible at localhost:9042.

### 2. Build the Application

Build the application using Gradle:

```bash
./gradlew build
```

### 3. Run the Tools

#### 3.1 Data Generation Tool

Generate test data without running benchmarks:

```bash
./gradlew runGenerator --args="--plantCount 6 --days 30 --intervalMinutes 60 --batchSize 100 --cleanupExisting --optimizeTables"
```

#### 3.2 Data Query Tool

Query the data manually to explore and test:

```bash
# Query latest data
./gradlew runQuery --args="--schemaType simple --queryType latest --formatOutput"

# Query time range (6 hours)
./gradlew runQuery --args="--schemaType hourly --queryType range --formatOutput"

# Query daily aggregation
./gradlew runQuery --args="--queryType daily --plantId YOUR_PLANT_ID_HERE"

# Query critical water levels (materialized view)
./gradlew runQuery --args="--queryType critical --formatOutput"
```

#### 3.3 Full Benchmark

Run the complete benchmark suite:

```bash
./gradlew run --args="--host localhost --port 9042"
```

Or with custom settings:

```bash
./gradlew run --args="--plant-count 6 --days 30 --interval-minutes 60 --write-batch-size 100 --output-directory ./benchmark_results --optimize-tables"
```

### Command-line Options

#### Benchmark Application Options

- `--host`: Cassandra host address (default: localhost)
- `--port`: Cassandra port (default: 9042)
- `--plantCount`: Number of hydroelectric plants to generate (default: 6)
- `--days`: Number of days of data to generate (default: 30)
- `--intervalMinutes`: Measurement interval in minutes (default: 60)
- `--iterations`: Number of iterations for each benchmark (default: 20)
- `--writeBatchSize`: Batch size for write operations (default: 100)
- `--outputDirectory`: Output directory for reports (default: ./benchmark_results)
- `--cleanupExisting`: Clean up existing data before running (flag)
- `--optimizeTables`: Apply TimeWindowCompactionStrategy optimizations (flag)

#### Data Generator Tool Options

- `--host`: Cassandra host address (default: localhost)
- `--port`: Cassandra port (default: 9042)
- `--plantCount`: Number of hydroelectric plants to generate (default: 6)
- `--days`: Number of days of data to generate (default: 30)
- `--intervalMinutes`: Measurement interval in minutes (default: 60)
- `--batchSize`: Batch size for data insertion (default: 100)
- `--cleanupExisting`: Clean up existing data before running (flag)
- `--optimizeTables`: Apply TimeWindowCompactionStrategy optimizations (flag)

#### Data Query Tool Options

- `--host`: Cassandra host address (default: localhost)
- `--port`: Cassandra port (default: 9042)
- `--schemaType`: Schema type to query (simple, hourly, daily) (default: simple)
- `--queryType`: Query type to run (latest, range, daily, critical, coordination) (default: latest)
- `--plantId`: Plant ID to query (UUID format)
- `--startTime`: Start time for range query (ISO-8601 format)
- `--endTime`: End time for range query (ISO-8601 format)
- `--formatOutput`: Format output as table (flag)

## Project Structure

- `src/main/kotlin/com/hydro/model/`: Data model classes
- `src/main/kotlin/com/hydro/schema/`: Cassandra schema definitions
- `src/main/kotlin/com/hydro/db/`: Cassandra connection and query services
- `src/main/kotlin/com/hydro/generator/`: Test data generation
- `src/main/kotlin/com/hydro/benchmark/`: Performance benchmarking
- `src/main/kotlin/com/hydro/report/`: Result reporting and visualization
- `src/main/kotlin/com/hydro/tools/`: Command-line tools for data operations
- `src/main/kotlin/com/hydro/HydroCassandraBenchmark.kt`: Main benchmark application

### Command-line Tools

The project includes several specialized command-line tools:

1. **Main Benchmark Application** (`HydroCassandraBenchmark.kt`): Runs the full benchmark suite with data generation, insertion, and performance testing.

2. **Data Generator Tool** (`DataGeneratorTool.kt`): Generates test data and loads it into Cassandra without running benchmarks. Useful for preparing the database for manual testing.

3. **Data Query Tool** (`DataQueryTool.kt`): Allows you to manually query the data using different schemas and query types. Helpful for exploring and validating the data model.

## Results

After running the benchmark, you'll find the following results in the output directory:

- `schema_comparison.md`: Table comparing schema performance
- `query_performance.md`: Table comparing query performance across schemas
- `recommendations.md`: Analysis and recommendations
- `latency_comparison.png`: Bar chart of latency metrics
- `query_performance.png`: Bar chart of query performance

You can use these results to determine the most efficient schema design for your specific use case.

## References

- [Apache Cassandra Documentation](https://cassandra.apache.org/doc/latest/)
- [DataStax Java Driver for Apache Cassandra](https://docs.datastax.com/en/developer/java-driver/4.15/)
- [Time Series Data Modeling in Cassandra](https://www.datastax.com/blog/time-series-data-modeling-apache-cassandra)