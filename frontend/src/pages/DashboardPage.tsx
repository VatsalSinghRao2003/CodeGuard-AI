import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  ArrowRight,
  FileCode2,
  GitBranch,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  UploadCloud,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { analyticsApi, reviewApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { KpiCard } from '../components/ui/KpiCard';
import { CardSkeleton, TableSkeleton } from '../components/ui/Skeleton';
import { EmptyState } from '../components/ui/EmptyState';
import { QualityGatePill, StatusBadge } from '../components/ui/Badges';
import { ZipUploadModal } from '../components/reviews/ZipUploadModal';
import { AnalyzeSnippetModal } from '../components/reviews/AnalyzeSnippetModal';
import { formatRelativeTime, normalizeList, SEVERITY_COLORS } from '../lib/utils';
import type { Review, Severity } from '../types';

export const DashboardPage: React.FC = () => {
  const navigate = useNavigate();
  const { activeOrgId } = useAuthStore();
  const [uploadOpen, setUploadOpen] = useState(false);
  const [snippetOpen, setSnippetOpen] = useState(false);

  const dashQuery = useQuery({
    queryKey: ['analytics', 'dashboard', activeOrgId],
    queryFn: () => analyticsApi.dashboard(activeOrgId ? { organizationId: activeOrgId } : undefined),
    retry: 1,
  });

  const reviewsQuery = useQuery({
    queryKey: ['reviews', 'recent', activeOrgId],
    queryFn: () =>
      reviewApi.list({
        page: 0,
        size: 8,
        ...(activeOrgId ? { organizationId: activeOrgId } : {}),
      }),
    retry: 1,
  });

  const dash = dashQuery.data;
  const recentReviews = normalizeList<Review>(
    dash?.recentReviews?.length ? dash.recentReviews : reviewsQuery.data
  );

  const qualityTrend = dash?.qualityTrend ?? [];
  const findingsBySeverity = dash?.findingsBySeverity?.length
    ? dash.findingsBySeverity
    : dash?.severityBreakdown
      ? Object.entries(dash.severityBreakdown).map(([severity, count]) => ({
          severity,
          count: Number(count || 0),
        }))
      : [];
  const reviewActivity = dash?.reviewActivity ?? [];

  const totalRepos = dash?.connectedRepositories ?? dash?.totalRepositories ?? 0;
  const totalReviews = dash?.totalReviews ?? recentReviews.length;
  const avgScore =
    dash?.averageQualityScore ??
    dash?.qualityScore ??
    (qualityTrend.length > 0
      ? qualityTrend.reduce((sum, p) => sum + Number(p.score || 0), 0) / qualityTrend.length
      : undefined);
  const criticalCount = dash?.openCritical ?? dash?.criticalFindings ?? 0;
  const passRate = dash?.reviewSuccessRate ?? dash?.passRate;
  const highCount = dash?.severityBreakdown?.HIGH ?? dash?.highFindings;

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            Dashboard
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Real-time overview of code quality, security posture, and review activity.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            onClick={() => setSnippetOpen(true)}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
          >
            <Sparkles className="w-4 h-4 text-cyan-500" />
            Analyze Snippet
          </button>
          <button
            onClick={() => setUploadOpen(true)}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white transition-colors"
          >
            <UploadCloud className="w-4 h-4" />
            Upload ZIP
          </button>
        </div>
      </div>

      {/* KPIs */}
      {dashQuery.isLoading ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <KpiCard
            label="Repositories"
            value={totalRepos}
            sublabel="Connected & scanned"
            icon={GitBranch}
            accent="indigo"
          />
          <KpiCard
            label="Total Reviews"
            value={totalReviews}
            sublabel={passRate !== undefined ? `${passRate}% completion rate` : 'All time reviews'}
            icon={FileCode2}
            accent="cyan"
          />
          <KpiCard
            label="Quality Score"
            value={avgScore !== undefined ? `${Math.round(avgScore)}` : '—'}
            sublabel={avgScore !== undefined ? 'Average across reviews' : 'No scored reviews yet'}
            icon={ShieldCheck}
            accent="emerald"
          />
          <KpiCard
            label="Critical Findings"
            value={criticalCount}
            sublabel={
              dash?.securityFindings !== undefined
                ? `${dash.securityFindings} security findings`
                : highCount !== undefined
                  ? `${highCount} high severity`
                  : 'Open critical issues'
            }
            icon={ShieldAlert}
            accent={criticalCount > 0 ? 'red' : 'amber'}
          />
        </div>
      )}

      {/* Charts */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="lg:col-span-2 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                Quality Score Trend
              </h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Historical quality score across completed reviews
              </p>
            </div>
          </div>
          {qualityTrend.length === 0 ? (
            <EmptyState
              icon={Activity}
              title="No trend data yet"
              description="Complete code reviews to populate quality score trends over time."
              className="py-10 border-0 bg-transparent"
            />
          ) : (
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={qualityTrend}>
                  <defs>
                    <linearGradient id="scoreGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#6366f1" stopOpacity={0.35} />
                      <stop offset="95%" stopColor="#6366f1" stopOpacity={0} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" stroke="#334155" opacity={0.25} />
                  <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#94a3b8' }} />
                  <YAxis domain={[0, 100]} tick={{ fontSize: 11, fill: '#94a3b8' }} />
                  <Tooltip
                    contentStyle={{
                      backgroundColor: '#0f172a',
                      borderColor: '#1e293b',
                      borderRadius: '8px',
                      fontSize: '12px',
                      color: '#f8fafc',
                    }}
                  />
                  <Area
                    type="monotone"
                    dataKey="score"
                    stroke="#6366f1"
                    strokeWidth={2}
                    fillOpacity={1}
                    fill="url(#scoreGrad)"
                  />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
          <div className="mb-4">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Findings by Severity
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Distribution of detected issues
            </p>
          </div>
          {findingsBySeverity.length === 0 ? (
            <EmptyState
              icon={ShieldAlert}
              title="No findings yet"
              description="Severity distribution appears after your first scan."
              className="py-10 border-0 bg-transparent"
            />
          ) : (
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={findingsBySeverity}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#334155" opacity={0.25} />
                  <XAxis dataKey="severity" tick={{ fontSize: 11, fill: '#94a3b8' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#94a3b8' }} />
                  <Tooltip
                    contentStyle={{
                      backgroundColor: '#0f172a',
                      borderColor: '#1e293b',
                      borderRadius: '8px',
                      fontSize: '12px',
                      color: '#f8fafc',
                    }}
                  />
                  <Bar dataKey="count" radius={[6, 6, 0, 0]}>
                    {findingsBySeverity.map((entry, idx) => (
                      <Cell
                        key={idx}
                        fill={
                          SEVERITY_COLORS[(entry.severity || 'INFO').toUpperCase() as Severity] ||
                          '#6366f1'
                        }
                      />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      {/* Review Activity */}
      {reviewActivity.length > 0 && (
        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
          <div className="mb-4">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Review Activity
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Daily review volume across repositories
            </p>
          </div>
          <div className="h-48">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={reviewActivity}>
                <CartesianGrid strokeDasharray="3 3" stroke="#334155" opacity={0.25} />
                <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#94a3b8' }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#94a3b8' }} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: '#0f172a',
                    borderColor: '#1e293b',
                    borderRadius: '8px',
                    fontSize: '12px',
                    color: '#f8fafc',
                  }}
                />
                <Bar dataKey="count" fill="#06b6d4" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      )}

      {/* Recent Reviews Table */}
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
            Recent Reviews
          </h2>
          <Link
            to="/reviews"
            className="inline-flex items-center gap-1 text-xs font-medium text-indigo-500 hover:text-indigo-400"
          >
            View all
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>

        {reviewsQuery.isLoading && !dash?.recentReviews ? (
          <TableSkeleton rows={4} cols={6} />
        ) : recentReviews.length === 0 ? (
          <EmptyState
            icon={FileCode2}
            title="No reviews yet — upload a ZIP repository or submit code to begin"
            description="Run your first automated security, architecture, and quality review in seconds."
            action={
              <div className="flex flex-wrap gap-2 justify-center">
                <button
                  onClick={() => setUploadOpen(true)}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
                >
                  <UploadCloud className="w-4 h-4" />
                  Upload ZIP Repository
                </button>
                <button
                  onClick={() => setSnippetOpen(true)}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <Sparkles className="w-4 h-4 text-cyan-500" />
                  Analyze Code Snippet
                </button>
              </div>
            }
          />
        ) : (
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                    <th className="px-4 py-3">Review</th>
                    <th className="px-4 py-3">Repository</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Quality Gate</th>
                    <th className="px-4 py-3">Score</th>
                    <th className="px-4 py-3">Findings</th>
                    <th className="px-4 py-3 text-right">Created</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                  {recentReviews.map((review) => (
                    <tr
                      key={review.id}
                      onClick={() => navigate(`/reviews/${review.id}`)}
                      className="cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors"
                    >
                      <td className="px-4 py-3 font-medium text-slate-900 dark:text-slate-100">
                        {review.title || `Review ${review.id.slice(0, 8)}`}
                      </td>
                      <td className="px-4 py-3 text-slate-600 dark:text-slate-300 font-mono text-xs">
                        {review.repositoryName || '—'}
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge status={review.status} />
                      </td>
                      <td className="px-4 py-3">
                        <QualityGatePill
                          status={
                            review.qualityGateDecision ||
                            review.qualityGateStatus ||
                            review.qualityGate
                          }
                        />
                      </td>
                      <td className="px-4 py-3 tabular-nums font-medium">
                        {review.qualityScore ?? review.overallScore ?? '—'}
                      </td>
                      <td className="px-4 py-3 tabular-nums text-slate-600 dark:text-slate-300">
                        {review.findingsCount ??
                          review.totalFindings ??
                          (review.criticalCount ?? 0) +
                            (review.highCount ?? 0) +
                            (review.mediumCount ?? 0) +
                            (review.lowCount ?? 0) +
                            (review.infoCount ?? 0)}
                      </td>
                      <td className="px-4 py-3 text-right text-xs text-slate-500 dark:text-slate-400">
                        {formatRelativeTime(review.createdAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </div>

      <ZipUploadModal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        onSuccess={(review) => navigate(`/reviews/${review.id}`)}
      />
      <AnalyzeSnippetModal
        open={snippetOpen}
        onClose={() => setSnippetOpen(false)}
        onSuccess={(review) => navigate(`/reviews/${review.id}`)}
      />
    </div>
  );
};
