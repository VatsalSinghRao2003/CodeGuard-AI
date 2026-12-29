import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';
import type {
  AiExplainRequest,
  AiExplainResponse,
  AiFixRequest,
  AiFixResponse,
  AiGenerateTestsRequest,
  AiGenerateTestsResponse,
  AiQaRequest,
  AiQaResponse,
  AiRuntimeStatus,
  AiSearchRequest,
  AiSearchResponse,
  AppSettings,
  ArchitectureAnalytics,
  AuditLog,
  AuthResponse,
  DashboardAnalytics,
  FeedbackAction,
  GitHubStatus,
  MeResponse,
  NotificationItem,
  Organization,
  OrgMember,
  PaginatedResponse,
  PullRequest,
  QualityPolicy,
  Repository,
  Review,
  ReviewComparison,
  ReviewDetailResponse,
  ReviewFile,
  ReviewFinding,
  ReviewIntelligence,
  SecuritySummary,
  SnapshotDeletionResult,
  TechnicalDebtItem,
} from '../types';

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

const TOKEN_STORAGE_KEY = 'codeguard-auth';

interface StoredAuth {
  state?: {
    accessToken?: string | null;
    refreshToken?: string | null;
    activeOrgId?: string | null;
  };
}

function readStoredTokens(): { accessToken?: string | null; refreshToken?: string | null } {
  try {
    const raw = localStorage.getItem(TOKEN_STORAGE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as StoredAuth;
    return {
      accessToken: parsed?.state?.accessToken ?? null,
      refreshToken: parsed?.state?.refreshToken ?? null,
    };
  } catch {
    return {};
  }
}

function writeStoredTokens(accessToken: string | null, refreshToken?: string | null) {
  try {
    const raw = localStorage.getItem(TOKEN_STORAGE_KEY);
    const parsed = raw ? (JSON.parse(raw) as { state?: Record<string, unknown>; version?: number }) : { state: {}, version: 0 };
    parsed.state = {
      ...(parsed.state || {}),
      accessToken,
      ...(refreshToken !== undefined ? { refreshToken } : {}),
    };
    localStorage.setItem(TOKEN_STORAGE_KEY, JSON.stringify(parsed));
  } catch {
    // ignore storage errors
  }
}

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 30000,
});

// Request interceptor: attach JWT access token
apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const { accessToken } = readStoredTokens();
  if (accessToken && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

// Response interceptor: automatic token refresh on 401
let isRefreshing = false;
let failedQueue: Array<{
  resolve: (token: string | null) => void;
  reject: (err: unknown) => void;
}> = [];

const processQueue = (error: unknown, token: string | null = null) => {
  failedQueue.forEach((prom) => {
    if (error) {
      prom.reject(error);
    } else {
      prom.resolve(token);
    }
  });
  failedQueue = [];
};

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const originalRequest = error.config as InternalAxiosRequestConfig & { _retry?: boolean };
    const status = error.response?.status;
    const url = originalRequest?.url || '';

    const isAuthRoute =
      url.includes('/auth/login') ||
      url.includes('/auth/register') ||
      url.includes('/auth/refresh') ||
      url.includes('/auth/forgot-password') ||
      url.includes('/auth/reset-password');

    if (status === 401 && originalRequest && !originalRequest._retry && !isAuthRoute) {
      const { refreshToken } = readStoredTokens();
      if (!refreshToken) {
        writeStoredTokens(null, null);
        window.dispatchEvent(new CustomEvent('codeguard:unauthorized'));
        return Promise.reject(error);
      }

      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          failedQueue.push({ resolve, reject });
        }).then((token) => {
          if (token) {
            originalRequest.headers.Authorization = `Bearer ${token}`;
          }
          return apiClient(originalRequest);
        });
      }

      originalRequest._retry = true;
      isRefreshing = true;

      try {
        const res = await axios.post<AuthResponse>(`${API_BASE_URL}/auth/refresh`, {
          refreshToken,
        });
        const newAccess = res.data.accessToken || res.data.token || null;
        const newRefresh = res.data.refreshToken ?? refreshToken;
        if (!newAccess) {
          throw new Error('Refresh did not return an access token');
        }
        writeStoredTokens(newAccess, newRefresh);
        window.dispatchEvent(
          new CustomEvent('codeguard:token-refreshed', {
            detail: { accessToken: newAccess, refreshToken: newRefresh },
          })
        );
        processQueue(null, newAccess);
        originalRequest.headers.Authorization = `Bearer ${newAccess}`;
        return apiClient(originalRequest);
      } catch (refreshError) {
        processQueue(refreshError, null);
        writeStoredTokens(null, null);
        window.dispatchEvent(new CustomEvent('codeguard:unauthorized'));
        return Promise.reject(refreshError);
      } finally {
        isRefreshing = false;
      }
    }

    return Promise.reject(error);
  }
);

// ============ API Modules ============

export const authApi = {
  register: (payload: { name?: string; fullName?: string; email: string; password: string }) =>
    apiClient.post<AuthResponse>('/auth/register', payload).then((r) => r.data),
  login: (payload: { email: string; password: string }) =>
    apiClient.post<AuthResponse>('/auth/login', payload).then((r) => r.data),
  refresh: (refreshToken: string) =>
    apiClient.post<AuthResponse>('/auth/refresh', { refreshToken }).then((r) => r.data),
  logout: () => apiClient.post('/auth/logout').then((r) => r.data),
  forgotPassword: (email: string) =>
    apiClient.post('/auth/forgot-password', { email }).then((r) => r.data),
  resetPassword: (payload: { token: string; newPassword: string; password?: string }) =>
    apiClient.post('/auth/reset-password', payload).then((r) => r.data),
  me: () => apiClient.get<MeResponse>('/auth/me').then((r) => r.data),
};

export const orgApi = {
  list: () => apiClient.get<Organization[]>('/organizations').then((r) => r.data),
  create: (payload: { name: string; description?: string; slug?: string }) =>
    apiClient.post<Organization>('/organizations', payload).then((r) => r.data),
  update: (id: string, payload: Partial<Organization>) =>
    apiClient.put<Organization>(`/organizations/${id}`, payload).then((r) => r.data),
  members: (id: string) =>
    apiClient.get<OrgMember[]>(`/organizations/${id}/members`).then((r) => r.data),
  inviteMember: (id: string, payload: { email: string; role: string }) =>
    apiClient.post<OrgMember>(`/organizations/${id}/members`, payload).then((r) => r.data),
  auditLogs: (id: string) =>
    apiClient.get<AuditLog[]>(`/organizations/${id}/audit-logs`).then((r) => r.data),
};

export const repoApi = {
  list: (params?: { organizationId?: string; search?: string }) =>
    apiClient.get<Repository[]>('/repositories', { params }).then((r) => r.data),
  get: (id: string) => apiClient.get<Repository>(`/repositories/${id}`).then((r) => r.data),
  create: (payload: Partial<Repository>) =>
    apiClient.post<Repository>('/repositories', payload).then((r) => r.data),
  remove: (id: string) => apiClient.delete(`/repositories/${id}`).then((r) => r.data),
  scan: (id: string) => apiClient.post<Review>(`/repositories/${id}/scan`).then((r) => r.data),
  pullRequests: (id: string) =>
    apiClient.get<PullRequest[]>(`/repositories/${id}/pull-requests`).then((r) => r.data),
};

export const prApi = {
  get: (id: string) => apiClient.get<PullRequest>(`/pull-requests/${id}`).then((r) => r.data),
  review: (id: string) => apiClient.post<Review>(`/pull-requests/${id}/review`).then((r) => r.data),
};

export const uploadApi = {
  repositoryZip: (
    file: File,
    opts?: { organizationId?: string; repositoryName?: string },
    onUploadProgress?: (pct: number) => void
  ) => {
    const formData = new FormData();
    formData.append('file', file);
    if (opts?.organizationId) formData.append('organizationId', opts.organizationId);
    if (opts?.repositoryName) formData.append('repositoryName', opts.repositoryName);
    return apiClient
      .post<Review>('/uploads/repository', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
        timeout: 120000,
        onUploadProgress: (ev) => {
          if (onUploadProgress && ev.total) {
            onUploadProgress(Math.round((ev.loaded * 100) / ev.total));
          }
        },
      })
      .then((r) => r.data);
  },
};

export const reviewApi = {
  create: (payload: {
    organizationId?: string;
    repositoryName?: string;
    title?: string;
    files: Array<{ path: string; content: string }>;
  }) => apiClient.post<Review>('/reviews', payload).then((r) => r.data),
  list: (params?: { page?: number; size?: number; organizationId?: string; status?: string }) =>
    apiClient.get<PaginatedResponse<Review> | Review[]>('/reviews', { params }).then((r) => r.data),
  get: (id: string) =>
    apiClient.get<ReviewDetailResponse | Review>(`/reviews/${id}`).then((r) => r.data),
  findings: (id: string, params?: { severity?: string; category?: string; search?: string }) =>
    apiClient
      .get<ReviewFinding[] | PaginatedResponse<ReviewFinding>>(`/reviews/${id}/findings`, {
        params,
      })
      .then((r) => r.data),
  files: (id: string) => apiClient.get<ReviewFile[]>(`/reviews/${id}/files`).then((r) => r.data),
  intelligence: (id: string) =>
    apiClient.get<ReviewIntelligence>(`/reviews/${id}/intelligence`).then((r) => r.data),
  downloadReport: async (id: string, format: 'json' | 'pdf' | 'sarif') => {
    try {
      const res = await apiClient.get(`/reviews/${id}/report`, {
        params: { format },
        responseType: 'blob',
      });
      const mimeType =
        format === 'pdf'
          ? 'application/pdf'
          : format === 'sarif'
          ? 'application/sarif+json'
          : 'application/json';
      const blob = new Blob([res.data], { type: mimeType });
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `codeguard-review-${id}.${format}`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      if (axios.isAxiosError(err) && err.response?.data instanceof Blob) {
        const text = await err.response.data.text();
        try {
          const parsed = JSON.parse(text) as { message?: string };
          throw new Error(parsed.message || 'Failed to download report');
        } catch (parseErr) {
          if (parseErr instanceof Error && parseErr.message !== 'Failed to download report' && !(parseErr instanceof SyntaxError)) {
            throw parseErr;
          }
          throw new Error(text || 'Failed to download report');
        }
      }
      throw err;
    }
  },
  deleteSnapshots: (reviewId: string) =>
    apiClient
      .delete<SnapshotDeletionResult>(`/reviews/${reviewId}/snapshots`)
      .then((r) => r.data),
  compare: (id: string, otherId: string) =>
    apiClient
      .get<ReviewComparison>(`/reviews/${id}/compare/${otherId}`)
      .then((r) => r.data),
  feedback: (
    id: string,
    payload: { findingId: string; action: FeedbackAction; comment?: string }
  ) => apiClient.post(`/reviews/${id}/feedback`, payload).then((r) => r.data),
  recheck: (id: string) => apiClient.post<Review>(`/reviews/${id}/recheck`).then((r) => r.data),
};

export const securityApi = {
  summary: (params?: { organizationId?: string }) =>
    apiClient.get<SecuritySummary>('/security/summary', { params }).then((r) => r.data),
  findings: (params?: {
    severity?: string;
    category?: string;
    cwe?: string;
    owasp?: string;
    search?: string;
    organizationId?: string;
  }) =>
    apiClient
      .get<ReviewFinding[] | PaginatedResponse<ReviewFinding>>('/security/findings', { params })
      .then((r) => r.data),
};

export const analyticsApi = {
  dashboard: (params?: { organizationId?: string }) =>
    apiClient.get<DashboardAnalytics>('/analytics/dashboard', { params }).then((r) => r.data),
  quality: (params?: { organizationId?: string }) =>
    apiClient.get<Record<string, unknown>>('/analytics/quality', { params }).then((r) => r.data),
  technicalDebt: (params?: { organizationId?: string }) =>
    apiClient
      .get<{ items?: TechnicalDebtItem[]; summary?: Record<string, unknown>; trend?: Array<{ date: string; debt: number; complexity?: number }> } | TechnicalDebtItem[]>(
        '/analytics/technical-debt',
        { params }
      )
      .then((r) => r.data),
  architecture: (params?: { organizationId?: string }) =>
    apiClient.get<ArchitectureAnalytics>('/analytics/architecture', { params }).then((r) => r.data),
};

export const settingsApi = {
  get: (organizationId?: string) =>
    apiClient
      .get<AppSettings>('/settings', { params: organizationId ? { organizationId } : undefined })
      .then((r) => r.data),
  update: (payload: Partial<AppSettings>, organizationId?: string) =>
    apiClient
      .put<AppSettings>('/settings', payload, {
        params: organizationId ? { organizationId } : undefined,
      })
      .then((r) => r.data),
  getPolicy: (organizationId?: string) =>
    apiClient
      .get<QualityPolicy>('/quality-policies', {
        params: organizationId ? { organizationId } : undefined,
      })
      .then((r) => r.data),
  policyHistory: (organizationId?: string) =>
    apiClient
      .get<QualityPolicy[]>('/quality-policies/history', {
        params: organizationId ? { organizationId } : undefined,
      })
      .then((r) => r.data),
  updatePolicy: (payload: Partial<QualityPolicy>, organizationId?: string) =>
    apiClient
      .put<QualityPolicy>('/quality-policies', payload, {
        params: organizationId ? { organizationId } : undefined,
      })
      .then((r) => r.data),
};

export const githubApi = {
  status: (organizationId?: string) =>
    apiClient
      .get<GitHubStatus>('/integrations/github/status', {
        params: organizationId ? { organizationId } : undefined,
      })
      .then((r) => r.data),
  connect: (organizationId?: string) =>
    apiClient
      .post<{
        configured?: boolean;
        status?: string;
        authorizationUrl?: string;
        url?: string;
        authorizeUrl?: string;
        redirectUrl?: string;
        message?: string;
      }>('/integrations/github/connect', null, {
        params: organizationId ? { organizationId } : undefined,
      })
      .then((r) => r.data),
};

export const notificationsApi = {
  list: () => apiClient.get<NotificationItem[]>('/notifications').then((r) => r.data),
  markRead: (id: string) => apiClient.post(`/notifications/${id}/read`).then((r) => r.data),
};

export const aiApi = {
  status: () => apiClient.get<AiRuntimeStatus>('/ai/status').then((r) => r.data),
  explain: (payload: AiExplainRequest) =>
    apiClient.post<AiExplainResponse>('/ai/explain', payload, { timeout: 60000 }).then((r) => r.data),
  fixSuggestion: (payload: AiFixRequest) =>
    apiClient.post<AiFixResponse>('/ai/fix-suggestion', payload, { timeout: 60000 }).then((r) => r.data),
  generateTests: (payload: AiGenerateTestsRequest) =>
    apiClient.post<AiGenerateTestsResponse>('/ai/generate-tests', payload, { timeout: 60000 }).then((r) => r.data),
  qa: (payload: AiQaRequest) =>
    apiClient.post<AiQaResponse>('/ai/qa', payload, { timeout: 60000 }).then((r) => r.data),
  search: (payload: AiSearchRequest) =>
    apiClient.post<AiSearchResponse>('/ai/search', payload, { timeout: 30000 }).then((r) => r.data),
};
