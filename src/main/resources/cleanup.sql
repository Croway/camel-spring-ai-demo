-- Cleanup script for PostgreSQL database
-- Run with: docker exec -it moderator-postgres psql -U moderator -d moderator -f cleanup.sql

-- Display current state
\echo '=== Current Database State ==='
\echo 'Posts count:'
SELECT COUNT(*) FROM posts;

\echo ''
\echo 'Moderation decisions count:'
SELECT COUNT(*) FROM moderation_decisions;

\echo ''
\echo '=== Starting Cleanup ==='

-- Delete all moderation decisions
DELETE FROM moderation_decisions;

-- Delete all posts
DELETE FROM posts;

-- Reset sequences
ALTER SEQUENCE moderation_decisions_id_seq RESTART WITH 1;

\echo ''
\echo '=== Cleanup Complete ==='
\echo ''
\echo 'Final counts:'
SELECT 'Posts' AS table_name, COUNT(*) AS count FROM posts
UNION ALL
SELECT 'Moderation Decisions' AS table_name, COUNT(*) AS count FROM moderation_decisions;
