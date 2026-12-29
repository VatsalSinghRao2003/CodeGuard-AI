import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ShieldAlert, ShieldCheck, Search } from 'lucide-react';
import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { securityApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { KpiCard } from '../components/ui/KpiCard';
import { CardSkeleton, TableSkeleton } from '../components/ui/Skeleton';
import { EmptyState } from '../components/ui/EmptyState';
import { CategoryBadge, SeverityBadge } from '../components/ui/Badges';
import { normalizeList, SEVERITY_COLORS } from '../lib/utils';
import type { ReviewFinding, Severity } from '../types';

export const SecurityPage: React.FC = () => {
  const navigate = useNavigate();
  const { activeOrgId } = useAuthStore();
  const [severity, setSeverity] = useState('ALL');
  const [search, setSearch] = useState('');

  const summaryQuery = useQuery({
    queryKey: ['security', 'summary', activeOrgId],
    queryFn: () => securityApi.summary(activeOrgId ? { organizationId: activeOrgId } : undefined),
    retry: 1,
  });

  const findingsQuery = useQuery({
    queryKey: ['security', 'findings', activeOrgId, severity, search],
    queryFn: () =>
      securityApi.findings({
        ...(activeOrgId ? { organizationId: activeOrgId } : {}),
        ...(severity !== 'ALL' ? { severity } : {}),
        ...(search.trim() ? { search: search.trim() } : {}),
      }),
    retry: 1,
  });

  const summary = summaryQuery.data;
  const allFindings = normalizeList<ReviewFinding>(findingsQuery.data);
  const findings = allFindings.filter((f) => {
    if (severity !== 'ALL' && f.severity?.toUpperCase() !== severity) return false;
    if (search.trim()) {
      const q = search.toLowerCase();
      const hay = `${f.title} ${f.description || ''} ${f.cweId || f.cwe || ''} ${f.owaspCategory || f.owasp || ''} ${f.filePath || f.path || ''}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  const criticalCount = summary?.critical ?? summary?.criticalCount ?? 0;
  const highCount = summary?.high ?? summary?.highCount ?? 0;
  const totalCount =
    summary?.total ?? summary?.totalFindings ?? summary?.openVulnerabilities ?? allFindings.length;
  const secretsCount = summary?.secrets ?? 0;

  const chartData =
    summary?.bySeverity && summary.bySeverity.length > 0
      ? summary.bySeverity
      : [
          { severity: 'CRITICAL', count: criticalCount },
          { severity: 'HIGH', count: highCount },
          {
            severity: 'MEDIUM',
            count:
              summary?.mediumCount ??
              allFindings.filter((f) => f.severity?.toUpperCase() === 'MEDIUM').length,
          },
          {
            severity: 'LOW',
            count:
              summary?.lowCount ??
              allFindings.filter((f) => f.severity?.toUpperCase() === 'LOW').length,
          },
          {
            severity: 'INFO',
            count:
              summary?.infoCount ??
              allFindings.filter((f) => f.severity?.toUpperCase() === 'INFO').length,
          },
        ];

  const hasChartData = chartData.some((d) => d.count > 0);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
          Security Center
        </h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          OWASP Top 10, CWE vulnerabilities, secrets, and security posture across your codebase.
        </p>
      </div>

      {summaryQuery.isLoading ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <KpiCard
            label="Secrets Detected"
            value={secretsCount}
            sublabel={
              summary?.securityScore !== undefined
                ? `Security score: ${Math.round(summary.securityScore)}`
                : 'Hardcoded credentials & tokens'
            }
            icon={ShieldCheck}
            accent={secretsCount > 0 ? 'red' : 'emerald'}
          />
          <KpiCard
            label="Critical"
            value={criticalCount}
            sublabel="Immediate remediation"
            icon={ShieldAlert}
            accent="red"
          />
          <KpiCard
            label="High"
            value={highCount}
            sublabel="High priority issues"
            icon={ShieldAlert}
            accent="orange"
          />
          <KpiCard
            label="Total Vulnerabilities"
            value={totalCount}
            sublabel="Across all repositories"
            icon={ShieldAlert}
            accent="amber"
          />
        </div>
      )}

      {/* Breakdown Chart */}
      <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
        <h2 className="text-sm font-semibold mb-4">Severity Breakdown</h2>
        {!hasChartData ? (
          <EmptyState
            icon={ShieldCheck}
            title="No security findings recorded"
            description="Run a repository or snippet scan to populate vulnerability analytics."
            className="border-0 bg-transparent py-8"
          />
        ) : (
          <div className="h-56">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData}>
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
                  {chartData.map((entry, idx) => (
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

      {/* Filters */}
      <div className="flex flex-col sm:flex-row gap-3">
        <div className="relative flex-1 max-w-md">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search by title, CWE, OWASP, or file..."
            className="w-full pl-9 pr-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
          />
        </div>
        <select
          value={severity}
          onChange={(e) => setSeverity(e.target.value)}
          className="px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] text-sm focus:outline-none"
        >
          <option value="ALL">All Severities</option>
          <option value="CRITICAL">Critical</option>
          <option value="HIGH">High</option>
          <option value="MEDIUM">Medium</option>
          <option value="LOW">Low</option>
          <option value="INFO">Info</option>
        </select>
      </div>

      {findingsQuery.isLoading ? (
        <TableSkeleton rows={6} cols={5} />
      ) : findings.length === 0 ? (
        <EmptyState
          icon={ShieldCheck}
          title="No security vulnerabilities found"
          description="Try adjusting your filters or run a new repository scan."
        />
      ) : (
        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  <th className="px-4 py-3">Severity</th>
                  <th className="px-4 py-3">Finding</th>
                  <th className="px-4 py-3">CWE / OWASP</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Location</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                {findings.map((f) => (
                  <tr
                    key={f.id}
                    onClick={() => f.reviewId && navigate(`/reviews/${f.reviewId}`)}
                    className={f.reviewId ? 'cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800/40' : ''}
                  >
                    <td className="px-4 py-3">
                      <SeverityBadge severity={f.severity} />
                    </td>
                    <td className="px-4 py-3 font-medium max-w-md">
                      <div className="truncate">{f.title}</div>
                      {(f.description || f.message) && (
                        <div className="text-xs text-slate-500 dark:text-slate-400 truncate mt-0.5">
                          {f.description || f.message}
                        </div>
                      )}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600 dark:text-slate-300">
                      {[f.cweId || f.cwe, f.owaspCategory || f.owasp].filter(Boolean).join(' · ') || '—'}
                    </td>
                    <td className="px-4 py-3">
                      <CategoryBadge category={f.category} />
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-500">
                      {f.filePath || f.path || '—'}
                      {f.startLine || f.lineStart || f.line
                        ? `:${f.startLine || f.lineStart || f.line}`
                        : ''}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
