package com.codeguard.common;

public final class Enums {
    private Enums() {}

    public enum Role {
        SUPER_ADMIN,
        ORGANIZATION_ADMIN,
        DEVELOPER,
        REVIEWER,
        VIEWER
    }

    public enum Severity {
        CRITICAL,
        HIGH,
        MEDIUM,
        LOW,
        INFO
    }

    public enum FindingCategory {
        BUG,
        SECURITY,
        SECRET,
        PERFORMANCE,
        ARCHITECTURE,
        MAINTAINABILITY,
        CONCURRENCY,
        TESTING,
        API_COMPATIBILITY,
        DATABASE,
        RELIABILITY,
        OBSERVABILITY
    }

    public enum VerificationStatus {
        CONFIRMED,
        PROBABLE,
        REQUIRES_VERIFICATION,
        INFORMATIONAL,
        SUPPRESSED,
        FALSE_POSITIVE
    }

    public enum FindingStatus {
        OPEN,
        ACCEPTED,
        DISMISSED,
        RESOLVED,
        SUPPRESSED
    }

    public enum ReviewStatus {
        QUEUED,
        VALIDATING,
        FETCHING,
        INDEXING,
        ANALYZING,
        AI_REVIEW,
        AGGREGATING,
        COMPLETED,
        PARTIALLY_COMPLETED,
        FAILED,
        CANCELLED
    }

    public enum QualityGateDecision {
        PASS,
        WARN,
        REQUIRE_HUMAN_APPROVAL,
        BLOCK
    }

    public enum ToolStatus {
        EXECUTED,
        UNAVAILABLE,
        FAILED,
        SKIPPED
    }

    public enum ReviewSourceType {
        ZIP_UPLOAD,
        SNIPPET,
        GITHUB_PR,
        REPOSITORY_SCAN
    }
}
