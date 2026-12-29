import React, { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowLeft,
  Check,
  Code2,
  Copy,
  Download,
  FileText,
  FlaskConical,
  Loader2,
  Network,
  RefreshCw,
  ShieldAlert,
  Sparkles,
  Trash2,
  Wrench,
} from 'lucide-react';
import { reviewApi } from '../lib/api';
import { toast } from '../store/toastStore';
import { cn, extractApiError, formatDateTime, formatDuration, normalizeList } from '../lib/utils';
import { QualityGatePill, SeverityBadge, StatusBadge } from '../components/ui/Badges';
import { EmptyState } from '../components/ui/EmptyState';
import { CardSkeleton, Skeleton } from '../components/ui/Skeleton';
import { MonacoReviewWorkspace } from '../components/reviews/MonacoReviewWorkspace';
import type { FeedbackAction, Review, ReviewDetailResponse, ReviewFile, ReviewFinding } from '../types';

type TabKey = 'overview' | 'code' | 'risks' | 'tests' | 'architecture';

export const ReviewWorkspacePage: React.FC = () => {
  const { id = '' } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<TabKey>('overview');
  const [copiedIdx, setCopiedIdx] = useState<number | null>(null);
  const [downloading, setDownloading] = useState<'json' | 'pdf' | 'sarif' | null>(null);

  const reviewQuery = useQuery({
    queryKey: ['review', id],
    queryFn: () => reviewApi.get(id),
    enabled: Boolean(id),
    refetchInterval: (q) => {
      const raw = q.state.data as ReviewDetailResponse | Review | undefined;
      const rev = raw && 'review' in raw ? raw.review : raw;
      const s = rev?.status?.toUpperCase();
      return s === 'RUNNING' || s === 'PENDING' || s === 'QUEUED' || s === 'IN_PROGRESS' || s === 'ANALYZING' || s === 'AI_REVIEW'
        ? 4000
        : false;
    },
  });

  const findingsQuery = useQuery({
    queryKey: ['review', id, 'findings'],
    queryFn: () => reviewApi.findings(id),
    enabled: Boolean(id),
  });

  const filesQuery = useQuery({
    queryKey: ['review', id, 'files'],
    queryFn: () => reviewApi.files(id),
    enabled: Boolean(id),
  });

  const intelQuery = useQuery({
    queryKey: ['review', id, 'intelligence'],
    queryFn: () => reviewApi.intelligence(id),
    enabled: Boolean(id),
  });

  const recheckMutation = useMutation({
    mutationFn: () => reviewApi.recheck(id),
    onSuccess: () => {
      toast.success('Recheck started', 'Re-running analysis on this review.');
      queryClient.invalidateQueries({ queryKey: ['review', id] });
    },
    onError: (err) => toast.error('Recheck failed', extractApiError(err)),
  });

  const feedbackMutation = useMutation({
    mutationFn: (payload: { findingId: string; action: FeedbackAction; comment?: string }) =>
      reviewApi.feedback(id, payload),
    onSuccess: () => {
      toast.success('Feedback saved');
      queryClient.invalidateQueries({ queryKey: ['review', id, 'findings'] });
    },
    onError: (err) => toast.error('Failed to save feedback', extractApiError(err)),
  });

  const deleteSnapshotsMutation = useMutation({
    mutationFn: () => reviewApi.deleteSnapshots(id),
    onSuccess: (data) => {
      toast.success(
        'Source snapshots deleted',
        data?.message || `Removed ${data?.deletedCount ?? 'all'} stored source snapshot(s) for privacy compliance.`
      );
      queryClient.invalidateQueries({ queryKey: ['review', id] });
      queryClient.invalidateQueries({ queryKey: ['review', id, 'files'] });
    },
    onError: (err) => toast.error('Failed to delete snapshots', extractApiError(err)),
  });

  const handleDeleteSnapshots = () => {
    const confirmed = window.confirm(
      'Delete all stored source code snapshots for this review?\n\nThis GDPR/privacy action permanently removes source code files from storage while keeping findings and reports intact. This cannot be undone.'
    );
    if (!confirmed) return;
    deleteSnapshotsMutation.mutate();
  };

  const handleDownload = async (format: 'json' | 'pdf' | 'sarif') => {
    setDownloading(format);
    try {
      await reviewApi.downloadReport(id, format);
      toast.success(`Report downloaded (${format.toUpperCase()})`);
    } catch (err) {
      toast.error('Download failed', extractApiError(err));
    } finally {
      setDownloading(null);
    }
  };

  const handleCopy = (text: string, idx: number) => {
    navigator.clipboard.writeText(text);
    setCopiedIdx(idx);
    toast.success('Copied to clipboard');
    setTimeout(() => setCopiedIdx(null), 1800);
  };

  const rawDetail = reviewQuery.data as ReviewDetailResponse | Review | undefined;
  const review: Review | undefined =
    rawDetail && 'review' in rawDetail ? rawDetail.review : rawDetail;
  const repositoryName =
    (rawDetail && 'repositoryName' in rawDetail ? rawDetail.repositoryName : undefined) ||
    review?.repositoryName;
  const toolReports =
    (rawDetail && 'toolResults' in rawDetail ? rawDetail.toolResults : undefined) ||
    review?.toolResults ||
    review?.toolReports ||
    review?.tools ||
    [];
  const insights = rawDetail && 'insights' in rawDetail ? rawDetail.insights : undefined;

  const findings = normalizeList<ReviewFinding>(findingsQuery.data);
  const files = normalizeList<ReviewFile>(filesQuery.data);
  const intel = intelQuery.data;
  const risks = intel?.riskScenarios || intel?.productionRisks || [];
  const testGaps = intel?.testGaps || [];
  const dependencies = intel?.dependencies || [];
  const circularDeps = intel?.circularDependencies || [];
  const circularDepEdges = dependencies.filter((d) => d.circular);
  const totalFindingsCount =
    review?.findingsCount ??
    review?.totalFindings ??
    ((review?.criticalCount ?? 0) +
      (review?.highCount ?? 0) +
      (review?.mediumCount ?? 0) +
      (review?.lowCount ?? 0) +
      (review?.infoCount ?? 0) ||
      findings.length);

  const TABS: Array<{ key: TabKey; label: string; icon: React.ElementType; count?: number }> = [
    { key: 'overview', label: 'Overview & Tools', icon: FileText },
    { key: 'code', label: 'Code Workspace', icon: Code2, count: findings.length },
    { key: 'risks', label: 'Production Risks', icon: AlertTriangle, count: risks.length },
    { key: 'tests', label: 'Test Gaps', icon: FlaskConical, count: testGaps.length },
    { key: 'architecture', label: 'Architecture', icon: Network, count: dependencies.length },
  ];

  return (
    <div className="space-y-6">
      {/* Top breadcrumb & actions */}
      <div className="flex flex-col lg:flex-row lg:items-start lg:justify-between gap-4">
        <div>
          <Link
            to="/reviews"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-500 hover:text-indigo-500 mb-2"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            Back to Reviews
          </Link>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
              {review?.title || (reviewQuery.isLoading ? 'Loading review...' : `Review ${id.slice(0, 8)}`)}
            </h1>
            {review && <StatusBadge status={review.status} />}
            {review && (
              <QualityGatePill
                status={
                  review.qualityGateDecision ||
                  review.qualityGateStatus ||
                  review.qualityGate
                }
              />
            )}
          </div>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1 font-mono">
            {repositoryName ? `${repositoryName} • ` : ''}
            ID: {id}
            {review?.createdAt ? ` • ${formatDateTime(review.createdAt)}` : ''}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            onClick={() => recheckMutation.mutate()}
            disabled={recheckMutation.isPending}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            {recheckMutation.isPending ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : (
              <RefreshCw className="w-3.5 h-3.5" />
            )}
            Recheck
          </button>
          <button
            onClick={handleDeleteSnapshots}
            disabled={deleteSnapshotsMutation.isPending}
            title="Permanently delete stored source code snapshots (GDPR/privacy)"
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-red-200 dark:border-red-500/30 text-red-600 dark:text-red-400 bg-white dark:bg-[#0f172a] hover:bg-red-50 dark:hover:bg-red-500/10 disabled:opacity-50"
          >
            {deleteSnapshotsMutation.isPending ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : (
              <Trash2 className="w-3.5 h-3.5" />
            )}
            Delete Snapshots
          </button>
          <button
            onClick={() => handleDownload('json')}
            disabled={downloading !== null}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            {downloading === 'json' ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : (
              <Download className="w-3.5 h-3.5" />
            )}
            JSON Report
          </button>
          <button
            onClick={() => handleDownload('sarif')}
            disabled={downloading !== null}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            {downloading === 'sarif' ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : (
              <Download className="w-3.5 h-3.5" />
            )}
            SARIF
          </button>
          <button
            onClick={() => handleDownload('pdf')}
            disabled={downloading !== null}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
          >
            {downloading === 'pdf' ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : (
              <Download className="w-3.5 h-3.5" />
            )}
            PDF Report
          </button>
        </div>
      </div>

      {/* Tabs */}
      <div className="border-b border-slate-200 dark:border-[#1e293b] flex items-center gap-1 overflow-x-auto">
        {TABS.map(({ key, label, icon: Icon, count }) => (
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
            {count !== undefined && (
              <span className="px-1.5 py-0.5 rounded-full text-[11px] bg-slate-200/80 dark:bg-slate-800 text-slate-600 dark:text-slate-300">
                {count}
              </span>
            )}
          </button>
        ))}
      </div>

      {/* Tab Content */}
      {activeTab === 'overview' && (
        <div className="space-y-6">
          {reviewQuery.isLoading ? (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <CardSkeleton />
              <CardSkeleton />
              <CardSkeleton />
              <CardSkeleton />
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Quality Score
                </p>
                <p className="text-3xl font-bold mt-1.5 tabular-nums">
                  {review?.qualityScore ?? review?.overallScore ?? '—'}
                </p>
                <p className="text-xs text-slate-500 mt-1">Out of 100</p>
              </div>
              <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Total Findings
                </p>
                <p className="text-3xl font-bold mt-1.5 tabular-nums">
                  {totalFindingsCount}
                </p>
                <p className="text-xs text-slate-500 mt-1">
                  {review?.criticalCount ?? 0} critical · {review?.highCount ?? 0} high
                </p>
              </div>
              <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Files Analyzed
                </p>
                <p className="text-3xl font-bold mt-1.5 tabular-nums">
                  {review?.filesAnalyzed ?? review?.filesCount ?? review?.totalFiles ?? files.length}
                </p>
                <p className="text-xs text-slate-500 mt-1">
                  Duration: {formatDuration(review?.durationMs)}
                </p>
              </div>
              <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
                <p className="text-xs font-medium uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  AI Review Status
                </p>
                <div className="mt-2">
                  <StatusBadge status={review?.aiStatus || review?.status} />
                </div>
                <p className="text-xs text-slate-500 mt-2 truncate">
                  {review?.aiProviderUsed || review?.aiProvider || 'Default provider'}
                  {review?.aiModel ? ` · ${review.aiModel}` : ''}
                </p>
              </div>
            </div>
          )}

          {/* Cyber Security, Backdoors, Loopholes & Optimization Intelligence */}
          {insights && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
              <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-4">
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Security Grade
                </p>
                <p className={cn(
                  'text-3xl font-bold mt-1',
                  insights.securityGrade === 'A' ? 'text-emerald-500' :
                  insights.securityGrade === 'B' ? 'text-cyan-500' :
                  insights.securityGrade === 'C' ? 'text-amber-500' : 'text-red-500'
                )}>
                  {insights.securityGrade}
                </p>
                <p className="text-[11px] text-slate-500 mt-0.5">OWASP + static depth</p>
              </div>
              <button
                onClick={() => setActiveTab('code')}
                className="text-left rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-4 hover:border-red-500/40 transition-colors"
              >
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Backdoors
                </p>
                <p className={cn(
                  'text-3xl font-bold mt-1 tabular-nums',
                  insights.backdoorCount > 0 ? 'text-red-500' : 'text-emerald-500'
                )}>
                  {insights.backdoorCount}
                </p>
                <p className="text-[11px] text-slate-500 mt-0.5">Shells, bypasses, droppers</p>
              </button>
              <button
                onClick={() => setActiveTab('code')}
                className="text-left rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-4 hover:border-amber-500/40 transition-colors"
              >
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Loopholes
                </p>
                <p className={cn(
                  'text-3xl font-bold mt-1 tabular-nums',
                  insights.loopholeCount > 0 ? 'text-amber-500' : 'text-emerald-500'
                )}>
                  {insights.loopholeCount}
                </p>
                <p className="text-[11px] text-slate-500 mt-0.5">XXE, JWT, TLS, cookies</p>
              </button>
              <button
                onClick={() => setActiveTab('code')}
                className="text-left rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-4 hover:border-cyan-500/40 transition-colors"
              >
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Optimization Score
                </p>
                <p className="text-3xl font-bold mt-1 tabular-nums text-cyan-500">
                  {insights.optimizationScore}/100
                </p>
                <p className="text-[11px] text-slate-500 mt-0.5">
                  {insights.optimizationCount} hotspot(s) · ~{insights.estimatedOptimizationGainPct}% est. gain
                </p>
              </button>
              <button
                onClick={() => setActiveTab('code')}
                className="text-left rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-4 hover:border-indigo-500/40 transition-colors"
              >
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Fix Suggestions
                </p>
                <p className="text-3xl font-bold mt-1 tabular-nums text-indigo-500">
                  {insights.suggestionsCount}
                </p>
                <p className="text-[11px] text-slate-500 mt-0.5">Actionable in Code Workspace</p>
              </button>
            </div>
          )}

          {(review?.aiSummary || review?.summary) && (
            <div className="rounded-xl border border-indigo-500/20 bg-indigo-500/5 p-5">
              <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-indigo-500 mb-2">
                <Sparkles className="w-4 h-4" />
                AI Executive Summary
              </div>
              <p className="text-sm text-slate-700 dark:text-slate-200 leading-relaxed whitespace-pre-wrap">
                {review.aiSummary || review.summary}
              </p>
            </div>
          )}

          {/* Tool Reports */}
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200 dark:border-[#1e293b] flex items-center gap-2">
              <Wrench className="w-4 h-4 text-cyan-500" />
              <h2 className="text-sm font-semibold">Analyzer Tool Status</h2>
            </div>
            {toolReports.length === 0 ? (
              <div className="p-6 text-xs text-slate-500 dark:text-slate-400">
                No individual tool reports recorded for this review yet.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-5 py-3">Tool</th>
                      <th className="px-5 py-3">Status</th>
                      <th className="px-5 py-3">Findings</th>
                      <th className="px-5 py-3">Duration</th>
                      <th className="px-5 py-3">Summary</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                    {toolReports.map((t, i) => (
                      <tr key={t.id || i}>
                        <td className="px-5 py-3 font-medium">
                          {t.toolName || t.tool || t.name || 'Analyzer'}
                        </td>
                        <td className="px-5 py-3">
                          <StatusBadge status={t.status} />
                        </td>
                        <td className="px-5 py-3 tabular-nums">{t.findingsCount ?? 0}</td>
                        <td className="px-5 py-3 text-xs text-slate-500">
                          {formatDuration(t.durationMs)}
                        </td>
                        <td className="px-5 py-3 text-xs text-slate-500 dark:text-slate-400">
                          {t.error || t.details || t.summary || '—'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {activeTab === 'code' && (
        filesQuery.isLoading ? (
          <Skeleton className="h-[600px] w-full rounded-xl" />
        ) : (
          <MonacoReviewWorkspace
            files={files}
            findings={findings}
            submittingFeedback={feedbackMutation.isPending}
            onFeedback={async (findingId, action, comment) => {
              await feedbackMutation.mutateAsync({ findingId, action, comment });
            }}
          />
        )
      )}

      {activeTab === 'risks' && (
        <div className="space-y-4">
          {risks.length === 0 ? (
            <EmptyState
              icon={ShieldAlert}
              title="No production risks flagged"
              description="No critical runtime, concurrency, memory, or reliability risks were identified."
            />
          ) : (
            risks.map((risk, idx) => (
              <div
                key={risk.id || idx}
                className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-2"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <SeverityBadge severity={risk.severity} />
                    <h3 className="text-sm font-semibold">
                      {risk.scenario || risk.title || 'Production Risk'}
                    </h3>
                  </div>
                  {(risk.affectedComponent || risk.filePath) && (
                    <span className="font-mono text-xs text-slate-500">
                      {risk.affectedComponent || risk.filePath}
                      {risk.line ? `:${risk.line}` : ''}
                    </span>
                  )}
                </div>
                {(risk.description || risk.evidence || risk.potentialImpact) && (
                  <p className="text-sm text-slate-600 dark:text-slate-300">
                    {risk.description || risk.potentialImpact || risk.evidence}
                  </p>
                )}
                {(risk.mitigation || risk.recommendation) && (
                  <p className="text-xs text-emerald-600 dark:text-emerald-400 bg-emerald-500/5 border border-emerald-500/20 rounded-lg p-3">
                    <strong>Mitigation:</strong> {risk.mitigation || risk.recommendation}
                  </p>
                )}
              </div>
            ))
          )}
        </div>
      )}

      {activeTab === 'tests' && (
        <div className="space-y-4">
          {testGaps.length === 0 ? (
            <EmptyState
              icon={FlaskConical}
              title="No test gaps detected"
              description="All analyzed components have sufficient test coverage or no gaps were returned."
            />
          ) : (
            testGaps.map((gap, idx) => {
              const code = gap.junitSkeleton || gap.suggestedTest;
              return (
                <div
                  key={gap.id || idx}
                  className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-3"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <SeverityBadge
                        severity={gap.riskLevel || gap.severity || gap.priority || 'MEDIUM'}
                      />
                      <h3 className="text-sm font-semibold font-mono">
                        {gap.symbolName ||
                          gap.target ||
                          `${gap.className || ''}${gap.methodName ? `.${gap.methodName}` : ''}` ||
                          'Untested unit'}
                      </h3>
                    </div>
                    {gap.filePath && (
                      <span className="text-xs font-mono text-slate-500">{gap.filePath}</span>
                    )}
                  </div>
                  {(gap.reason || gap.description) && (
                    <p className="text-sm text-slate-600 dark:text-slate-300">
                      {gap.reason || gap.description}
                    </p>
                  )}
                  {code && (
                    <div className="relative">
                      <button
                        onClick={() => handleCopy(code, idx)}
                        className="absolute top-2.5 right-2.5 inline-flex items-center gap-1 px-2 py-1 rounded-md text-[11px] font-medium bg-slate-800 hover:bg-slate-700 text-slate-200"
                      >
                        {copiedIdx === idx ? (
                          <Check className="w-3 h-3 text-emerald-400" />
                        ) : (
                          <Copy className="w-3 h-3" />
                        )}
                        {copiedIdx === idx ? 'Copied' : 'Copy JUnit'}
                      </button>
                      <pre className="rounded-lg bg-[#0b1120] border border-[#1e293b] p-4 pr-24 text-xs font-mono text-slate-200 overflow-x-auto">
                        {code}
                      </pre>
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      )}

      {activeTab === 'architecture' && (
        <div className="space-y-4">
          {(circularDeps.length > 0 || circularDepEdges.length > 0) && (
            <div className="rounded-xl border border-amber-500/30 bg-amber-500/5 p-5 space-y-2">
              <h3 className="text-sm font-semibold text-amber-600 dark:text-amber-400 flex items-center gap-2">
                <AlertTriangle className="w-4 h-4" />
                Circular Dependencies ({circularDeps.length || circularDepEdges.length})
              </h3>
              <ul className="space-y-1.5 text-xs font-mono text-slate-700 dark:text-slate-300">
                {circularDeps.map((c, i) => (
                  <li key={`c-${i}`}>
                    {(c.cycle || c.path || c.modules || []).join(' → ') || c.description}
                  </li>
                ))}
                {circularDepEdges.map((d, i) => (
                  <li key={`e-${i}`}>
                    {d.sourceModule || d.from || d.source} ↔ {d.targetModule || d.to || d.target}
                  </li>
                ))}
              </ul>
            </div>
          )}

          {dependencies.length === 0 ? (
            <EmptyState
              icon={Network}
              title="No architecture dependencies recorded"
              description="Module dependency edges will appear here after architecture analysis runs."
            />
          ) : (
            <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-5 py-3">Source Module</th>
                      <th className="px-5 py-3">Target Module</th>
                      <th className="px-5 py-3">Type</th>
                      <th className="px-5 py-3">Flag</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                    {dependencies.map((d, i) => (
                      <tr key={d.id || i}>
                        <td className="px-5 py-2.5 font-mono text-xs">
                          {d.sourceModule || d.from || d.source}
                        </td>
                        <td className="px-5 py-2.5 font-mono text-xs">
                          {d.targetModule || d.to || d.target}
                        </td>
                        <td className="px-5 py-2.5 text-xs text-slate-500">
                          {d.dependencyType || d.type || 'import'}
                        </td>
                        <td className="px-5 py-2.5">
                          {d.circular ? (
                            <SeverityBadge severity="HIGH" />
                          ) : d.violation ? (
                            <SeverityBadge severity="MEDIUM" />
                          ) : (
                            <span className="text-xs text-emerald-500">OK</span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
