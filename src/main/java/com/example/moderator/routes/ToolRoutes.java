package com.example.moderator.routes;

import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.springai.vectorstore.SpringAiVectorStoreHeaders;
import org.apache.camel.component.springai.vectorstore.SpringAiVectorStoreOperation;
import org.springframework.stereotype.Component;

/**
 * Tool routes - exposes Camel routes as AI-callable tools.
 *
 * These routes are called by the AI based on the content analysis:
 * 1. approvePost - Approves clean content (action)
 * 2. rejectPost - Rejects policy-violating content (action)
 * 3. escalateToHuman - Escalates uncertain cases to human review (action)
 */
@Component
public class ToolRoutes extends RouteBuilder {

    @Override
    public void configure() throws Exception {

        // Tool 1: Approve post
        from("spring-ai-tools:approvePost?" +
                "tags=action&" +
                "description=Approve a post that does not violate community guidelines&" +
                "parameter.postId=string&" +
                "parameter.reason=string")
                .routeId("tool-approve-post")
                .log(">>> [TOOL-APPROVE] AI invoked approvePost tool for postId: ${header.postId}")
                .log(">>> [TOOL-APPROVE] Reason: ${header.reason}")

                // Check if post is already processed (not PENDING)
                .toD("sql:SELECT status FROM posts WHERE id='${header.postId}'?dataSource=#dataSource&outputType=SelectOne")
                .choice()
                    .when(simple("${body} != 'PENDING'"))
                        .log(">>> [TOOL-APPROVE] Post ${header.postId} already processed with status ${body} - ignoring duplicate tool call")
                        .setBody(constant("Post already processed - ignoring duplicate call"))
                        .stop()
                .end()

                // Update post status
                .setProperty("status", constant("APPROVED"))
                .log(">>> [TOOL-APPROVE] Updating post ${header.postId} status to APPROVED")
                .to("direct:update-post-status")

                // Insert moderation decision
                .setProperty("decision", constant("APPROVED"))
                .setProperty("severity", constant(null))
                .log(">>> [TOOL-APPROVE] Recording APPROVED decision for post ${header.postId}")
                .to("direct:insert-decision")

                .log(">>> [TOOL-APPROVE] Post ${header.postId} approved successfully")
                .setBody(constant("Post approved successfully"));

        // Tool 2: Reject post
        from("spring-ai-tools:rejectPost?" +
                "tags=action&" +
                "description=Reject a post that violates community guidelines (spam, hate speech, or inappropriate content)&" +
                "parameter.postId=string&" +
                "parameter.content=string&" +
                "parameter.content.required=true&" +
                "parameter.postId.required=true&" +
                "parameter.reason=string&" +
                "parameter.severity=string&" +
                "parameter.severity.description=Enum with possible values SPAM, HATE, INAPPROPRIATE" +
                "parameter.similarCount=number")
                .routeId("tool-reject-post")
                .log(">>> [TOOL-REJECT] AI invoked rejectPost tool for postId: ${header.postId}")
                .log(">>> [TOOL-REJECT] Severity: ${header.severity}, Similar count: ${header.similarCount}")
                .log(">>> [TOOL-REJECT] Reason: ${header.reason}")

                // Check if post is already processed (not PENDING)
                .toD("sql:SELECT status FROM posts WHERE id='${header.postId}'?dataSource=#dataSource&outputType=SelectOne")
                .choice()
                    .when(simple("${body} != 'PENDING'"))
                        .log(">>> [TOOL-REJECT] Post ${header.postId} already processed with status ${body} - ignoring duplicate tool call")
                        .setBody(constant("Post already processed - ignoring duplicate call"))
                        .stop()
                .end()

                // Update post status
                .setProperty("status", constant("REJECTED"))
                .log(">>> [TOOL-REJECT] Updating post ${header.postId} status to REJECTED")
                .to("direct:update-post-status")

                // Insert moderation decision
                .setProperty("decision", constant("REJECTED"))
                .setProperty("severity", simple("${header.severity}"))
                .log(">>> [TOOL-REJECT] Recording REJECTED decision with severity: ${exchangeProperty.severity}")
                .to("direct:insert-decision")

                // Store content embedding in vector store for future similarity detection
                .log(">>> [TOOL-REJECT] Storing rejected content embedding in vector store for pattern detection")
                .setHeader(SpringAiVectorStoreHeaders.OPERATION, constant(SpringAiVectorStoreOperation.ADD))
                .setBody(simple("${header.content}"))
                .to("spring-ai-vector-store:store?vectorStore=#vectorStore")
                .log(">>> [TOOL-REJECT] Embedding stored successfully - Future similar content will be auto-detected")

                .setBody(constant("Post rejected and stored for pattern detection"));

        // Tool 3: Escalate to human review
        from("spring-ai-tools:escalateToHuman?" +
                "tags=action&" +
                "description=Escalate uncertain cases to human moderator when confidence is low (less than 4 similar flagged posts found)&" +
                "parameter.postId=string&" +
                "parameter.reason=string&" +
                "parameter.similarCount=number")
                .routeId("tool-escalate-human")
                .log(">>> [TOOL-ESCALATE] AI invoked escalateToHuman tool for postId: ${header.postId}")
                .log(">>> [TOOL-ESCALATE] Similar count: ${header.similarCount} (below threshold for auto-decision)")
                .log(">>> [TOOL-ESCALATE] Reason: ${header.reason}")

                // Update post status
                .setProperty("status", constant("PENDING_REVIEW"))
                .log(">>> [TOOL-ESCALATE] Updating post ${header.postId} status to PENDING_REVIEW")
                .to("direct:update-post-status")

                // Insert moderation decision
                .setProperty("decision", constant("PENDING_REVIEW"))
                .setProperty("severity", constant(null))
                .log(">>> [TOOL-ESCALATE] Recording PENDING_REVIEW decision")
                .to("direct:insert-decision")

                .log(">>> [TOOL-ESCALATE] Post escalated to human review - accessible via web UI")
                .setBody(constant("Escalated to human moderator - awaiting review via web interface"));

        // Helper route: Update post status
        from("direct:update-post-status")
                .routeId("update-post-status")
                .log(">>> [UPDATE-STATUS] Updating post ${header.postId} to status: ${exchangeProperty.status}")
                .toD("sql:UPDATE posts SET status='${exchangeProperty.status}' WHERE id='${header.postId}'?dataSource=#dataSource")
                .log(">>> [UPDATE-STATUS] Post ${header.postId} status successfully updated to ${exchangeProperty.status}");

        // Helper route: Insert moderation decision
        from("direct:insert-decision")
                .routeId("insert-decision")
                .log(">>> [INSERT-DECISION] Preparing moderation decision record for post ${header.postId}")
                .process(exchange -> {
                    // Set default reason if null
                    if (exchange.getIn().getHeader("reason") == null) {
                        exchange.getIn().setHeader("reason", "No reason provided");
                    }
                    // Copy exchange properties to headers so SQL can access them
                    exchange.getIn().setHeader("decision", exchange.getProperty("decision"));
                    exchange.getIn().setHeader("severity", exchange.getProperty("severity"));
                })
                .log(">>> [INSERT-DECISION] Inserting decision: ${header.decision}, Moderator: AI, Severity: ${header.severity}")
                .to("sql:INSERT INTO moderation_decisions " +
                    "(post_id, decision, reason, severity, similar_count, moderator_type) " +
                    "VALUES (:#${header.postId}, :#${header.decision}, :#${header.reason}, :#${header.severity}, :#${header.similarCount}, 'AI')" +
                    "?dataSource=#dataSource")
                .log(">>> [INSERT-DECISION] Moderation decision successfully recorded for ${header.postId}");
    }
}
