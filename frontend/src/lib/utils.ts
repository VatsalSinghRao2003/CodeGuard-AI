import type { QualityGateStatus, Severity } from '../types';

export function cn(...classes: Array<string | false | null | undefined>): string {
  return classes.filter(Boolean).join(' ');
}

export function formatDate(dateStr?: string): string {
  if (!dateStr) return '—';
  const d = new Date(dateStr);
  if (Number.isNaN(d.getTime())) return dateStr;
  return d.toLocaleDateString('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
}

export function formatDateTime(dateStr?: string): string {
  if (!dateStr) return '—';
  const d = new Date(dateStr);
  if (Number.isNaN(d.getTime())) return dateStr;
  return d.toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatRelativeTime(dateStr?: string): string {
  if (!dateStr) return '—';
  const d = new Date(dateStr);
  if (Number.isNaN(d.getTime())) return dateStr;
  const diffSec = Math.floor((Date.now() - d.getTime()) / 1000);
  if (diffSec < 60) return 'just now';
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
  if (diffSec < 604800) return `${Math.floor(diffSec / 86400)}d ago`;
  return formatDate(dateStr);
}

export function formatDuration(ms?: number): string {
  if (ms === undefined || ms === null) return '—';
  if (ms < 1000) return `${ms}ms`;
  const sec = (ms / 1000).toFixed(1);
  return `${sec}s`;
}

export function detectLanguage(filePath?: string): string {
  if (!filePath) return 'plaintext';
  const ext = filePath.split('.').pop()?.toLowerCase() ?? '';
  const map: Record<string, string> = {
    java: 'java',
    kt: 'kotlin',
    kts: 'kotlin',
    js: 'javascript',
    jsx: 'javascript',
    mjs: 'javascript',
    cjs: 'javascript',
    ts: 'typescript',
    tsx: 'typescript',
    py: 'python',
    go: 'go',
    rs: 'rust',
    cs: 'csharp',
    cpp: 'cpp',
    cc: 'cpp',
    cxx: 'cpp',
    c: 'c',
    h: 'c',
    hpp: 'cpp',
    rb: 'ruby',
    php: 'php',
    sql: 'sql',
    json: 'json',
    xml: 'xml',
    yaml: 'yaml',
    yml: 'yaml',
    md: 'markdown',
    html: 'html',
    htm: 'html',
    css: 'css',
    scss: 'scss',
    sh: 'shell',
    bash: 'shell',
    dockerfile: 'dockerfile',
    properties: 'ini',
    toml: 'ini',
    gradle: 'groovy',
  };
  return map[ext] || 'plaintext';
}

export const SEVERITY_ORDER: Record<Severity, number> = {
  CRITICAL: 0,
  HIGH: 1,
  MEDIUM: 2,
  LOW: 3,
  INFO: 4,
};

export const SEVERITY_COLORS: Record<Severity, string> = {
  CRITICAL: '#ef4444',
  HIGH: '#f97316',
  MEDIUM: '#f59e0b',
  LOW: '#3b82f6',
  INFO: '#64748b',
};

export function normalizeList<T>(payload: unknown): T[] {
  if (!payload) return [];
  if (Array.isArray(payload)) return payload as T[];
  if (typeof payload === 'object') {
    const obj = payload as Record<string, unknown>;
    for (const key of ['items', 'content', 'data', 'reviews', 'findings', 'repositories', 'organizations', 'members', 'logs', 'notifications', 'policies', 'files', 'results']) {
      if (Array.isArray(obj[key])) return obj[key] as T[];
    }
  }
  return [];
}

export function extractApiError(err: unknown, fallback = 'Something went wrong'): string {
  if (!err) return fallback;
  if (typeof err === 'string') return err;
  if (typeof err === 'object') {
    const e = err as {
      response?: {
        status?: number;
        data?: {
          message?: string;
          error?: string;
          detail?: string;
          violations?: Array<{ field?: string; message?: string }>;
        };
      };
      message?: string;
    };
    const data = e.response?.data;
    if (data?.violations && data.violations.length > 0) {
      const details = data.violations
        .map((v) => (v.field ? `${v.field}: ${v.message}` : v.message))
        .filter(Boolean)
        .join('; ');
      if (details) return `${data.message || 'Validation failed'}: ${details}`;
    }
    if (data?.message || data?.detail || data?.error) {
      return data.message || data.detail || data.error || fallback;
    }
    if (e.response?.status === 413) {
      return 'Uploaded file exceeds the maximum allowed size.';
    }
    if (e.response?.status === 500) {
      return 'Server encountered an unexpected error. Please try again.';
    }
    return e.message || fallback;
  }
  return fallback;
}

export function formatGateLabel(status?: QualityGateStatus | string): string {
  if (!status) return 'PENDING';
  return status.replace(/_/g, ' ');
}

export function getDisplayName(user?: { name?: string; fullName?: string; email?: string } | null): string {
  if (!user) return 'User';
  return user.fullName || user.name || user.email?.split('@')[0] || 'User';
}

export function getInitials(name?: string): string {
  if (!name) return 'U';
  const parts = name.trim().split(/\s+/);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}
