package com.hydro.schema

/**
 * Class containing CQL definitions for all tables and materialized views used in the application.
 */
object CassandraSchemaDefinition {
    // Keyspace definition
    val KEYSPACE_DEFINITION = """
        CREATE KEYSPACE IF NOT EXISTS hydro_data
        WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1};
    """.trimIndent()
    
    val USE_KEYSPACE = "USE hydro_data;"
    
    // Simple Schema - All data in one partition
    val SIMPLE_SCHEMA_TABLE = """
        CREATE TABLE IF NOT EXISTS hydro_measurements_simple (
            plant_id UUID,
            timestamp TIMESTAMP,
            water_flow FLOAT,
            water_level FLOAT,
            turbine_type TEXT,
            PRIMARY KEY (plant_id, timestamp)
        ) WITH CLUSTERING ORDER BY (timestamp DESC);
    """.trimIndent()
    
    // Hourly Schema - Group by hours
    val HOURLY_SCHEMA_TABLE = """
        CREATE TABLE IF NOT EXISTS hydro_measurements_hourly (
            plant_id UUID,
            hour_bucket TIMESTAMP,
            timestamp TIMESTAMP,
            water_flow FLOAT,
            water_level FLOAT,
            turbine_type TEXT,
            PRIMARY KEY ((plant_id, hour_bucket), timestamp)
        ) WITH CLUSTERING ORDER BY (timestamp DESC);
    """.trimIndent()
    
    // Daily Schema - Group by days
    val DAILY_SCHEMA_TABLE = """
        CREATE TABLE IF NOT EXISTS hydro_measurements_daily (
            plant_id UUID,
            day_bucket DATE,
            timestamp TIMESTAMP,
            water_flow FLOAT,
            water_level FLOAT,
            turbine_type TEXT,
            PRIMARY KEY ((plant_id, day_bucket), timestamp)
        ) WITH CLUSTERING ORDER BY (timestamp DESC);
    """.trimIndent()
    
    // Daily Aggregation Table
    val DAILY_AGGREGATES_TABLE = """
        CREATE TABLE IF NOT EXISTS hydro_daily_aggregates (
            plant_id UUID,
            day_bucket DATE,
            min_water_flow FLOAT,
            max_water_flow FLOAT,
            avg_water_flow FLOAT,
            min_water_level FLOAT,
            max_water_level FLOAT,
            avg_water_level FLOAT,
            PRIMARY KEY (plant_id, day_bucket)
        ) WITH CLUSTERING ORDER BY (day_bucket DESC);
    """.trimIndent()
    
    // Materialized View for critical water levels
    val CRITICAL_WATER_LEVELS_VIEW = """
        CREATE MATERIALIZED VIEW IF NOT EXISTS critical_water_levels AS
        SELECT plant_id, timestamp, water_level, water_flow, turbine_type
        FROM hydro_measurements_simple
        WHERE plant_id IS NOT NULL AND timestamp IS NOT NULL AND water_level IS NOT NULL AND water_level > 75.0
        PRIMARY KEY (plant_id, water_level, timestamp)
        WITH CLUSTERING ORDER BY (water_level DESC, timestamp DESC);
    """.trimIndent()
    
    // Materialized View for station coordination
    val STATIONS_COORDINATION_VIEW = """
        CREATE MATERIALIZED VIEW IF NOT EXISTS stations_coordination AS
        SELECT plant_id, timestamp, water_flow, water_level, turbine_type
        FROM hydro_measurements_simple
        WHERE plant_id IS NOT NULL AND timestamp IS NOT NULL
        PRIMARY KEY (timestamp, plant_id)
        WITH CLUSTERING ORDER BY (timestamp DESC);
    """.trimIndent()
    
    // Function to drop all tables and views for cleanup
    val DROP_ALL_TABLES = """
        DROP MATERIALIZED VIEW IF EXISTS critical_water_levels;
        DROP MATERIALIZED VIEW IF EXISTS stations_coordination;
        DROP TABLE IF EXISTS hydro_measurements_simple;
        DROP TABLE IF EXISTS hydro_measurements_hourly;
        DROP TABLE IF EXISTS hydro_measurements_daily;
        DROP TABLE IF EXISTS hydro_daily_aggregates;
    """.trimIndent()
    
    // Time Window Compaction Strategy - Optimization for time series data
    val OPTIMIZE_SIMPLE_SCHEMA_TWCS = """
        ALTER TABLE hydro_measurements_simple WITH compaction = {
            'class': 'TimeWindowCompactionStrategy',
            'compaction_window_size': 1,
            'compaction_window_unit': 'DAYS'
        };
    """.trimIndent()
    
    val OPTIMIZE_HOURLY_SCHEMA_TWCS = """
        ALTER TABLE hydro_measurements_hourly WITH compaction = {
            'class': 'TimeWindowCompactionStrategy',
            'compaction_window_size': 1,
            'compaction_window_unit': 'DAYS'
        };
    """.trimIndent()
    
    val OPTIMIZE_DAILY_SCHEMA_TWCS = """
        ALTER TABLE hydro_measurements_daily WITH compaction = {
            'class': 'TimeWindowCompactionStrategy',
            'compaction_window_size': 7,
            'compaction_window_unit': 'DAYS'
        };
    """.trimIndent()
}