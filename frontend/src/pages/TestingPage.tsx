import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Check, Copy, FlaskConical, ShieldCheck } from 'lucide-react';
import { reviewApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { normalizeList } from '../lib/utils';
import { toast } from '../store/toastStore';
import { KpiCard } from '../components/ui/KpiCard';
import { EmptyState } from '../components/ui/EmptyState';
import { SeverityBadge } from '../components/ui/Badges';
import { CardSkeleton, TableSkeleton } from '../components/ui/Skeleton';
import type { Review, TestGap } from '../types';

export const TestingPage: React.FC = () => {
  const { activeOrgId } = useAuthStore();
  const [selectedReviewId, setSelectedReviewId] = useState<string>('');
  const [copiedIdx, setCopiedIdx] = useState<number | null>(null);

  const reviewsQuery = useQuery({
    queryKey: ['reviews', 'for-testing', activeOrgId],
    queryFn: () =>
      reviewApi.list({
        page: 0,
        size: 20,
        ...(activeOrgId ? { organizationId: activeOrgId } : {}),
      }),
    retry: 1,
  });

  const reviews = normalizeList<Review>(reviewsQuery.data);
  const activeReviewId = selectedReviewId || reviews[0]?.id || '';

  const intelQuery = useQuery({
    queryKey: ['review', activeReviewId, 'intelligence', 'testing'],
    queryFn: () => reviewApi.intelligence(activeReviewId),
    enabled: Boolean(activeReviewId),
    retry: 1,
  });

  const testGaps: TestGap[] = intelQuery.data?.testGaps || [];
  const highPriority = testGaps.filter((g) => {
    const level = (g.riskLevel || g.severity || g.priority || '').toUpperCase();
    return level === 'HIGH' || level === 'CRITICAL';
  }).length;
  const withSkeleton = testGaps.filter((g) => Boolean(g.junitSkeleton || g.suggestedTest)).length;

  const handleCopy = (code: string, idx: number) => {
    navigator.clipboard.writeText(code);
    setCopiedIdx(idx);
    toast.success('Copied JUnit skeleton');
    setTimeout(() => setCopiedIdx(null), 1800);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            Testing Intelligence
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Identify missing unit tests and copy generated JUnit test skeletons.
          </p>
        </div>

        {reviews.length > 0 && (
          <select
            value={activeReviewId}
            onChange={(e) => setSelectedReviewId(e.target.value)}
            className="px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] text-sm max-w-xs"
          >
            {reviews.map((r) => (
              <option key={r.id} value={r.id}>
                {r.title || r.repositoryName || r.id.slice(0, 8)}
              </option>
            ))}
          </select>
        )}
      </div>

      {reviewsQuery.isLoading || intelQuery.isLoading ? (
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <KpiCard
            label="Test Gaps"
            value={testGaps.length}
            sublabel="Methods & classes lacking tests"
            icon={FlaskConical}
            accent="amber"
          />
          <KpiCard
            label="High Priority"
            value={highPriority}
            sublabel="Critical paths uncovered"
            icon={ShieldCheck}
            accent={highPriority > 0 ? 'red' : 'emerald'}
          />
          <KpiCard
            label="Generated Skeletons"
            value={withSkeleton}
            sublabel="Ready-to-copy JUnit tests"
            icon={Copy}
            accent="cyan"
          />
        </div>
      )}

      {intelQuery.isLoading ? (
        <TableSkeleton rows={4} cols={4} />
      ) : !activeReviewId ? (
        <EmptyState
          icon={FlaskConical}
          title="No reviews yet — upload a ZIP repository or submit code to begin"
          description="Once a review completes, CodeGuard AI highlights missing test coverage here."
        />
      ) : testGaps.length === 0 ? (
        <EmptyState
          icon={FlaskConical}
          title="No test gaps found for this review"
          description="Select another review above or run a new analysis to inspect test coverage recommendations."
        />
      ) : (
        <div className="space-y-4">
          {testGaps.map((gap, idx) => {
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
                        'Missing test'}
                    </h3>
                  </div>
                  {gap.filePath && (
                    <span className="font-mono text-xs text-slate-500">{gap.filePath}</span>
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
                      className="absolute top-2.5 right-2.5 inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium bg-slate-800 hover:bg-slate-700 text-slate-100"
                    >
                      {copiedIdx === idx ? (
                        <Check className="w-3.5 h-3.5 text-emerald-400" />
                      ) : (
                        <Copy className="w-3.5 h-3.5" />
                      )}
                      {copiedIdx === idx ? 'Copied' : 'Copy JUnit'}
                    </button>
                    <pre className="rounded-lg bg-[#0b1120] border border-[#1e293b] p-4 pr-28 text-xs font-mono text-slate-200 overflow-x-auto">
                      {code}
                    </pre>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
