import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { FileCode2, RefreshCw, Search, Sparkles, UploadCloud } from 'lucide-react';
import { reviewApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { formatRelativeTime, normalizeList } from '../lib/utils';
import { EmptyState } from '../components/ui/EmptyState';
import { TableSkeleton } from '../components/ui/Skeleton';
import { QualityGatePill, StatusBadge } from '../components/ui/Badges';
import { AnalyzeSnippetModal } from '../components/reviews/AnalyzeSnippetModal';
import { ZipUploadModal } from '../components/reviews/ZipUploadModal';
import type { Review } from '../types';

export const ReviewsPage: React.FC = () => {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { activeOrgId } = useAuthStore();

  const [snippetOpen, setSnippetOpen] = useState(false);
  const [uploadOpen, setUploadOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  const reviewsQuery = useQuery({
    queryKey: ['reviews', 'list', activeOrgId, statusFilter],
    queryFn: () =>
      reviewApi.list({
        page: 0,
        size: 50,
        ...(activeOrgId ? { organizationId: activeOrgId } : {}),
        ...(statusFilter !== 'ALL' ? { status: statusFilter } : {}),
      }),
    retry: 1,
  });

  const reviews = normalizeList<Review>(reviewsQuery.data).filter((r) => {
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return `${r.title || ''} ${r.repositoryName || ''} ${r.id}`.toLowerCase().includes(q);
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            Reviews &amp; Quick Code Review
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Inspect past analysis runs or paste code directly to run an instant review.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            onClick={() => queryClient.invalidateQueries({ queryKey: ['reviews'] })}
            className="p-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
            aria-label="Refresh reviews"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
          <button
            onClick={() => setUploadOpen(true)}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            <UploadCloud className="w-4 h-4 text-cyan-500" />
            Upload ZIP
          </button>
          <button
            onClick={() => setSnippetOpen(true)}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
          >
            <Sparkles className="w-4 h-4" />
            Analyze Code Snippet
          </button>
        </div>
      </div>

      {/* Filters */}
      <div className="flex flex-col sm:flex-row gap-3">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search reviews by title, repository, or ID..."
            className="w-full pl-9 pr-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
          />
        </div>
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] text-sm focus:outline-none"
        >
          <option value="ALL">All Statuses</option>
          <option value="COMPLETED">Completed</option>
          <option value="RUNNING">Running</option>
          <option value="PENDING">Pending</option>
          <option value="FAILED">Failed</option>
        </select>
      </div>

      {reviewsQuery.isLoading ? (
        <TableSkeleton rows={6} cols={7} />
      ) : reviews.length === 0 ? (
        <EmptyState
          icon={FileCode2}
          title="No reviews yet — upload a ZIP repository or submit code to begin"
          description="Submit a Java, Python, JavaScript, or TypeScript snippet for immediate AI-assisted review."
          action={
            <button
              onClick={() => setSnippetOpen(true)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
            >
              <Sparkles className="w-4 h-4" />
              Analyze Code Snippet
            </button>
          }
        />
      ) : (
        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  <th className="px-4 py-3">Title</th>
                  <th className="px-4 py-3">Repository</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Quality Gate</th>
                  <th className="px-4 py-3">Score</th>
                  <th className="px-4 py-3">Findings</th>
                  <th className="px-4 py-3 text-right">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                {reviews.map((review) => (
                  <tr
                    key={review.id}
                    onClick={() => navigate(`/reviews/${review.id}`)}
                    className="cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors"
                  >
                    <td className="px-4 py-3 font-medium text-slate-900 dark:text-slate-100">
                      {review.title || `Review ${review.id.slice(0, 8)}`}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600 dark:text-slate-300">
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

      <AnalyzeSnippetModal
        open={snippetOpen}
        onClose={() => setSnippetOpen(false)}
        onSuccess={(review) => navigate(`/reviews/${review.id}`)}
      />
      <ZipUploadModal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        onSuccess={(review) => navigate(`/reviews/${review.id}`)}
      />
    </div>
  );
};
