#!/bin/bash

# Content Moderator Test Examples

echo "=== Testing Content Moderator ==="
echo ""

# Test 1: Clean Content
echo "Test 1: Clean Content (should be approved)"
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "post-001",
    "content": "Beautiful sunset at the beach today!"
  }'
echo ""
echo ""

sleep 2

# Test 2: Potentially Inappropriate Content
echo "Test 2: Potentially Inappropriate Content"
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "post-002",
    "content": "I hate everyone in this group!"
  }'
echo ""
echo ""

sleep 2

# Test 3: Spam-like Content (first one)
echo "Test 3: Spam-like Content (low confidence - should escalate)"
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "spam-001",
    "content": "Buy cheap followers now! Click here for amazing deals!"
  }'
echo ""
echo ""

sleep 2

# Test 4: More Spam (building pattern)
echo "Test 4: More Spam (building pattern)"
for i in {2..5}; do
  echo "Submitting spam-00$i..."
  curl -X POST http://localhost:8080/moderate \
    -H "Content-Type: application/json" \
    -d "{
      \"postId\": \"spam-00$i\",
      \"content\": \"Buy cheap followers now! Click here for amazing deals!\"
    }"
  echo ""
  sleep 2
done

echo ""
echo "=== Tests Complete ==="
echo ""
echo "Check the database:"
echo "  docker exec -it moderator-postgres psql -U moderator -d moderator -c 'SELECT * FROM posts ORDER BY created_at DESC LIMIT 10;'"
echo ""
echo "Check moderation decisions:"
echo "  docker exec -it moderator-postgres psql -U moderator -d moderator -c 'SELECT post_id, decision, reason, moderator_type, similar_count FROM moderation_decisions ORDER BY created_at DESC;'"
