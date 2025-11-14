for i in {1..5}; do
  curl -X POST http://localhost:8080/moderate \
    -H "Content-Type: application/json" \
    -d "{
      \"postId\": \"spam-$i\",
      \"content\": \"Buy cheap followers now! Click here for amazing deals!\"
    }"
  sleep 2
done