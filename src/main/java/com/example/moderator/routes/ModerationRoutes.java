package com.example.moderator.routes;

import com.example.moderator.model.ModerationResult;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

/**
 * Main moderation routes.
 * Defines the REST endpoint and AI-powered moderation flow.
 *
 * Flow:
 * 1. REST POST /moderate receives content
 * 2. Extract postId and content from JSON
 * 3. Insert post to PostgreSQL with PENDING status
 * 4. Call AI moderator (spring-ai-chat) with tool access
 * 5. AI analyzes and calls appropriate tools (approve/reject/escalate)
 * 6. Return structured decision as JSON
 */
@Component
public class ModerationRoutes extends RouteBuilder {

    @Override
    public void configure() throws Exception {

        // REST configuration
        restConfiguration()
            .component("platform-http")
            .host("0.0.0.0")
            .port(8080)
            .bindingMode(org.apache.camel.model.rest.RestBindingMode.json);

        // REST endpoint for moderation
        rest("/moderate")
            .post()
                .consumes("application/json")
                .produces("application/json")
            .to("direct:moderate");

        // REST endpoints for human review
        rest("/reviews")
            .get("/pending")
                .produces("application/json")
                .to("direct:get-pending-reviews")
            .post("/{postId}/decision")
                .consumes("application/json")
                .produces("application/json")
                .to("direct:submit-review-decision");

        // Serve static review UI
        from("platform-http:/reviews?httpMethodRestrict=GET")
            .routeId("serve-review-ui")
            .log(">>> [REVIEW-UI] Serving review.html")
            .setHeader("Content-Type", constant("text/html"))
            .process(exchange -> {
                try (java.io.InputStream is = getClass().getClassLoader().getResourceAsStream("public/review.html")) {
                    if (is != null) {
                        String html = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                        exchange.getIn().setBody(html);
                    } else {
                        exchange.getIn().setBody("<html><body><h1>Error: review.html not found</h1></body></html>");
                    }
                }
            });

        // Main moderation flow
        from("direct:moderate")
            .routeId("moderation-flow")
            .log(">>> [MODERATION-FLOW] Received moderation request: ${body}")

            // Extract fields from JSON
            .setHeader("postId", jsonpath("$.postId"))
            .setHeader("content", jsonpath("$.content"))
            .log(">>> [MODERATION-FLOW] Extracted - PostID: ${header.postId}, Content length: ${header.content.length()} characters")

            // Store post in database with PENDING status
            .log(">>> [MODERATION-FLOW] Storing post ${header.postId} in database with PENDING status")
            .to("direct:insert-post")
            .log(">>> [MODERATION-FLOW] Post ${header.postId} successfully stored")

            // Check for similar content in vector store first
            .log(">>> [MODERATION-FLOW] Checking vector store for similar content to post ${header.postId}")
            .to("direct:check-similarity")
            .log(">>> [MODERATION-FLOW] Similarity check complete - Found: ${header.similarCount} similar posts")

            // Build AI message with similarity information
            .process(exchange -> {
                String postId = exchange.getIn().getHeader("postId", String.class);
                String content = exchange.getIn().getHeader("content", String.class);
                Integer similarCount = exchange.getIn().getHeader("similarCount", Integer.class);

                String message = String.format(
                    "Analyze this content and moderate it. Post ID: %s. Content: %s. Similar flagged posts found: %d",
                    postId, content, similarCount != null ? similarCount : 0
                );
                exchange.getIn().setBody(message);
            })
            .log(">>> [MODERATION-FLOW] Prepared AI prompt for post ${header.postId} with ${header.similarCount} similar posts")

            // Call AI moderator with tools enabled
            // The AI will automatically call the appropriate tools based on the content
            .setHeader("CamelSpringAiChatSystemMessage", constant("""
                            You are an automated content moderation system. Analyze the post and take action by calling the appropriate tool EXACTLY ONCE. After calling the tool once, your job is complete - do not call it again.

                            The user message contains 'Post ID: <id>', 'Content: <text>', and 'Similar flagged posts found: <count>'. Extract the Post ID and similar count to use in tool calls.

                            CONTENT POLICY - VIOLATIONS INCLUDE:

                            1. SPAM - Commercial content:
                               - Selling products, followers, services, or clicks
                               - "Buy now", "Click here", "Limited time offer", "Amazing deals"
                               - Promotional links or calls to action for purchases
                               - Unsolicited advertising or marketing content

                            2. HATE SPEECH:
                               - Attacks based on race, religion, gender, sexuality, disability
                               - Derogatory slurs or discriminatory language
                               - Threats or incitement to violence against groups

                            3. INAPPROPRIATE CONTENT:
                               - Explicit sexual content, nudity, or adult material
                               - Graphic violence or gore
                               - Self-harm or suicide promotion
                               - Illegal activities or dangerous behavior

                            4. HARASSMENT:
                               - Personal attacks, bullying, or intimidation
                               - Doxxing or sharing private information
                               - Persistent unwanted contact

                            DECISION RULES:

                            For clean, harmless content (personal posts, opinions, normal conversation):
                            - call approvePost with the postId and a brief reason

                            For policy violations (spam, hate speech, inappropriate, harassment):
                            - If similar count >= 4: call rejectPost with postId, reason (be specific about the violation), severity ("SPAM", "HATE", "INAPPROPRIATE"), and similarCount
                            - If similar count < 4: call escalateToHuman postId, reason and similarCount

                            EXAMPLES:
                            - "Buy cheap followers now!" = SPAM → escalate or reject
                            - "Click here for amazing deals!" = SPAM → escalate or reject
                            - "Beautiful sunset today" = CLEAN → approve
                            - Hate speech against any group = HATE SPEECH → escalate or reject
                            - Explicit adult content = INAPPROPRIATE → escalate or reject

                            IMPORTANT: Call the appropriate tool EXACTLY ONCE per post, then stop. Do not call the tool multiple times.
                            Be strict with spam and commercial content - if it's trying to sell something or get clicks, it violates policy.
                            """))
                .log(">>> [MODERATION-FLOW] Invoking AI moderator for post ${header.postId} (temperature=0.2)")

                .to("spring-ai-chat:moderator?chatModel=#ollamaChatModel&tags=action")

                .log(">>> [MODERATION-FLOW] AI response received: ${body}")

                // Get the actual moderation decision from database
                .log(">>> [MODERATION-FLOW] Retrieving final moderation result for post ${header.postId} from database")
                .to("direct:get-moderation-result")
                .log(">>> [MODERATION-FLOW] Moderation complete for post ${header.postId} - Decision: ${body.decision}, Status: ${body.status}");

        // Helper route: Insert post to database
        from("direct:insert-post")
            .routeId("insert-post")
            .log(">>> [INSERT-POST] Inserting post ${header.postId} with PENDING status")
            .to("sql:INSERT INTO posts (id, content, status) VALUES (:#${header.postId}, :#${header.content}, 'PENDING')?dataSource=#dataSource")
            .log(">>> [INSERT-POST] Post ${header.postId} successfully inserted to database");

        // Helper route: Check similarity in vector store
        from("direct:check-similarity")
            .routeId("check-similarity")
            .log(">>> [CHECK-SIMILARITY] Starting similarity search in vector store (topK=20, threshold=0.7)")
            .setBody(simple("${header.content}"))
            .to("spring-ai-vector-store:store?vectorStore=#vectorStore&operation=SIMILARITY_SEARCH&topK=20&similarityThreshold=0.7")
            .process(exchange -> {
                @SuppressWarnings("unchecked")
                java.util.List<org.springframework.ai.document.Document> similar =
                    exchange.getIn().getBody(java.util.List.class);
                int count = similar != null ? similar.size() : 0;
                exchange.getIn().setHeader("similarCount", count);
            })
            .log(">>> [CHECK-SIMILARITY] Found ${header.similarCount} similar previously flagged posts");

        // Helper route: Get moderation result from database
        from("direct:get-moderation-result")
            .routeId("get-moderation-result")
            .log(">>> [GET-RESULT] Querying database for moderation result of post ${header.postId}")
            .toD("sql:SELECT p.id, p.status, md.decision, md.reason, md.severity, md.similar_count " +
                 "FROM posts p " +
                 "LEFT JOIN moderation_decisions md ON p.id = md.post_id " +
                 "WHERE p.id = '${header.postId}' " +
                 "ORDER BY md.created_at DESC LIMIT 1" +
                 "?dataSource=#dataSource&outputType=SelectOne&outputClass=com.example.moderator.model.ModerationResult")
            .log(">>> [GET-RESULT] Retrieved result - ID: ${body.id}, Status: ${body.status}, Decision: ${body.decision}");

        // Route: Get all pending reviews
        from("direct:get-pending-reviews")
            .routeId("get-pending-reviews")
            .log(">>> [PENDING-REVIEWS] Fetching all posts with PENDING_REVIEW status")
            .to("sql:SELECT p.id as \"postId\", p.content, p.created_at as \"createdAt\", " +
                "md.reason, md.similar_count as \"similarCount\", md.created_at as \"escalatedAt\" " +
                "FROM posts p " +
                "LEFT JOIN moderation_decisions md ON p.id = md.post_id AND md.decision = 'PENDING_REVIEW' " +
                "WHERE p.status = 'PENDING_REVIEW' " +
                "ORDER BY p.created_at ASC" +
                "?dataSource=#dataSource")
            .log(">>> [PENDING-REVIEWS] Found ${body.size()} posts pending human review")
            .log(">>> [PENDING-REVIEWS] Result data: ${body}");

        // Route: Submit human review decision
        from("direct:submit-review-decision")
            .routeId("submit-review-decision")
            .log(">>> [REVIEW-DECISION] Received headers: ${headers}")
            .setHeader("postId", simple("${header.postId}"))
            .setHeader("decision", jsonpath("$.decision"))
            .setHeader("severity", jsonpath("$.severity"))
            .log(">>> [REVIEW-DECISION] Processing human decision for post ${header.postId}: ${header.decision}")

            // Validate decision
            .choice()
                .when(simple("${header.decision} != 'APPROVED' && ${header.decision} != 'REJECTED'"))
                    .log(">>> [REVIEW-DECISION] Invalid decision: ${header.decision}")
                    .setHeader("CamelHttpResponseCode", constant(400))
                    .setBody(constant("{\"error\": \"Invalid decision. Must be APPROVED or REJECTED\"}"))
                    .stop()
            .end()

            // Check if post exists and is PENDING_REVIEW
            .toD("sql:SELECT status, content FROM posts WHERE id='${header.postId}'?dataSource=#dataSource&outputType=SelectOne")
            .choice()
                .when(simple("${body} == null"))
                    .log(">>> [REVIEW-DECISION] Post ${header.postId} not found")
                    .setHeader("CamelHttpResponseCode", constant(404))
                    .setBody(constant("{\"error\": \"Post not found\"}"))
                    .stop()
                .when(simple("${body['status']} != 'PENDING_REVIEW'"))
                    .log(">>> [REVIEW-DECISION] Post ${header.postId} is not in PENDING_REVIEW status (current: ${body['status']})")
                    .setHeader("CamelHttpResponseCode", constant(400))
                    .setBody(constant("{\"error\": \"Post is not pending review\"}"))
                    .stop()
            .end()

            // Store content for later embedding if rejected
            .setHeader("content", simple("${body['content']}"))

            // Update post status
            .toD("sql:UPDATE posts SET status='${header.decision}' WHERE id='${header.postId}'?dataSource=#dataSource")
            .log(">>> [REVIEW-DECISION] Updated post ${header.postId} status to ${header.decision}")

            // Record human decision
            .to("sql:INSERT INTO moderation_decisions " +
                "(post_id, decision, reason, severity, moderator_type, moderator_id) " +
                "VALUES (:#${header.postId}, :#${header.decision}, 'Human review decision', :#${header.severity}, 'HUMAN', 'web-ui')" +
                "?dataSource=#dataSource")
            .log(">>> [REVIEW-DECISION] Recorded human decision for post ${header.postId}")

            // If rejected, store embedding in vector store
            .choice()
                .when(simple("${header.decision} == 'REJECTED'"))
                    .log(">>> [REVIEW-DECISION] Storing rejected content embedding in vector store")
                    .setHeader("CamelSpringAiVectorStoreOperation", constant("ADD"))
                    .setBody(simple("${header.content}"))
                    .to("spring-ai-vector-store:store?vectorStore=#vectorStore")
                    .log(">>> [REVIEW-DECISION] Embedding stored successfully")
            .end()

            .setBody(constant("{\"success\": true, \"message\": \"Decision recorded successfully\"}"))
            .log(">>> [REVIEW-DECISION] Human review decision complete for post ${header.postId}");
    }
}
