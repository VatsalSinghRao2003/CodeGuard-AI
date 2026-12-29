import React from 'react';
import { useQuery } from '@tanstack/react-query';
import { TrendingDown } from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { analyticsApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { normalizeList } from '../lib/utils';
import { EmptyState } from '../components/ui/EmptyState';
import { TableSkeleton } from '../components/ui/Skeleton';
import { SeverityBadge } from '../components/ui/Badges';
import type { TechnicalDebtItem } from '../types';

export const DebtPage: React.FC = () => {
  const { activeOrgId } = useAuthStore();

  const debtQuery = useQuery({
    queryKey: ['analytics', 'technical-debt', activeOrgId],
    queryFn: () =>
      analyticsApi.technicalDebt(activeOrgId ? { organizationId: activeOrgId } : undefined),
    retry: 1,
  });

  const payload = debtQuery.data;
  const items = normalizeList<TechnicalDebtItem>(payload);
  const chartData = items.slice(0, 12).map((item) => ({
    name:
      (item.moduleName || item.module || item.filePath || item.name || 'Module')
        .split('/')
        .pop() || 'Module',
    complexity: item.complexityScore ?? item.cyclomaticComplexity ?? item.complexity ?? 0,
    maintainability: Math.round(item.maintainabilityIdx ?? item.maintainabilityIndex ?? 0),
  }));

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
          Technical Debt
        </h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          Track cyclomatic complexity, maintainability index, and estimated remediation effort by module.
        </p>
      </div>

      {/* Complexity Chart */}
      <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5">
        <h2 className="text-sm font-semibold mb-4">Module Complexity vs Maintainability</h2>
        {chartData.length === 0 ? (
          <EmptyState
            icon={TrendingDown}
            title="No technical debt metrics yet"
            description="Scan a repository to measure module complexity and maintainability."
            className="border-0 bg-transparent py-8"
          />
        ) : (
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={chartData}>
                <CartesianGrid strokeDasharray="3 3" stroke="#334155" opacity={0.25} />
                <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#94a3b8' }} />
                <YAxis tick={{ fontSize: 11, fill: '#94a3b8' }} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: '#0f172a',
                    borderColor: '#1e293b',
                    borderRadius: '8px',
                    fontSize: '12px',
                    color: '#f8fafc',
                  }}
                />
                <Bar dataKey="complexity" name="Complexity" fill="#f97316" radius={[4, 4, 0, 0]} />
                <Bar
                  dataKey="maintainability"
                  name="Maintainability"
                  fill="#06b6d4"
                  radius={[4, 4, 0, 0]}
                />
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
      </div>

      {/* Table */}
      {debtQuery.isLoading ? (
        <TableSkeleton rows={5} cols={6} />
      ) : items.length === 0 ? (
        <EmptyState
          icon={TrendingDown}
          title="No module debt data available"
          description="Technical debt reports are generated automatically during code analysis."
        />
      ) : (
        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  <th className="px-4 py-3">Module / File</th>
                  <th className="px-4 py-3">Complexity</th>
                  <th className="px-4 py-3">Maintainability</th>
                  <th className="px-4 py-3">Code Smells</th>
                  <th className="px-4 py-3">Est. Debt</th>
                  <th className="px-4 py-3">Priority</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                {items.map((item, i) => {
                  const complexity =
                    item.complexityScore ?? item.cyclomaticComplexity ?? item.complexity;
                  const maintainability = item.maintainabilityIdx ?? item.maintainabilityIndex;
                  const derivedPriority =
                    item.priority ||
                    (complexity !== undefined && complexity >= 20
                      ? 'HIGH'
                      : complexity !== undefined && complexity >= 10
                        ? 'MEDIUM'
                        : 'LOW');
                  return (
                    <tr key={item.id || i}>
                      <td className="px-4 py-3 font-mono text-xs">
                        {item.moduleName || item.module || item.filePath || item.name || '—'}
                      </td>
                      <td className="px-4 py-3 tabular-nums">{complexity ?? '—'}</td>
                      <td className="px-4 py-3 tabular-nums">
                        {maintainability !== undefined ? `${Math.round(maintainability)}` : '—'}
                      </td>
                      <td className="px-4 py-3 tabular-nums">
                        {item.issueCount ?? item.codeSmells ?? 0}
                      </td>
                      <td className="px-4 py-3 tabular-nums text-xs text-slate-500">
                        {item.estimatedHours !== undefined
                          ? `${item.estimatedHours}h`
                          : item.debtMinutes !== undefined
                            ? `${item.debtMinutes}m`
                            : '—'}
                      </td>
                      <td className="px-4 py-3">
                        <SeverityBadge severity={derivedPriority} />
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
