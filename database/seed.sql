-- 本地开发测试数据（幂等写入）
INSERT INTO repository (platform, owner, name, sync_status)
VALUES ('GITHUB', 'demo-org', 'patchlens-demo', 'READY')
ON CONFLICT (platform, owner, name) DO NOTHING;

WITH repo AS (
    SELECT id FROM repository
    WHERE platform = 'GITHUB' AND owner = 'demo-org' AND name = 'patchlens-demo'
),
inserted_task AS (
    INSERT INTO pr_review_task (repo_id, pr_number, base_commit_sha, head_commit_sha, status, summary)
    SELECT id, 1, '0000000000000000000000000000000000000001', '0000000000000000000000000000000000000002',
           'WAITING_APPROVAL', '发现 1 处潜在空指针风险，待人工确认后回写。'
    FROM repo
    ON CONFLICT (repo_id, pr_number, head_commit_sha) DO NOTHING
    RETURNING id
),
comment_insert AS (
    INSERT INTO pr_review_comment (task_id, file_path, line_num, severity, body, approval_status)
    SELECT id,
           'src/main/java/com/example/OrderService.java',
           42,
           'P1_MAJOR',
           E'**潜在 NPE 风险**\n\n`order.getUser()` 未判空直接调用 `getId()`。\n\n```suggestion\nif (order.getUser() == null) {\n    throw new IllegalArgumentException("user is required");\n}\n```',
           'PENDING'
    FROM inserted_task
)
INSERT INTO agent_trace_step (task_id, step_no, tool_name, tool_args, tool_result_summary)
SELECT id, 1, 'find_symbol_references', '{"callee_name": "createOrder"}'::jsonb, 'Found 2 call sites in OrderController.java'
FROM inserted_task;
