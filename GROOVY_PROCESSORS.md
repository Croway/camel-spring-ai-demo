# Groovy Processors Migration

## Overview

All Java-based Camel processors have been converted to Groovy scripts for easier modification without requiring recompilation.

## Benefits of Groovy Processors

1. **No Recompilation** - Edit scripts and restart the application
2. **Simpler Syntax** - Groovy is more concise than Java
3. **Dynamic Changes** - Modify behavior without rebuild
4. **Easy Testing** - Can test scripts in isolation
5. **Reduced Boilerplate** - No need for Spring beans, annotations, or imports

## Groovy Scripts Created

### 1. reviewHtmlProcessor.groovy
**Location:** `src/main/resources/scripts/reviewHtmlProcessor.groovy`

**Purpose:** Serves the review.html file from classpath

**Code:**
```groovy
def is = this.class.classLoader.getResourceAsStream("public/review.html")
if (is != null) {
    def html = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
    request.body = html
} else {
    request.body = "<html><body><h1>Error: review.html not found</h1></body></html>"
}
```

### 2. aiMessageBuilder.groovy
**Location:** `src/main/resources/scripts/aiMessageBuilder.groovy`

**Purpose:** Builds AI prompt message with post details and similarity count

**Code:**
```groovy
def postId = request.headers['postId']
def content = request.headers['content']
def similarCount = request.headers['similarCount'] ?: 0

def message = "Analyze this content and moderate it. Post ID: ${postId}. Content: ${content}. Similar flagged posts found: ${similarCount}"
request.body = message
```

### 3. similarityCountProcessor.groovy
**Location:** `src/main/resources/scripts/similarityCountProcessor.groovy`

**Purpose:** Extracts count from vector store similarity search results

**Code:**
```groovy
def similar = request.body
def count = (similar != null && similar instanceof List) ? similar.size() : 0
request.headers['similarCount'] = count
```

### 4. decisionProcessor.groovy
**Location:** `src/main/resources/scripts/decisionProcessor.groovy`

**Purpose:** Prepares moderation decision data for database insertion

**Code:**
```groovy
// Set default reason if null
if (request.headers['reason'] == null) {
    request.headers['reason'] = "No reason provided"
}

// Copy exchange properties to headers so SQL can access them
request.headers['decision'] = exchange.getProperty('decision')
request.headers['severity'] = exchange.getProperty('severity')
```

## YAML Route Integration

In YAML routes, Groovy scripts are referenced using the `language` component:

```yaml
- to: "language:groovy:resource:classpath:scripts/scriptName.groovy"
```

**Example:**
```yaml
- route:
    id: "my-route"
    from:
      uri: "direct:start"
      steps:
        - to: "language:groovy:resource:classpath:scripts/myProcessor.groovy"
```

**Important:** The correct URI format is:
```
language:groovy:resource:classpath:scripts/filename.groovy
```

This uses the Camel Language component to execute external Groovy scripts.

## Groovy Script API

Groovy processors have access to:

- `exchange` - The Camel Exchange object
- `request` - Shorthand for `exchange.in`
- `request.body` - Get/set message body
- `request.headers` - Get/set headers (Map)
- `request.headers['headerName']` - Access specific header
- `exchange.getProperty('name')` - Get exchange property
- `exchange.setProperty('name', value)` - Set exchange property

## Java Processor Status

The original Java processor classes are still in the codebase but **disabled**:
- `@Component` annotation commented out
- Javadoc added pointing to Groovy replacement
- Kept for reference/comparison

**Files:**
- `src/main/java/com/example/moderator/processor/ReviewHtmlProcessor.java` (disabled)
- `src/main/java/com/example/moderator/processor/AiMessageBuilder.java` (disabled)
- `src/main/java/com/example/moderator/processor/SimilarityCountProcessor.java` (disabled)
- `src/main/java/com/example/moderator/processor/DecisionProcessor.java` (disabled)

## Dependencies

Added to `pom.xml`:
```xml
<dependency>
    <groupId>org.apache.camel.springboot</groupId>
    <artifactId>camel-groovy-starter</artifactId>
</dependency>
```

## Testing

Build verification:
```bash
mvn clean compile
# BUILD SUCCESS ✓
# Copying 11 resources (includes 4 Groovy scripts)
```

Verify scripts copied:
```bash
ls target/classes/scripts/
# aiMessageBuilder.groovy
# decisionProcessor.groovy
# reviewHtmlProcessor.groovy
# similarityCountProcessor.groovy
```

## Migration from Java to Groovy

If you want to create a new Groovy processor:

1. **Create Groovy script** in `src/main/resources/scripts/`
2. **Access variables:**
   - Use `request.body` instead of `exchange.getIn().getBody()`
   - Use `request.headers['name']` instead of `exchange.getIn().getHeader("name")`
3. **Reference in YAML:**
   ```yaml
   - to: "language:groovy:resource:classpath:scripts/yourScript.groovy"
   ```

## Example: Converting Java to Groovy

**Java (Before):**
```java
@Component
public class MyProcessor implements Processor {
    @Override
    public void process(Exchange exchange) throws Exception {
        String header = exchange.getIn().getHeader("myHeader", String.class);
        String body = exchange.getIn().getBody(String.class);
        exchange.getIn().setBody("Processed: " + header + " - " + body);
    }
}
```

**Groovy (After):**
```groovy
def header = request.headers['myHeader']
def body = request.body
request.body = "Processed: ${header} - ${body}"
```

## Rollback to Java Processors

If needed, you can revert to Java processors:

1. Uncomment `@Component` in Java processor classes
2. Change YAML routes from:
   ```yaml
   - to: "language:groovy:resource:classpath:scripts/myScript.groovy"
   ```
   To:
   ```yaml
   - process:
       ref: "myProcessorBeanName"
   ```
3. Remove `camel-groovy-starter` dependency (optional)

## Best Practices

1. **Keep scripts focused** - One responsibility per script
2. **Use meaningful names** - Match the purpose clearly
3. **Document complex logic** - Add comments for clarity
4. **Test thoroughly** - Scripts can have runtime errors
5. **Version control** - Track script changes like code

## Advantages Over Java

| Aspect | Java Processor | Groovy Script |
|--------|---------------|---------------|
| Edit & Test | Recompile required | Restart only |
| Lines of Code | ~20-30 | ~5-10 |
| Dependencies | Spring, Camel imports | None needed |
| Configuration | @Component, bean names | File reference |
| Syntax | Verbose | Concise |

## Performance Considerations

- Groovy scripts are compiled on first use and cached
- Performance impact is negligible for most use cases
- For high-throughput scenarios, benchmark both approaches
