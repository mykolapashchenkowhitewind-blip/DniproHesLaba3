-- Create keyspace
CREATE KEYSPACE IF NOT EXISTS hydro_data
    WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1};

-- Use the keyspace
USE hydro_data;

-- Simple Schema - All data in one partition
CREATE TABLE IF NOT EXISTS hydro_measurements_simple (
     plant_id UUID,
     timestamp TIMESTAMP,
     water_flow FLOAT,
     water_level FLOAT,
     turbine_type TEXT,
     PRIMARY KEY (plant_id, timestamp)
) WITH CLUSTERING ORDER BY (timestamp DESC);

-- Hourly Schema - Group by hours
CREATE TABLE IF NOT EXISTS hydro_measurements_hourly (
     plant_id     UUID,
     hour_bucket  TIMESTAMP,
     timestamp    TIMESTAMP,
     water_flow   FLOAT,
     water_level  FLOAT,
     turbine_type TEXT,
     PRIMARY KEY ((plant_id, hour_bucket), timestamp)
) WITH CLUSTERING ORDER BY (timestamp DESC);

-- Daily Schema - Group by days
CREATE TABLE IF NOT EXISTS hydro_measurements_daily (
    plant_id UUID,
    day_bucket DATE,
    timestamp TIMESTAMP,
    water_flow FLOAT,
    water_level FLOAT,
    turbine_type TEXT,
    PRIMARY KEY ((plant_id, day_bucket), timestamp)
) WITH CLUSTERING ORDER BY (timestamp DESC);

-- Daily Aggregation Table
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

-- Materialized View for critical water levels (wrapped in a try-catch in the script)
CREATE MATERIALIZED VIEW IF NOT EXISTS critical_water_levels AS
SELECT plant_id, timestamp, water_level, water_flow, turbine_type
FROM hydro_measurements_simple
WHERE plant_id IS NOT NULL AND timestamp IS NOT NULL AND water_level IS NOT NULL
PRIMARY KEY (plant_id, water_level, timestamp)
WITH CLUSTERING ORDER BY (water_level DESC, timestamp DESC);

-- Materialized View for station coordination
CREATE MATERIALIZED VIEW IF NOT EXISTS stations_coordination AS
SELECT plant_id, timestamp, water_flow, water_level, turbine_type
FROM hydro_measurements_simple
WHERE plant_id IS NOT NULL AND timestamp IS NOT NULL
PRIMARY KEY (plant_id, timestamp)
WITH CLUSTERING ORDER BY (timestamp DESC);