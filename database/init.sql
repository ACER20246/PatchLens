CREATE EXTENSION IF NOT EXISTS vector;

-- 通用 updated_at 自动更新触发器函数
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 1. 接入的代码仓库表
CREATE TABLE repository (
    id               BIGSERIAL PRIMARY KEY,
    platform         VARCHAR(16)  NOT NULL,
    owner            VARCHAR(128) NOT NULL,
    name             VARCHAR(128) NOT NULL,
    last_indexed_sha VARCHAR(64),
    sync_status      VARCHAR(32)  NOT NULL DEFAULT 'INIT', -- INIT / SYNCING / READY / FAILED
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (platform, owner, name)
);

CREATE TRIGGER trg_repository_updated_at
    BEFORE UPDATE ON repository
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- 2. AST 代码切片与向量表 (pgvector)
CREATE TABLE code_chunk (
    id          BIGSERIAL PRIMARY KEY,
    repo_id     BIGINT       NOT NULL REFERENCES repository(id) ON DELETE CASCADE,
    file_path   VARCHAR(512) NOT NULL,
    symbol_name VARCHAR(256) NOT NULL, -- 如 com.foo.OrderService#createOrder
    start_line  INT          NOT NULL,
    end_line    INT          NOT NULL,
    content     TEXT         NOT NULL,
    content_hash VARCHAR(64)  NOT NULL,
    embedding_model VARCHAR(64)  NOT NULL,
    embedding   vector(1024)
);

CREATE INDEX idx_chunk_repo_file ON code_chunk(repo_id, file_path);
CREATE INDEX idx_chunk_embedding_hnsw ON code_chunk USING hnsw (embedding vector_cosine_ops);
CREATE INDEX idx_chunk_hash_model ON code_chunk(repo_id, content_hash, embedding_model);

-- 3. 轻量跨文件符号引用表（支撑 find_symbol_references 工具）
CREATE TABLE code_symbol_ref (
    id            BIGSERIAL PRIMARY KEY,
    repo_id       BIGINT       NOT NULL REFERENCES repository(id) ON DELETE CASCADE,
    file_path     VARCHAR(512) NOT NULL,
    caller_symbol VARCHAR(256) NOT NULL, -- 调用方方法
    callee_name   VARCHAR(256) NOT NULL, -- 被调用方法名/类名
    line_num      INT          NOT NULL
);

CREATE INDEX idx_symref_repo_callee ON code_symbol_ref(repo_id, callee_name);
CREATE INDEX idx_symref_repo_file   ON code_symbol_ref(repo_id, file_path);

-- 4. PR 审查任务与状态机核心表
CREATE TABLE pr_review_task (
    id              BIGSERIAL PRIMARY KEY,
    repo_id         BIGINT      NOT NULL REFERENCES repository(id) ON DELETE CASCADE,
    pr_number       INT         NOT NULL,
    base_commit_sha VARCHAR(64) NOT NULL,
    head_commit_sha VARCHAR(64) NOT NULL,
    status          VARCHAR(32) NOT NULL DEFAULT 'QUEUED',
    -- 状态机：QUEUED -> RUNNING -> WAITING_APPROVAL -> PUBLISHED / REJECTED / OBSOLETE / FAILED
    summary         TEXT,
    error_message   TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_pr_review_idempotent UNIQUE (repo_id, pr_number, head_commit_sha)
);

CREATE INDEX idx_pr_task_repo_pr ON pr_review_task(repo_id, pr_number);

CREATE TRIGGER trg_pr_review_task_updated_at
    BEFORE UPDATE ON pr_review_task
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- 5. PR 行级审查草稿表（HITL 审批核心表）
CREATE TABLE pr_review_comment (
    id                  BIGSERIAL PRIMARY KEY,
    task_id             BIGINT       NOT NULL REFERENCES pr_review_task(id) ON DELETE CASCADE,
    file_path           VARCHAR(512) NOT NULL,
    line_num            INT          NOT NULL, -- 对应 PR Diff 中的新文件行号
    severity            VARCHAR(16)  NOT NULL, -- P0_CRITICAL / P1_MAJOR / P2_MINOR
    body                TEXT         NOT NULL, -- Markdown 正文（可内含 ```suggestion 代码块）
    approval_status     VARCHAR(24)  NOT NULL DEFAULT 'PENDING', -- PENDING / APPROVED / REJECTED / PUBLISHED
    external_comment_id VARCHAR(128),          -- 回写 GitHub/Gitee 成功后的真实评论 ID
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_comment_task ON pr_review_comment(task_id);

CREATE TRIGGER trg_pr_review_comment_updated_at
    BEFORE UPDATE ON pr_review_comment
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- 6. Agent 工具调用轨迹表（可观测性与排错核心）
CREATE TABLE agent_trace_step (
    id                  BIGSERIAL PRIMARY KEY,
    task_id             BIGINT      NOT NULL REFERENCES pr_review_task(id) ON DELETE CASCADE,
    step_no             INT         NOT NULL,
    tool_name           VARCHAR(64),
    tool_args           JSONB,
    tool_result_summary TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_trace_task ON agent_trace_step(task_id, step_no);
