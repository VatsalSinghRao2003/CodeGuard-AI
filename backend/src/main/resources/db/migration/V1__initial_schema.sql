-- =========================================================================
-- CodeGuard AI - V1 Initial Normalized Relational Schema
-- Compatible with PostgreSQL 16+ and H2 (PostgreSQL compatibility mode)
-- =========================================================================

CREATE TABLE users (
    id                  UUID PRIMARY KEY,
    email               VARCHAR(255) NOT NULL UNIQUE,
    password_hash       VARCHAR(255) NOT NULL,
    full_name           VARCHAR(200) NOT NULL,
    system_role         VARCHAR(40)  NOT NULL DEFAULT 'DEVELOPER',
    email_verified      BOOLEAN      NOT NULL DEFAULT FALSE,
    active              BOOLEAN      NOT NULL DEFAULT TRUE,
    reset_token         VARCHAR(128),
    reset_token_expiry  TIMESTAMP WITH TIME ZONE,
    verify_token        VARCHAR(128),
    last_login_at       TIMESTAMP WITH TIME ZONE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE organizations (
    id          UUID PRIMARY KEY,
    name        VARCHAR(150) NOT NULL,
    slug        VARCHAR(150) NOT NULL UNIQUE,
    description VARCHAR(500),
    plan_tier   VARCHAR(40)  NOT NULL DEFAULT 'ENTERPRISE',
    created_by  UUID NOT NULL REFERENCES users(id),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE organization_members (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role            VARCHAR(40) NOT NULL,
    joined_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (organization_id, user_id)
);

CREATE TABLE github_installations (
    id                  UUID PRIMARY KEY,
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    installation_id     VARCHAR(100),
    account_login       VARCHAR(150),
    access_token_enc    VARCHAR(1000),
    status              VARCHAR(40) NOT NULL DEFAULT 'CONFIGURATION_REQUIRED',
    last_synced_at      TIMESTAMP WITH TIME ZONE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE repositories (
    id                  UUID PRIMARY KEY,
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name                VARCHAR(200) NOT NULL,
    full_name           VARCHAR(300) NOT NULL,
    provider            VARCHAR(40)  NOT NULL DEFAULT 'ZIP_UPLOAD',
    external_repo_id    VARCHAR(100),
    clone_url           VARCHAR(500),
    default_branch      VARCHAR(120) NOT NULL DEFAULT 'main',
    primary_language    VARCHAR(60),
    languages_json      TEXT,
    description         VARCHAR(1000),
    visibility          VARCHAR(30)  NOT NULL DEFAULT 'PRIVATE',
    status              VARCHAR(40)  NOT NULL DEFAULT 'ACTIVE',
    last_scanned_at     TIMESTAMP WITH TIME ZONE,
    created_by          UUID NOT NULL REFERENCES users(id),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (organization_id, full_name)
);

CREATE TABLE pull_requests (
    id              UUID PRIMARY KEY,
    repository_id   UUID NOT NULL REFERENCES repositories(id) ON DELETE CASCADE,
    pr_number       INT  NOT NULL,
    title           VARCHAR(400) NOT NULL,
    description     TEXT,
    author          VARCHAR(150) NOT NULL,
    source_branch   VARCHAR(150) NOT NULL,
    target_branch   VARCHAR(150) NOT NULL,
    head_commit_sha VARCHAR(64),
    base_commit_sha VARCHAR(64),
    state           VARCHAR(30)  NOT NULL DEFAULT 'OPEN',
    files_changed   INT NOT NULL DEFAULT 0,
    lines_added     INT NOT NULL DEFAULT 0,
    lines_deleted   INT NOT NULL DEFAULT 0,
    external_url    VARCHAR(500),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (repository_id, pr_number)
);

CREATE TABLE changed_files (
    id              UUID PRIMARY KEY,
    pull_request_id UUID NOT NULL REFERENCES pull_requests(id) ON DELETE CASCADE,
    file_path       VARCHAR(600) NOT NULL,
    change_type     VARCHAR(30)  NOT NULL,
    lines_added     INT NOT NULL DEFAULT 0,
    lines_deleted   INT NOT NULL DEFAULT 0,
    patch_content   TEXT,
    language        VARCHAR(50)
);

CREATE TABLE quality_policies (
    id                              UUID PRIMARY KEY,
    organization_id                 UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name                            VARCHAR(150) NOT NULL,
    version                         INT NOT NULL DEFAULT 1,
    active                          BOOLEAN NOT NULL DEFAULT TRUE,
    max_critical_findings           INT NOT NULL DEFAULT 0,
    max_high_findings               INT NOT NULL DEFAULT 3,
    max_medium_findings             INT NOT NULL DEFAULT 25,
    block_on_secrets                BOOLEAN NOT NULL DEFAULT TRUE,
    block_on_breaking_api           BOOLEAN NOT NULL DEFAULT TRUE,
    allow_ai_only_blocking          BOOLEAN NOT NULL DEFAULT FALSE,
    critical_action                 VARCHAR(40) NOT NULL DEFAULT 'BLOCK',
    high_action                     VARCHAR(40) NOT NULL DEFAULT 'REQUIRE_HUMAN_APPROVAL',
    medium_action                   VARCHAR(40) NOT NULL DEFAULT 'WARN',
    low_action                      VARCHAR(40) NOT NULL DEFAULT 'PASS',
    created_at                      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE reviews (
    id                      UUID PRIMARY KEY,
    organization_id         UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    repository_id           UUID NOT NULL REFERENCES repositories(id) ON DELETE CASCADE,
    pull_request_id         UUID REFERENCES pull_requests(id) ON DELETE SET NULL,
    triggered_by            UUID NOT NULL REFERENCES users(id),
    source_type             VARCHAR(40) NOT NULL,
    commit_sha              VARCHAR(64),
    status                  VARCHAR(40) NOT NULL,
    progress_percent        INT NOT NULL DEFAULT 0,
    current_stage           VARCHAR(60),
    quality_score           INT,
    files_analyzed          INT NOT NULL DEFAULT 0,
    lines_analyzed          INT NOT NULL DEFAULT 0,
    critical_count          INT NOT NULL DEFAULT 0,
    high_count              INT NOT NULL DEFAULT 0,
    medium_count            INT NOT NULL DEFAULT 0,
    low_count               INT NOT NULL DEFAULT 0,
    info_count              INT NOT NULL DEFAULT 0,
    ai_provider_used        VARCHAR(60),
    ai_status               VARCHAR(60),
    summary                 TEXT,
    error_message           TEXT,
    quality_gate_decision   VARCHAR(40),
    quality_gate_reason     TEXT,
    policy_version          INT,
    duration_ms             BIGINT,
    started_at              TIMESTAMP WITH TIME ZONE,
    completed_at            TIMESTAMP WITH TIME ZONE,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE review_jobs (
    id              UUID PRIMARY KEY,
    review_id       UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    status          VARCHAR(40) NOT NULL,
    attempt_count   INT NOT NULL DEFAULT 0,
    max_attempts    INT NOT NULL DEFAULT 2,
    idempotency_key VARCHAR(150) UNIQUE,
    workspace_path  VARCHAR(600),
    last_error      TEXT,
    locked_at       TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE findings (
    id                  UUID PRIMARY KEY,
    review_id           UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    repository_id       UUID NOT NULL REFERENCES repositories(id) ON DELETE CASCADE,
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    rule_id             VARCHAR(120) NOT NULL,
    fingerprint         VARCHAR(128) NOT NULL,
    title               VARCHAR(300) NOT NULL,
    category            VARCHAR(50)  NOT NULL,
    severity            VARCHAR(30)  NOT NULL,
    file_path           VARCHAR(600) NOT NULL,
    start_line          INT NOT NULL,
    end_line            INT NOT NULL,
    evidence            TEXT,
    code_snippet        TEXT,
    description         TEXT NOT NULL,
    impact              TEXT,
    remediation         TEXT,
    suggested_fix       TEXT,
    tool_source         VARCHAR(80)  NOT NULL,
    verification_status VARCHAR(40)  NOT NULL,
    confidence          DOUBLE PRECISION,
    cwe_id              VARCHAR(40),
    owasp_category      VARCHAR(100),
    status              VARCHAR(40)  NOT NULL DEFAULT 'OPEN',
    ai_generated        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE analysis_tool_results (
    id              UUID PRIMARY KEY,
    review_id       UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    tool_name       VARCHAR(80) NOT NULL,
    language        VARCHAR(50),
    status          VARCHAR(40) NOT NULL,
    findings_count  INT NOT NULL DEFAULT 0,
    duration_ms     BIGINT,
    version_info    VARCHAR(100),
    details         TEXT,
    executed_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE repository_chunks (
    id                  UUID PRIMARY KEY,
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    repository_id       UUID NOT NULL REFERENCES repositories(id) ON DELETE CASCADE,
    file_path           VARCHAR(600) NOT NULL,
    symbol_name         VARCHAR(250),
    chunk_type          VARCHAR(40)  NOT NULL,
    start_line          INT NOT NULL,
    end_line            INT NOT NULL,
    content             TEXT NOT NULL,
    language            VARCHAR(40),
    content_hash        VARCHAR(64) NOT NULL,
    embedding_model     VARCHAR(100),
    embedding_json      TEXT,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE dependency_records (
    id              UUID PRIMARY KEY,
    repository_id   UUID NOT NULL REFERENCES repositories(id) ON DELETE CASCADE,
    review_id       UUID REFERENCES reviews(id) ON DELETE CASCADE,
    source_module   VARCHAR(300) NOT NULL,
    target_module   VARCHAR(300) NOT NULL,
    dependency_type VARCHAR(50)  NOT NULL,
    is_circular     BOOLEAN NOT NULL DEFAULT FALSE,
    is_violation    BOOLEAN NOT NULL DEFAULT FALSE,
    violation_note  VARCHAR(500),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE production_risk_scenarios (
    id                  UUID PRIMARY KEY,
    review_id           UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    scenario            VARCHAR(150) NOT NULL,
    affected_component  VARCHAR(300) NOT NULL,
    severity            VARCHAR(30)  NOT NULL,
    evidence            TEXT NOT NULL,
    potential_impact    TEXT NOT NULL,
    mitigation          TEXT NOT NULL,
    verification_status VARCHAR(40)  NOT NULL DEFAULT 'STATIC_REASONING',
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE test_gap_records (
    id              UUID PRIMARY KEY,
    review_id       UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    file_path       VARCHAR(600) NOT NULL,
    symbol_name     VARCHAR(250) NOT NULL,
    gap_type        VARCHAR(60)  NOT NULL,
    risk_level      VARCHAR(30)  NOT NULL,
    description     TEXT NOT NULL,
    suggested_test  TEXT,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE review_feedback (
    id              UUID PRIMARY KEY,
    review_id       UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    finding_id      UUID REFERENCES findings(id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users(id),
    action          VARCHAR(40) NOT NULL,
    comment         TEXT,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE technical_debt_records (
    id                  UUID PRIMARY KEY,
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    repository_id       UUID NOT NULL REFERENCES repositories(id) ON DELETE CASCADE,
    review_id           UUID REFERENCES reviews(id) ON DELETE SET NULL,
    module_name         VARCHAR(300) NOT NULL,
    complexity_score    INT NOT NULL DEFAULT 0,
    duplication_count   INT NOT NULL DEFAULT 0,
    maintainability_idx DOUBLE PRECISION NOT NULL DEFAULT 100.0,
    issue_count         INT NOT NULL DEFAULT 0,
    estimated_hours     DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    recorded_at         TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY,
    organization_id UUID,
    user_id         UUID,
    user_email      VARCHAR(255),
    action          VARCHAR(100) NOT NULL,
    resource_type   VARCHAR(80)  NOT NULL,
    resource_id     VARCHAR(120),
    details         TEXT,
    ip_address      VARCHAR(64),
    correlation_id  VARCHAR(80),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE notifications (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    organization_id UUID,
    title           VARCHAR(200) NOT NULL,
    message         VARCHAR(1000) NOT NULL,
    type            VARCHAR(40) NOT NULL,
    read_flag       BOOLEAN NOT NULL DEFAULT FALSE,
    link            VARCHAR(400),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE webhook_events (
    id              UUID PRIMARY KEY,
    provider        VARCHAR(40)  NOT NULL,
    delivery_id     VARCHAR(150) NOT NULL UNIQUE,
    event_type      VARCHAR(100) NOT NULL,
    signature_valid BOOLEAN NOT NULL,
    status          VARCHAR(40)  NOT NULL,
    payload_hash    VARCHAR(64)  NOT NULL,
    error_message   TEXT,
    received_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    processed_at    TIMESTAMP WITH TIME ZONE
);

CREATE TABLE workspace_settings (
    id                      UUID PRIMARY KEY,
    organization_id         UUID NOT NULL UNIQUE REFERENCES organizations(id) ON DELETE CASCADE,
    ai_provider             VARCHAR(40)  NOT NULL DEFAULT 'none',
    ai_model                VARCHAR(120),
    ai_local_only           BOOLEAN NOT NULL DEFAULT TRUE,
    notify_on_critical      BOOLEAN NOT NULL DEFAULT TRUE,
    notify_on_review_done   BOOLEAN NOT NULL DEFAULT TRUE,
    auto_scan_pr            BOOLEAN NOT NULL DEFAULT FALSE,
    max_files_per_scan      INT NOT NULL DEFAULT 500,
    excluded_paths          VARCHAR(1000) DEFAULT 'node_modules,dist,target,build,.git,coverage',
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE review_file_snapshots (
    id          UUID PRIMARY KEY,
    review_id   UUID NOT NULL REFERENCES reviews(id) ON DELETE CASCADE,
    file_path   VARCHAR(600) NOT NULL,
    language    VARCHAR(40),
    line_count  INT NOT NULL DEFAULT 0,
    content     TEXT NOT NULL
);

CREATE INDEX idx_org_members_user ON organization_members(user_id);
CREATE INDEX idx_repos_org ON repositories(organization_id);
CREATE INDEX idx_reviews_org ON reviews(organization_id, created_at DESC);
CREATE INDEX idx_reviews_repo ON reviews(repository_id, created_at DESC);
CREATE INDEX idx_findings_review ON findings(review_id);
CREATE INDEX idx_findings_org_sev ON findings(organization_id, severity, status);
CREATE INDEX idx_findings_repo_fp ON findings(repository_id, fingerprint);
CREATE INDEX idx_chunks_repo ON repository_chunks(repository_id);
CREATE INDEX idx_deps_repo ON dependency_records(repository_id);
CREATE INDEX idx_audit_org ON audit_logs(organization_id, created_at DESC);
CREATE INDEX idx_notif_user ON notifications(user_id, read_flag);
CREATE INDEX idx_snapshots_review ON review_file_snapshots(review_id);
