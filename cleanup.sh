#!/bin/bash

# Cleanup script for Content Moderator
# Clears all data from PostgreSQL and Redis

echo "=== Content Moderator Cleanup Script ==="
echo ""

# Cleanup PostgreSQL
echo "1. Cleaning up PostgreSQL..."
echo "   - Deleting all moderation decisions..."
docker exec -it moderator-postgres psql -U moderator -d moderator -c "DELETE FROM moderation_decisions;"

echo "   - Deleting all posts..."
docker exec -it moderator-postgres psql -U moderator -d moderator -c "DELETE FROM posts;"

echo "   - Resetting sequences..."
docker exec -it moderator-postgres psql -U moderator -d moderator -c "ALTER SEQUENCE moderation_decisions_id_seq RESTART WITH 1;"

echo ""

# Cleanup Redis
echo "2. Cleaning up Redis..."
echo "   - Deleting vector store index and data..."
docker exec -it moderator-redis redis-cli FT.DROPINDEX content_embeddings DD
echo "   - Deleting all moderation keys..."
docker exec -it moderator-redis redis-cli --scan --pattern "moderation:*" | xargs -L 1000 docker exec -i moderator-redis redis-cli DEL

echo ""

# Show status
echo "3. Verifying cleanup..."
echo ""
echo "PostgreSQL posts count:"
docker exec -it moderator-postgres psql -U moderator -d moderator -c "SELECT COUNT(*) FROM posts;"

echo ""
echo "PostgreSQL moderation decisions count:"
docker exec -it moderator-postgres psql -U moderator -d moderator -c "SELECT COUNT(*) FROM moderation_decisions;"

echo ""
echo "Redis keys count:"
docker exec -it moderator-redis redis-cli DBSIZE

echo ""
echo "=== Cleanup Complete ==="
echo ""
echo "Note: The Redis vector store index will be recreated automatically when the application starts."
