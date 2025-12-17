-- Comprehensive script to analyze table sizes for Hydroelectric Power Plants data

-- 1. Get list of all tables in the hydro_data keyspace
SELECT keyspace_name, table_name 
FROM system_schema.tables 
WHERE keyspace_name = 'hydro_data';

-- 2. Get size estimates for all tables
-- Shows estimated size in bytes and MB
SELECT keyspace_name, table_name,
       SUM(mean_partition_size * partitions_count) AS estimated_bytes,
       ROUND(SUM(mean_partition_size * partitions_count) / 1024 / 1024, 2) AS estimated_mb
FROM system.size_estimates 
WHERE keyspace_name = 'hydro_data'
GROUP BY keyspace_name, table_name;

-- 3. Get partition information (partition count, average size)
SELECT keyspace_name, table_name,
       COUNT(*) AS partition_count,
       AVG(partitions_count) AS avg_partitions_per_range,
       AVG(mean_partition_size) AS avg_partition_size_bytes,
       ROUND(AVG(mean_partition_size) / 1024, 2) AS avg_partition_size_kb
FROM system.size_estimates
WHERE keyspace_name = 'hydro_data'
GROUP BY keyspace_name, table_name;

-- 4. Count rows in each table (you may need to run these separately)
-- Generate COUNT queries for each table
SELECT 'SELECT COUNT(*) AS row_count FROM hydro_data.' || table_name || ';' AS count_query
FROM system_schema.tables
WHERE keyspace_name = 'hydro_data';

-- 5. Generate compression info queries for each table
SELECT 'SELECT table_name, compression FROM system_schema.tables WHERE keyspace_name = ''hydro_data'' AND table_name = ''' || table_name || ''';' AS compression_query
FROM system_schema.tables
WHERE keyspace_name = 'hydro_data';

-- 6. Table access patterns analysis (based on your lab requirements)
-- For hourly and daily measurements tables

-- Get data for the last hour
SELECT 'SELECT * FROM hydro_data.' || table_name || ' WHERE timestamp > dateOf(now()) - 1h LIMIT 10;' AS recent_data_query
FROM system_schema.tables
WHERE keyspace_name = 'hydro_data';

-- Get data for a 6-hour range (performance test requirement 4.2)
SELECT 'SELECT * FROM hydro_data.' || table_name || ' WHERE timestamp > ''2025-12-17 00:00:00'' AND timestamp < ''2025-12-17 06:00:00'' LIMIT 10;' AS range_query
FROM system_schema.tables
WHERE keyspace_name = 'hydro_data';

-- 7. Column storage information
SELECT table_name, column_name, type
FROM system_schema.columns
WHERE keyspace_name = 'hydro_data'
ORDER BY table_name, column_name;

-- Note: For complete disk space usage, you would typically use nodetool tablestats command:
-- nodetool tablestats hydro_data