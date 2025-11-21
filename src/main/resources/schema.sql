-- Content Moderator Database Schema

-- Table: posts
-- Stores all submitted posts with their current status
CREATE TABLE IF NOT EXISTS posts (
    id VARCHAR(255) PRIMARY KEY,
    content TEXT NOT NULL,
    status VARCHAR(50) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'PENDING_REVIEW')),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Index for querying by status
CREATE INDEX IF NOT EXISTS idx_posts_status ON posts(status);
CREATE INDEX IF NOT EXISTS idx_posts_created_at ON posts(created_at DESC);

-- Table: moderation_decisions
-- Records all moderation decisions made by AI or humans
CREATE TABLE IF NOT EXISTS moderation_decisions (
    id SERIAL PRIMARY KEY,
    post_id VARCHAR(255) NOT NULL,
    decision VARCHAR(50) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED', 'PENDING_REVIEW')),
    reason TEXT NOT NULL,
    severity VARCHAR(50) CHECK (severity IN ('SPAM', 'HATE', 'INAPPROPRIATE', '') OR severity IS NULL),
    similar_count INTEGER,
    moderator_type VARCHAR(50) NOT NULL CHECK (moderator_type IN ('AI', 'HUMAN')),
    moderator_id VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for analytics queries
CREATE INDEX IF NOT EXISTS idx_moderation_decisions_post_id ON moderation_decisions(post_id);
CREATE INDEX IF NOT EXISTS idx_moderation_decisions_decision ON moderation_decisions(decision);
CREATE INDEX IF NOT EXISTS idx_moderation_decisions_moderator_type ON moderation_decisions(moderator_type);
CREATE INDEX IF NOT EXISTS idx_moderation_decisions_created_at ON moderation_decisions(created_at DESC);

-- Comments
COMMENT ON TABLE posts IS 'All submitted posts with their moderation status';
COMMENT ON TABLE moderation_decisions IS 'Audit trail of all moderation decisions';
COMMENT ON COLUMN moderation_decisions.similar_count IS 'Number of similar flagged posts found (for spam detection)';
COMMENT ON COLUMN moderation_decisions.moderator_type IS 'AI for automated decisions, HUMAN for manual review';
