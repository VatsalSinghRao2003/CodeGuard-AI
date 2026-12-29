import React, { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import {
  AlertTriangle,
  Check,
  CheckCircle2,
  Copy,
  FlaskConical,
  Loader2,
  MessageSquareCode,
  RefreshCw,
  Search,
  Shield,
  Sparkles,
  Terminal,
  Wrench,
} from 'lucide-react';
import { aiApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { toast } from '../store/toastStore';
import { cn, extractApiError } from '../lib/utils';
import { StatusBadge } from '../components/ui/Badges';
import type {
  AiExplainResponse,
  AiFixResponse,
  AiGenerateTestsResponse,
  AiQaResponse,
  AiSearchResponse,
} from '../types';

type AiTab = 'qa' | 'explain' | 'tests' | 'search';

const DEFAULT_SETUP_CMD = 'ollama pull qwen2.5-coder:7b';

const LANGUAGES = [
  'java',
  'typescript',
  'javascript',
  'python',
  'go',
  'rust',
  'csharp',
  'sql',
  'other',
];

const TEST_FRAMEWORKS = ['junit5', 'pytest', 'vitest', 'jest', 'go-test', 'auto'];

export const AiAssistantPage: React.FC = () => {
  const activeOrgId = useAuthStore((s) => s.activeOrgId);
  const [activeTab, setActiveTab] = useState<AiTab>('qa');
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  // Q&A state
  const [qaQuestion, setQaQuestion] = useState('');
  const [qaReviewId, setQaReviewId] = useState('');
  const [qaCodeContext, setQaCodeContext] = useState('');
  const [qaResult, setQaResult] = useState<AiQaResponse | null>(null);

  // Explain / Fix state
  const [efCode, setEfCode] = useState('');
  const [efLanguage, setEfLanguage] = useState('java');
  const [efIssue, setEfIssue] = useState('');
  const [efFilePath, setEfFilePath] = useState('');
  const [explainResult, setExplainResult] = useState<AiExplainResponse | null>(null);
  const [fixResult, setFixResult] = useState<AiFixResponse | null>(null);

  // Generate Tests state
  const [testCode, setTestCode] = useState('');
  const [testLanguage, setTestLanguage] = useState('java');
  const [testFramework, setTestFramework] = useState('junit5');
  const [testFilePath, setTestFilePath] = useState('');
  const [testResult, setTestResult] = useState<AiGenerateTestsResponse | null>(null);

  // Semantic Search state
  const [searchQueryText, setSearchQueryText] = useState('');
  const [searchReviewId, setSearchReviewId] = useState('');
  const [searchResult, setSearchResult] = useState<AiSearchResponse | null>(null);

  const statusQuery = useQuery({
    queryKey: ['ai-status'],
    queryFn: aiApi.status,
    retry: 1,
    refetchOnWindowFocus: false,
  });

  const qaMutation = useMutation({
    mutationFn: () =>
      aiApi.qa({
        ...(activeOrgId ? { organizationId: activeOrgId } : {}),
        question: qaQuestion.trim(),
        limit: 6,
      }),
    onSuccess: (data) => {
      setQaResult(data);
    },
    onError: (err) => toast.error('Q&A request failed', extractApiError(err)),
  });

  const explainMutation = useMutation({
    mutationFn: () =>
      aiApi.explain({
        codeSnippet: efCode,
        language: efLanguage,
        ...(efIssue.trim() ? { title: efIssue.trim() } : {}),
        ...(efFilePath.trim() ? { filePath: efFilePath.trim() } : {}),
      }),
    onSuccess: (data) => setExplainResult(data),
    onError: (err) => toast.error('Explain request failed', extractApiError(err)),
  });

  const fixMutation = useMutation({
    mutationFn: () =>
      aiApi.fixSuggestion({
        codeSnippet: efCode,
        language: efLanguage,
        ...(efIssue.trim() ? { title: efIssue.trim() } : {}),
        ...(efFilePath.trim() ? { filePath: efFilePath.trim() } : {}),
      }),
    onSuccess: (data) => setFixResult(data),
    onError: (err) => toast.error('Fix suggestion failed', extractApiError(err)),
  });

  const testsMutation = useMutation({
    mutationFn: () =>
      aiApi.generateTests({
        codeSnippet: testCode,
        language: testLanguage,
        framework: testFramework,
        ...(testFilePath.trim() ? { filePath: testFilePath.trim() } : {}),
      }),
    onSuccess: (data) => setTestResult(data),
    onError: (err) => toast.error('Test generation failed', extractApiError(err)),
  });

  const searchMutation = useMutation({
    mutationFn: () =>
      aiApi.search({
        ...(activeOrgId ? { organizationId: activeOrgId } : {}),
        query: searchQueryText.trim(),
        limit: 12,
      }),
    onSuccess: (data) => setSearchResult(data),
    onError: (err) => toast.error('Search failed', extractApiError(err)),
  });

  const copyText = (text: string, key: string) => {
    navigator.clipboard.writeText(text);
    setCopiedKey(key);
    toast.success('Copied to clipboard');
    setTimeout(() => setCopiedKey(null), 1800);
  };

  const status = statusQuery.data;
  const provider = status?.provider || status?.configuredProvider || 'unknown';
  const model = status?.model || status?.defaultModel || 'unconfigured';
  const installedModels = status?.installedModels || status?.models || [];
  const isAvailable = status?.available === true || status?.status?.toUpperCase() === 'AVAILABLE' || status?.status?.toUpperCase() === 'OK';
  const isDegraded =
    !statusQuery.isLoading &&
    (statusQuery.isError ||
      status?.available === false ||
      status?.status?.toUpperCase() === 'UNAVAILABLE' ||
      status?.status?.toUpperCase() === 'DEGRADED' ||
      status?.status?.toUpperCase() === 'NO_OP' ||
      !isAvailable);
  const setupCommand = status?.setupCommand || DEFAULT_SETUP_CMD;

  const searchHits = searchResult?.results || searchResult?.hits || [];
  const searchMode = (searchResult?.mode || searchResult?.searchMode || '').toUpperCase();

  const renderMetaBadges = (meta?: {
    autoApplied?: boolean;
    mode?: string;
    provider?: string;
    model?: string;
  }) => {
    if (!meta) return null;
    const modeUpper = (meta.mode || '').toUpperCase();
    return (
      <div className="flex flex-wrap items-center gap-2">
        {meta.autoApplied === false && (
          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25">
            autoApplied: false — review before applying
          </span>
        )}
        {modeUpper && (
          <span
            className={cn(
              'inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border uppercase tracking-wide',
              modeUpper.includes('FALLBACK') || modeUpper.includes('LEXICAL')
                ? 'bg-orange-500/10 text-orange-600 dark:text-orange-400 border-orange-500/25'
                : 'bg-cyan-500/10 text-cyan-600 dark:text-cyan-400 border-cyan-500/25'
            )}
          >
            {modeUpper}
          </span>
        )}
        {(meta.provider || meta.model) && (
          <span className="text-[11px] font-mono text-slate-500 dark:text-slate-400">
            {meta.provider || ''}
            {meta.provider && meta.model ? ' · ' : ''}
            {meta.model || ''}
          </span>
        )}
      </div>
    );
  };

  const TABS: Array<{ key: AiTab; label: string; icon: React.ElementType }> = [
    { key: 'qa', label: 'Code Q&A', icon: MessageSquareCode },
    { key: 'explain', label: 'Explain Bug / Fix', icon: Wrench },
    { key: 'tests', label: 'Generate Tests', icon: FlaskConical },
    { key: 'search', label: 'Semantic Search', icon: Search },
  ];

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white flex items-center gap-2.5">
            <Sparkles className="w-6 h-6 text-indigo-500" />
            AI Assistant
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
            Local-first code explanations, fix suggestions, test generation, Q&amp;A, and search.
          </p>
        </div>
        <button
          onClick={() => statusQuery.refetch()}
          disabled={statusQuery.isFetching}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800 self-start"
        >
          <RefreshCw className={cn('w-3.5 h-3.5', statusQuery.isFetching && 'animate-spin')} />
          Refresh AI Status
        </button>
      </div>

      {/* Live AI Status Panel */}
      <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Runtime Status
            </span>
            {statusQuery.isLoading ? (
              <span className="inline-flex items-center gap-1.5 text-xs text-slate-500">
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
                Checking /api/v1/ai/status...
              </span>
            ) : (
              <>
                <StatusBadge
                  status={
                    status?.status ||
                    (isAvailable ? 'AVAILABLE' : statusQuery.isError ? 'UNAVAILABLE' : 'DEGRADED')
                  }
                />
                {status?.localOnly !== undefined && (
                  <span
                    className={cn(
                      'inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border',
                      status.localOnly
                        ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25'
                        : 'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25'
                    )}
                  >
                    <Shield className="w-3 h-3" />
                    {status.localOnly ? 'localOnly: true' : 'localOnly: false'}
                  </span>
                )}
              </>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-4 text-xs">
            <div>
              <span className="text-slate-500 dark:text-slate-400">Provider: </span>
              <span className="font-mono font-medium text-slate-900 dark:text-slate-100">
                {provider}
              </span>
            </div>
            <div>
              <span className="text-slate-500 dark:text-slate-400">Model: </span>
              <span className="font-mono font-medium text-slate-900 dark:text-slate-100">
                {model}
              </span>
            </div>
            <div>
              <span className="text-slate-500 dark:text-slate-400">Available: </span>
              <span
                className={cn(
                  'font-semibold',
                  isAvailable ? 'text-emerald-500' : 'text-amber-500'
                )}
              >
                {isAvailable ? 'Yes' : 'No'}
              </span>
            </div>
          </div>
        </div>

        {installedModels.length > 0 && (
          <div className="pt-2 border-t border-slate-100 dark:border-[#1e293b]">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 mb-2">
              Installed Ollama Models ({installedModels.length})
            </p>
            <div className="flex flex-wrap gap-1.5">
              {installedModels.map((m) => (
                <span
                  key={m}
                  className="px-2 py-0.5 rounded-md font-mono text-xs bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 border border-slate-200 dark:border-slate-700"
                >
                  {m}
                </span>
              ))}
            </div>
          </div>
        )}

        {isDegraded && (
          <div className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-2.5 text-xs text-amber-700 dark:text-amber-300">
              <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
              <div>
                <p className="font-semibold">
                  AI model is currently unavailable or degraded
                </p>
                <p className="text-amber-600/90 dark:text-amber-400/90 mt-0.5">
                  {status?.message ||
                    (statusQuery.isError
                      ? extractApiError(statusQuery.error, 'Could not reach /api/v1/ai/status')
                      : 'Install and start the local Ollama model to enable full AI responses. Lexical fallback may be used where supported.')}
                </p>
              </div>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <code className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md bg-slate-900 text-emerald-300 text-xs font-mono">
                <Terminal className="w-3.5 h-3.5" />
                {setupCommand}
              </code>
              <button
                onClick={() => copyText(setupCommand, 'setup-cmd')}
                className="p-1.5 rounded-md border border-amber-500/30 hover:bg-amber-500/10 text-amber-700 dark:text-amber-300"
                title="Copy setup command"
              >
                {copiedKey === 'setup-cmd' ? (
                  <Check className="w-3.5 h-3.5 text-emerald-500" />
                ) : (
                  <Copy className="w-3.5 h-3.5" />
                )}
              </button>
            </div>
          </div>
        )}

        {isAvailable && !isDegraded && status?.message && (
          <div className="flex items-center gap-2 text-xs text-emerald-600 dark:text-emerald-400">
            <CheckCircle2 className="w-4 h-4" />
            {status.message}
          </div>
        )}
      </div>

      {/* Tabs */}
      <div className="border-b border-slate-200 dark:border-[#1e293b] flex items-center gap-1 overflow-x-auto">
        {TABS.map(({ key, label, icon: Icon }) => (
          <button
            key={key}
            onClick={() => setActiveTab(key)}
            className={cn(
              'inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium border-b-2 transition-colors whitespace-nowrap',
              activeTab === key
                ? 'border-indigo-500 text-indigo-600 dark:text-indigo-400'
                : 'border-transparent text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            )}
          >
            <Icon className="w-4 h-4" />
            {label}
          </button>
        ))}
      </div>

      {/* Tab 1: Code Q&A */}
      {activeTab === 'qa' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <h2 className="text-sm font-semibold">Ask about your code or review</h2>
            <div>
              <label htmlFor="qa-question" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                Question
              </label>
              <textarea
                id="qa-question"
                name="qaQuestion"
                rows={4}
                value={qaQuestion}
                onChange={(e) => setQaQuestion(e.target.value)}
                placeholder="e.g. Where are SQL queries constructed with string concatenation in this review?"
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
              />
            </div>
            <div>
              <label htmlFor="qa-review-id" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                Review ID (optional)
              </label>
              <input
                id="qa-review-id"
                name="qaReviewId"
                type="text"
                value={qaReviewId}
                onChange={(e) => setQaReviewId(e.target.value)}
                placeholder="UUID of a review to ground the answer"
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
              />
            </div>
            <div>
              <label htmlFor="qa-code-context" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                Code Context (optional)
              </label>
              <textarea
                id="qa-code-context"
                name="qaCodeContext"
                rows={5}
                value={qaCodeContext}
                onChange={(e) => setQaCodeContext(e.target.value)}
                placeholder="Paste relevant code snippet..."
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-xs font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
              />
            </div>
            <button
              onClick={() => qaMutation.mutate()}
              disabled={!qaQuestion.trim() || qaMutation.isPending}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
            >
              {qaMutation.isPending ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <MessageSquareCode className="w-4 h-4" />
              )}
              Ask CodeGuard AI
            </button>
          </div>

          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <div className="flex items-center justify-between gap-2">
              <h2 className="text-sm font-semibold">Answer</h2>
              {renderMetaBadges(qaResult || undefined)}
            </div>
            {!qaResult ? (
              <p className="text-xs text-slate-500 dark:text-slate-400 py-8 text-center">
                Submit a question to query <code className="font-mono">/api/v1/ai/qa</code>.
              </p>
            ) : (
              <div className="space-y-4">
                <div className="text-sm text-slate-700 dark:text-slate-200 whitespace-pre-wrap leading-relaxed">
                  {qaResult.answer || qaResult.message || 'No answer returned.'}
                </div>
                {qaResult.citations && qaResult.citations.length > 0 && (
                  <div className="pt-3 border-t border-slate-100 dark:border-[#1e293b] space-y-2">
                    <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      Citations
                    </p>
                    {qaResult.citations.map((c, idx) => (
                      <div
                        key={idx}
                        className="rounded-lg bg-slate-50 dark:bg-[#0b1120] border border-slate-200 dark:border-[#1e293b] p-3"
                      >
                        <p className="text-xs font-mono text-indigo-500">
                          {c.filePath || 'snippet'}
                          {(c.startLine ?? c.line) ? `:${c.startLine ?? c.line}` : ''}
                          {c.endLine && c.startLine && c.endLine > c.startLine ? `-${c.endLine}` : ''}
                        </p>
                        {c.snippet && (
                          <pre className="text-xs font-mono text-slate-600 dark:text-slate-300 mt-1 overflow-x-auto">
                            {c.snippet}
                          </pre>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Tab 2: Explain Bug / Fix */}
      {activeTab === 'explain' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <h2 className="text-sm font-semibold">Explain a bug or request a fix suggestion</h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                  Language
                </label>
                <select
                  value={efLanguage}
                  onChange={(e) => setEfLanguage(e.target.value)}
                  className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm"
                >
                  {LANGUAGES.map((l) => (
                    <option key={l} value={l}>
                      {l}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label htmlFor="ef-file-path" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                  File Path (optional)
                </label>
                <input
                  id="ef-file-path"
                  name="efFilePath"
                  type="text"
                  value={efFilePath}
                  onChange={(e) => setEfFilePath(e.target.value)}
                  placeholder="src/AuthService.java"
                  className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm font-mono"
                />
              </div>
            </div>
            <div>
              <label htmlFor="ef-issue" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                Issue / Finding Title (optional)
              </label>
              <input
                id="ef-issue"
                name="efIssue"
                type="text"
                value={efIssue}
                onChange={(e) => setEfIssue(e.target.value)}
                placeholder="e.g. Potential SQL injection via string concatenation"
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="ef-code" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                Code Snippet
              </label>
              <textarea
                id="ef-code"
                name="efCode"
                rows={10}
                value={efCode}
                onChange={(e) => setEfCode(e.target.value)}
                placeholder="Paste the vulnerable or buggy code here..."
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-xs font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
              />
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                onClick={() => explainMutation.mutate()}
                disabled={!efCode.trim() || explainMutation.isPending}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0b1120] hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-50"
              >
                {explainMutation.isPending ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <Sparkles className="w-4 h-4 text-indigo-500" />
                )}
                Explain Bug
              </button>
              <button
                onClick={() => fixMutation.mutate()}
                disabled={!efCode.trim() || fixMutation.isPending}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
              >
                {fixMutation.isPending ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <Wrench className="w-4 h-4" />
                )}
                Suggest Fix
              </button>
            </div>
          </div>

          <div className="space-y-4">
            <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-sm font-semibold">Explanation</h2>
                {renderMetaBadges(explainResult || undefined)}
              </div>
              {!explainResult ? (
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Run <strong>Explain Bug</strong> to inspect root cause and impact.
                </p>
              ) : (
                <div className="space-y-2 text-sm text-slate-700 dark:text-slate-200 whitespace-pre-wrap">
                  {explainResult.explanation || explainResult.message}
                  {explainResult.rootCause && (
                    <p className="text-xs text-slate-600 dark:text-slate-300">
                      <strong>Root Cause:</strong> {explainResult.rootCause}
                    </p>
                  )}
                  {explainResult.impact && (
                    <p className="text-xs text-amber-600 dark:text-amber-400">
                      <strong>Impact:</strong> {explainResult.impact}
                    </p>
                  )}
                  {explainResult.recommendation && (
                    <p className="text-xs text-emerald-600 dark:text-emerald-400">
                      <strong>Recommendation:</strong> {explainResult.recommendation}
                    </p>
                  )}
                </div>
              )}
            </div>

            <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-sm font-semibold">Suggested Fix</h2>
                {renderMetaBadges(
                  fixResult ? { ...fixResult, autoApplied: fixResult.autoApplied ?? false } : undefined
                )}
              </div>
              {!fixResult ? (
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Run <strong>Suggest Fix</strong> to generate a review-only patch (never auto-applied).
                </p>
              ) : (
                <div className="space-y-3">
                  {(fixResult.suggestion || fixResult.explanation || fixResult.rationale || fixResult.details || fixResult.message) && (
                    <p className="text-xs text-slate-600 dark:text-slate-300 whitespace-pre-wrap">
                      {fixResult.suggestion || fixResult.explanation || fixResult.rationale || fixResult.details || fixResult.message}
                    </p>
                  )}
                  {(fixResult.fixedCode || fixResult.suggestedFix || fixResult.diff) && (
                    <div className="relative">
                      <button
                        onClick={() =>
                          copyText(
                            fixResult.fixedCode || fixResult.suggestedFix || fixResult.diff || '',
                            'fix-code'
                          )
                        }
                        className="absolute top-2 right-2 inline-flex items-center gap-1 px-2 py-1 rounded text-[11px] bg-slate-800 hover:bg-slate-700 text-slate-200"
                      >
                        {copiedKey === 'fix-code' ? (
                          <Check className="w-3 h-3 text-emerald-400" />
                        ) : (
                          <Copy className="w-3 h-3" />
                        )}
                        Copy
                      </button>
                      <pre className="rounded-lg bg-[#0b1120] border border-[#1e293b] p-4 pr-16 text-xs font-mono text-slate-200 overflow-x-auto">
                        {fixResult.fixedCode || fixResult.suggestedFix || fixResult.diff}
                      </pre>
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Tab 3: Generate Tests */}
      {activeTab === 'tests' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <h2 className="text-sm font-semibold">Generate unit tests</h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                  Language
                </label>
                <select
                  value={testLanguage}
                  onChange={(e) => setTestLanguage(e.target.value)}
                  className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm"
                >
                  {LANGUAGES.map((l) => (
                    <option key={l} value={l}>
                      {l}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                  Framework
                </label>
                <select
                  value={testFramework}
                  onChange={(e) => setTestFramework(e.target.value)}
                  className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm"
                >
                  {TEST_FRAMEWORKS.map((f) => (
                    <option key={f} value={f}>
                      {f}
                    </option>
                  ))}
                </select>
              </div>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                File Path (optional)
              </label>
              <input
                type="text"
                value={testFilePath}
                onChange={(e) => setTestFilePath(e.target.value)}
                placeholder="src/PaymentService.java"
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm font-mono"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                Source Code
              </label>
              <textarea
                rows={10}
                value={testCode}
                onChange={(e) => setTestCode(e.target.value)}
                placeholder="Paste the class or function you want tests for..."
                className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-xs font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
              />
            </div>
            <button
              onClick={() => testsMutation.mutate()}
              disabled={!testCode.trim() || testsMutation.isPending}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
            >
              {testsMutation.isPending ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <FlaskConical className="w-4 h-4" />
              )}
              Generate Tests
            </button>
          </div>

          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-sm font-semibold">Generated Test Suite</h2>
              {renderMetaBadges(
                testResult
                  ? { ...testResult, autoApplied: testResult.autoApplied ?? false }
                  : undefined
              )}
            </div>
            {!testResult ? (
              <p className="text-xs text-slate-500 dark:text-slate-400 py-8 text-center">
                Paste code and click <strong>Generate Tests</strong>.
              </p>
            ) : (
              <div className="space-y-3">
                {(testResult.details || testResult.explanation || testResult.message) && (
                  <p className="text-xs text-slate-600 dark:text-slate-300">
                    {testResult.details || testResult.explanation || testResult.message}
                  </p>
                )}
                {(testResult.generatedTests || testResult.testCode || testResult.tests) && (
                  <div className="relative">
                    <button
                      onClick={() =>
                        copyText(testResult.generatedTests || testResult.testCode || testResult.tests || '', 'gen-tests')
                      }
                      className="absolute top-2 right-2 inline-flex items-center gap-1 px-2 py-1 rounded text-[11px] bg-slate-800 hover:bg-slate-700 text-slate-200"
                    >
                      {copiedKey === 'gen-tests' ? (
                        <Check className="w-3 h-3 text-emerald-400" />
                      ) : (
                        <Copy className="w-3 h-3" />
                      )}
                      Copy Tests
                    </button>
                    <pre className="rounded-lg bg-[#0b1120] border border-[#1e293b] p-4 pr-24 text-xs font-mono text-slate-200 overflow-x-auto max-h-[480px]">
                      {testResult.generatedTests || testResult.testCode || testResult.tests}
                    </pre>
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      )}

      {/* Tab 4: Semantic Search */}
      {activeTab === 'search' && (
        <div className="space-y-4">
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              <div className="md:col-span-2">
                <label htmlFor="search-query" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                  Search Query
                </label>
                <input
                  id="search-query"
                  name="searchQuery"
                  type="text"
                  value={searchQueryText}
                  onChange={(e) => setSearchQueryText(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && searchQueryText.trim()) {
                      searchMutation.mutate();
                    }
                  }}
                  placeholder="e.g. JWT token validation or database password lookup"
                  className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
                />
              </div>
              <div>
                <label htmlFor="search-review-id" className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1.5">
                  Review ID (optional)
                </label>
                <input
                  id="search-review-id"
                  name="searchReviewId"
                  type="text"
                  value={searchReviewId}
                  onChange={(e) => setSearchReviewId(e.target.value)}
                  placeholder="Filter by review UUID"
                  className="w-full rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-3 py-2 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
                />
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <button
                onClick={() => searchMutation.mutate()}
                disabled={!searchQueryText.trim() || searchMutation.isPending}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
              >
                {searchMutation.isPending ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <Search className="w-4 h-4" />
                )}
                Search Codebase
              </button>
              {searchResult && !searchMode.includes('LEXICAL_FALLBACK') && renderMetaBadges({
                mode: searchMode || undefined,
                provider: searchResult.provider,
                model: searchResult.model,
              })}
            </div>
          </div>

          {searchResult && searchMode.includes('LEXICAL_FALLBACK') && (
            <div className="rounded-lg border border-orange-500/30 bg-orange-500/5 px-4 py-2.5 text-xs text-orange-700 dark:text-orange-300 flex items-center gap-2">
              <AlertTriangle className="w-4 h-4 shrink-0" />
              <span>
                <strong>LEXICAL_FALLBACK</strong>: Vector embeddings are unavailable, so keyword/lexical matching was used instead of semantic embeddings.
              </span>
            </div>
          )}

          {searchResult && searchHits.length === 0 ? (
            <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-8 text-center text-xs text-slate-500">
              {searchResult.message || 'No matching code chunks found.'}
            </div>
          ) : (
            <div className="space-y-3">
              {searchHits.map((hit, idx) => (
                <div
                  key={hit.id || idx}
                  className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-4 space-y-2"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2 font-mono text-xs">
                      <span className="text-indigo-500 font-medium">
                        {hit.filePath || hit.symbolName || hit.symbol || 'code chunk'}
                      </span>
                      {(hit.startLine ?? hit.lineStart) !== undefined && (
                        <span className="text-slate-500">
                          L{hit.startLine ?? hit.lineStart}
                          {(hit.endLine ?? hit.lineEnd) ? `–${hit.endLine ?? hit.lineEnd}` : ''}
                        </span>
                      )}
                    </div>
                    <div className="flex items-center gap-2 text-[11px] text-slate-500">
                      {hit.source && (
                        <span className="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 uppercase">
                          {hit.source}
                        </span>
                      )}
                      {hit.score !== undefined && (
                        <span className="tabular-nums font-mono">
                          score: {hit.score.toFixed(3)}
                        </span>
                      )}
                    </div>
                  </div>
                  {(hit.snippet || hit.content) && (
                    <pre className="rounded-lg bg-[#0b1120] border border-[#1e293b] p-3 text-xs font-mono text-slate-200 overflow-x-auto max-h-56">
                      {hit.snippet || hit.content}
                    </pre>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
