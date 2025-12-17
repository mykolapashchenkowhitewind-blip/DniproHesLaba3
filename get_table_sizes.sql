-- Script to get size information for all tables in the current keyspace

-- First, let's get a list of all tables in the current keyspace
SELECT table_name FROM system_schema.tables WHERE keyspace_name = 'hydro_data';

-- For each table, we can get size information from system tables
-- This uses the system.size_estimates table which contains size estimation data

-- Get size estimates for all tables in the keyspace
SELECT keyspace_name, table_name, 
       SUM(mean_partition_size * partitions_count) AS estimated_bytes
FROM system.size_estimates 
WHERE keyspace_name = 'hydro_data'
GROUP BY keyspace_name, table_name;

-- Alternative method using nodetool
-- Note: You would need to run this in your terminal, not in CQL shell
-- nodetool tablestats hydro_data

-- Get the count of rows for each table
SELECT 'SELECT COUNT(*) FROM ' || keyspace_name || '.' || table_name || ';' AS count_query
FROM system_schema.tables 
WHERE keyspace_name = 'hydro_data';

-- You can run the generated COUNT queries to get the number of rows in each table