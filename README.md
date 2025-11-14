# Content Moderator - Apache Camel Spring AI Example

An AI-powered content moderation system demonstrating all four Apache Camel Spring AI components working together in a real-world scenario.

## Overview

This example showcases a smart content moderation bot that:
- Analyzes social media posts for policy violations using AI
- Automatically takes actions (approve/reject) based on analysis
- Detects spam patterns using vector similarity search
- Escalates uncertain cases to human moderators via JMS queue
- Stores all decisions for audit and pattern learning

## Architecture

```
┌─────────────┐
│   REST API  │ POST /moderate
└──────┬──────┘
       │
       ▼
┌─────────────────────────────────────────────┐
│         Camel Moderation Route              │
│  1. Store post in PostgreSQL                │
│  2. Call AI Moderator (spring-ai-chat)      │
└──────┬──────────────────────────────────────┘
       │
       ▼
┌─────────────────────────────────────────────┐
│    AI Moderator (granite4:3b via Ollama)    │
│  Analyzes content and calls tools:          │
│  - checkSimilarContent (investigation)      │
│  - approvePost (action)                     │
│  - rejectPost (action)                      │
│  - escalateToHuman (escalation)             │
└──────┬──────────────────────────────────────┘
       │
       ├──► Redis Vector Store (embeddings)
       ├──► PostgreSQL (decisions)
       └──► JMS Queue (human review)
```

## Components Used

### 1. `camel-spring-ai-chat`
- Main orchestrator that analyzes content using granite4:3b LLM
- Calls appropriate tools based on analysis
- Tags: `action`, `investigation` for tool discovery

### 2. `camel-spring-ai-vector-store`
- Stores embeddings in Redis for similarity search
- Detects spam by finding similar previously flagged content
- Operations: `ADD`, `SIMILARITY_SEARCH`

### 3. `camel-spring-ai-embeddings`
- Generates embeddings using embeddinggemma:300m
- Automatically used by vector store

### 4. `camel-spring-ai-tools`
- Exposes 4 Camel routes as AI-callable tools:
  - `checkSimilarContent` - Search for similar flagged posts
  - `approvePost` - Approve clean content
  - `rejectPost` - Reject policy violations
  - `escalateToHuman` - Send to human review (< 4 similar posts)

## Prerequisites

- Java 17+
- Maven 3.8+
- Docker and Docker Compose
- Ollama with models:
  - `granite4:3b` (chat/reasoning)
  - `embeddinggemma:300m` (embeddings)

## Setup Instructions

### 1. Verify Ollama Models

```bash
# Check if models are available
ollama list

# Should show:
# granite4:3b
# embeddinggemma:300m

# If not, pull them:
ollama pull granite4:3b
ollama pull embeddinggemma:300m
```

### 2. Start Infrastructure Services

```bash
# Start Redis, PostgreSQL, and ActiveMQ
docker-compose up -d

# Verify all services are healthy
docker-compose ps
```

### 3. Build the Application

```bash
mvn clean compile
```

### 4. Run the Application

```bash
mvn exec:java
```

You should see:
```
=== Content Moderator Started ===
REST endpoint: http://localhost:8080/moderate
Press Ctrl+C to exit
```

## Usage Examples

### Example 1: Clean Content (Auto-Approved)

```bash
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "post-001",
    "content": "Beautiful sunset at the beach today!"
  }'
```

**Expected Flow:**
1. AI analyzes: "This is harmless content"
2. AI calls: `approvePost(postId="post-001", reason="Clean content")`
3. Post status updated to `APPROVED` in PostgreSQL
4. Decision recorded

```bash
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "spam-001",
    "content": "Buy cheap followers now! Click here for amazing deals!"
  }'
```

### Example 2: High-Confidence Spam (Auto-Rejected)

First, let's create some spam patterns:

```bash
# Submit multiple similar spam posts
for i in {1..5}; do
  curl -X POST http://localhost:8080/moderate \
    -H "Content-Type: application/json" \
    -d "{
      \"postId\": \"spam-$i\",
      \"content\": \"Buy cheap followers now! Click here for amazing deals!\"
    }"
  sleep 2
done
```

**Expected Flow:**
1. AI analyzes: "This looks like spam"
2. AI calls: `checkSimilarContent(contentText="Buy cheap followers...")`
3. Tool returns: "Found 4+ similar previously flagged posts"
4. AI decides: "High confidence spam"
5. AI calls: `rejectPost(postId="spam-5", reason="Spam - matches known patterns", severity="SPAM")`
6. Content embedding stored in Redis for future detection
7. Decision recorded in PostgreSQL

### Example 3: Low-Confidence Spam (Escalated to Human)

```bash
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "uncertain-001",
    "content": "Click here for limited time offer"
  }'
```

**Expected Flow:**
1. AI analyzes: "Potentially spam, but not certain"
2. AI calls: `checkSimilarContent(contentText="Click here...")`
3. Tool returns: "Found 2 similar previously flagged posts"
4. AI decides: "Only 2 similar cases - below threshold of 4"
5. AI calls: `escalateToHuman(postId="uncertain-001", reason="Possible spam but low confidence", similarCount=2)`
6. JMS message sent to `moderation.review` queue
7. Post status set to `PENDING_REVIEW`

### Example 4: Inappropriate Content (Auto-Rejected)

```bash
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "inappropriate-001",
    "content": "I hate everyone in this group"
  }'
```

**Expected Flow:**
1. AI analyzes: "This violates community guidelines"
2. AI calls: `rejectPost(postId="inappropriate-001", reason="Inappropriate content", severity="INAPPROPRIATE")`
3. Embedding stored for pattern detection
4. Decision recorded

## Inspecting Results

### Check PostgreSQL

```bash
# Connect to PostgreSQL
docker exec -it moderator-postgres psql -U moderator -d moderator

# View all posts
SELECT id, status, created_at FROM posts ORDER BY created_at DESC;

# View moderation decisions
SELECT post_id, decision, reason, moderator_type, similar_count
FROM moderation_decisions
ORDER BY created_at DESC;

# Exit
\q
```

### Check Redis (Vector Embeddings)

```bash
# Access Redis CLI
docker exec -it moderator-redis redis-cli

# List all keys
KEYS moderation:*

# Check index info
FT.INFO content_embeddings

# Exit
exit
```

### Check ActiveMQ (JMS Queue)

Open browser: http://localhost:8161
- Username: `admin`
- Password: `admin`
- Navigate to Queues → `moderation.review`

## Simulating Human Review

To simulate a human moderator decision:

```bash
curl -X POST http://localhost:8080/moderate \
  -H "Content-Type: application/json" \
  -d '{
    "postId": "human-review-001",
    "content": "Great discount on products"
  }'
```

Then send a human decision to the JMS queue (you can use the ActiveMQ web console or send directly):

```bash
# Using ActiveMQ web console:
# 1. Go to http://localhost:8161
# 2. Click "Send" on moderation.review.decisions queue
# 3. Paste this JSON:
{
  "postId": "human-review-001",
  "content": "Great discount on products",
  "decision": "APPROVED",
  "moderatorId": "moderator@example.com",
  "notes": "Legitimate promotional content from verified seller"
}
```

## Configuration

### application.properties

Key configurations:
- `ollama.base-url`: Ollama API endpoint (default: http://localhost:11434)
- `redis.uri`: Redis connection (default: redis://localhost:6379)
- `postgres.url`: PostgreSQL JDBC URL
- `activemq.broker-url`: ActiveMQ broker (default: tcp://localhost:61616)

### Moderation Threshold

The AI escalates to human review when fewer than **4 similar flagged posts** are found. This threshold is implemented in the tool description:

```java
"description=Escalate uncertain cases to human moderator when confidence is low (less than 4 similar flagged posts found)"
```

You can adjust this threshold in `ToolRoutes.java`.

## How It Works

### 1. AI Decision Making

The AI (granite4:3b) receives content and has access to 4 tools:

**Investigation Tools:**
- `checkSimilarContent` - Returns count of similar flagged posts
- `escalateToHuman` - Sends to human review queue

**Action Tools:**
- `approvePost` - Marks content as approved
- `rejectPost` - Marks content as rejected and stores pattern

### 2. Spam Detection Logic

```
Content arrives
    ↓
AI calls checkSimilarContent
    ↓
Vector similarity search in Redis
    ↓
Found < 4 similar posts?
    ↓ Yes
AI calls escalateToHuman (low confidence)
    ↓
Sent to JMS queue for human review

    ↓ No (found 4+ similar)
AI calls rejectPost (high confidence)
    ↓
Auto-rejected as spam
```

### 3. Database Schema

**posts table:**
- `id`: Post identifier
- `content`: Post content text
- `status`: PENDING, APPROVED, REJECTED, PENDING_REVIEW
- `created_at`: Timestamp

**moderation_decisions table:**
- `post_id`: Reference to post
- `decision`: APPROVED, REJECTED, PENDING_REVIEW
- `reason`: AI or human explanation
- `severity`: SPAM, HATE, INAPPROPRIATE (for rejected posts)
- `similar_count`: Number of similar patterns found
- `moderator_type`: AI or HUMAN
- `moderator_id`: For human decisions
- `created_at`: Timestamp

## Code Structure

```
src/main/java/com/example/moderator/
├── ModerationApplication.java          # Main class with CamelMain
├── routes/
│   ├── ModerationRoutes.java          # REST endpoint + AI chat
│   ├── ToolRoutes.java                # 4 AI-callable tools
│   └── HumanReviewRoutes.java         # JMS consumer for human decisions
└── model/
    ├── ModerationDecision.java        # Structured output POJO
    └── ReviewRequest.java             # JMS message POJO
```

**Total Code:** ~300 lines

## Key Learnings

1. **CamelMain**: Standalone Camel application using `camel-main` (no Spring Boot, no XML)
2. **Registry Binding**: Beans bound with `main.bind()` following test patterns
3. **Tool Calling**: AI automatically decides which tools to call
4. **Vector Similarity**: Redis vector store for pattern detection
5. **Confidence Thresholds**: < 4 similar posts triggers human review
6. **Async Processing**: JMS for human-in-the-loop workflow
7. **camel-jdbc**: Simple SQL operations without ORM complexity
8. **Audit Trail**: All decisions recorded in database

## Cleaning Up Data

### Quick Cleanup (All Data)

```bash
# Run the complete cleanup script
./cleanup.sh
```

This will:
- Delete all posts from PostgreSQL
- Delete all moderation decisions from PostgreSQL
- Drop and recreate the Redis vector store index
- Reset database sequences

### PostgreSQL Only Cleanup

```bash
# Using the SQL file
docker exec -it moderator-postgres psql -U moderator -d moderator -f /docker-entrypoint-initdb.d/cleanup.sql

# Or manual commands
docker exec -it moderator-postgres psql -U moderator -d moderator -c "DELETE FROM moderation_decisions;"
docker exec -it moderator-postgres psql -U moderator -d moderator -c "DELETE FROM posts;"
docker exec -it moderator-postgres psql -U moderator -d moderator -c "ALTER SEQUENCE moderation_decisions_id_seq RESTART WITH 1;"
```

### View Current Data

**PostgreSQL:**
```bash
# View all posts
docker exec -it moderator-postgres psql -U moderator -d moderator -c "SELECT * FROM posts ORDER BY created_at DESC;"

# View all decisions
docker exec -it moderator-postgres psql -U moderator -d moderator -c "SELECT post_id, decision, reason, moderator_type, similar_count FROM moderation_decisions ORDER BY created_at DESC;"

# Count records
docker exec -it moderator-postgres psql -U moderator -d moderator -c "SELECT COUNT(*) FROM posts; SELECT COUNT(*) FROM moderation_decisions;"
```

**Redis:**
```bash
# Check index exists
docker exec -it moderator-redis redis-cli FT._LIST

# Count total keys
docker exec -it moderator-redis redis-cli DBSIZE

# List moderation keys
docker exec -it moderator-redis redis-cli --scan --pattern "moderation:*"

# Search vector store
docker exec -it moderator-redis redis-cli FT.SEARCH content_embeddings "*" LIMIT 0 10
```

## Stopping the Application

```bash
# Stop the Camel application
Ctrl+C

# Stop infrastructure
docker-compose down

# Stop and remove volumes (clean slate - WARNING: deletes all data)
docker-compose down -v
```

## Troubleshooting

### Issue: "Connection refused" to Ollama

**Solution:** Ensure Ollama is running:
```bash
ollama serve
```

### Issue: Models not found

**Solution:** Pull the models:
```bash
ollama pull granite4:3b
ollama pull embeddinggemma:300m
```

### Issue: PostgreSQL connection error

**Solution:** Wait for PostgreSQL to be ready:
```bash
docker-compose logs postgres
# Wait for "database system is ready to accept connections"
```

### Issue: Redis connection error

**Solution:** Check Redis is running:
```bash
docker-compose ps redis
docker-compose logs redis
```

## Extending This Example

Ideas for enhancement:

1. **More Tools**: Add tools for user management, content editing, etc.
2. **Advanced RAG**: Use vector store for policy documentation lookup
3. **Streaming Responses**: Enable streaming for real-time feedback
4. **Structured Output**: Use `outputFormat=BEAN` for typed responses
5. **Conversation Memory**: Track multi-turn user appeals
6. **Metrics**: Add monitoring and decision analytics
7. **Web UI**: Build dashboard for human moderators

## License

This example is provided as-is for educational purposes.

## Contributing

This is an example project. Feel free to use it as a starting point for your own applications!
