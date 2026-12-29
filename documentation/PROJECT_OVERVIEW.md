# Project Overview

**CodeGuard AI** is an enterprise-grade, AI-assisted code review and software engineering intelligence platform. It enables engineering teams to detect security flaws, reliability bugs, architectural violations, performance risks, and maintainability debt across repositories and pull requests—without forcing teams to send source code to external cloud LLMs.

## Core Principles

1. **Deterministic First:** AST and rule-based static analysis (JavaParser, pattern scanners, secret detectors) form the primary source of truth.
2. **Evidence-Backed Findings:** Every finding links to a file path, line range, snippet, rule ID, tool source, and verification status.
3. **Optional, Privacy-First AI:** Runs out of the box with `AI_PROVIDER=none`. Local Ollama or OpenAI-compatible APIs are strictly opt-in, governed by `AI_LOCAL_ONLY=true` by default.
4. **Honest Integrations:** Unconfigured external services (GitHub Apps, Redis, AI providers) report `CONFIGURATION_REQUIRED` or disabled states rather than returning simulated data.
5. **Safe Quality Gates:** AI-only findings never block merges unless an organization explicitly sets `allow_ai_only_blocking = true`.

## Target Personas

| Persona | Primary Goals |
| --- | --- |
| **Software Developer** | Upload repositories or inspect PRs, review line-level findings, apply remediation guidance. |
| **Security Lead** | Enforce secret/vulnerability policies, audit findings, track CWE/OWASP trends, export reports. |
| **Engineering Manager / Architect** | Monitor quality scores, technical debt, architectural dependency violations, and test gaps. |
| **Platform / DevOps Engineer** | Operate Docker/Nginx/PostgreSQL/Prometheus deployments and integrate CI/CD webhooks. |

## High-Level Capabilities

- Multi-tenant organizations with role-based access control (`ADMIN`, `SECURITY_LEAD`, `DEVELOPER`, `VIEWER`).
- Safe ZIP repository uploads and optional GitHub App/webhook integration.
- Asynchronous review job pipeline with progress tracking, idempotency keys, and retries.
- Normalized findings storage with fingerprinting for deduplication across scans.
- Configurable quality gate policies and human-in-the-loop review feedback.
- PDF report export (Apache PDFBox), audit logging, notifications, and Prometheus metrics.
