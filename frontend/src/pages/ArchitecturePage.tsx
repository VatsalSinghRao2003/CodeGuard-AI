import React from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, Layers, Network } from 'lucide-react';
import { analyticsApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { KpiCard } from '../components/ui/KpiCard';
import { CardSkeleton, TableSkeleton } from '../components/ui/Skeleton';
import { EmptyState } from '../components/ui/EmptyState';
import { SeverityBadge } from '../components/ui/Badges';

export const ArchitecturePage: React.FC = () => {
  const { activeOrgId } = useAuthStore();

  const archQuery = useQuery({
    queryKey: ['analytics', 'architecture', activeOrgId],
    queryFn: () =>
      analyticsApi.architecture(activeOrgId ? { organizationId: activeOrgId } : undefined),
    retry: 1,
  });

  const data = archQuery.data;
  const dependencies = data?.dependencies || [];
  const circular = data?.circularDependencies || [];
  const circularEdges = dependencies.filter((d) => d.circular);
  const violations = data?.layerViolations || [];
  const violationEdges = dependencies.filter((d) => d.violation);
  const moduleNames = new Set<string>();
  dependencies.forEach((d) => {
    const s = d.sourceModule || d.from || d.source;
    const t = d.targetModule || d.to || d.target;
    if (s) moduleNames.add(s);
    if (t) moduleNames.add(t);
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
          Architecture Intelligence
        </h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          Module dependencies, circular import detection, and architectural layer violations.
        </p>
      </div>

      {archQuery.isLoading ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
          <CardSkeleton />
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <KpiCard
            label="Modules"
            value={data?.totalModules ?? data?.modules?.length ?? moduleNames.size}
            icon={Layers}
            accent="indigo"
          />
          <KpiCard
            label="Dependencies"
            value={data?.totalDependencies ?? dependencies.length}
            icon={Network}
            accent="cyan"
          />
          <KpiCard
            label="Circular Deps"
            value={data?.circularCount ?? (circular.length || circularEdges.length)}
            icon={AlertTriangle}
            accent={circular.length > 0 || circularEdges.length > 0 ? 'red' : 'emerald'}
          />
          <KpiCard
            label="Layer Violations"
            value={data?.violationCount ?? (violations.length || violationEdges.length)}
            icon={AlertTriangle}
            accent={violations.length > 0 || violationEdges.length > 0 ? 'amber' : 'emerald'}
          />
        </div>
      )}

      {/* Circular dependency alerts */}
      {(circular.length > 0 || circularEdges.length > 0) && (
        <div className="rounded-xl border border-red-500/30 bg-red-500/5 p-5 space-y-3">
          <h2 className="text-sm font-semibold text-red-600 dark:text-red-400 flex items-center gap-2">
            <AlertTriangle className="w-4 h-4" />
            Circular Dependency Alerts
          </h2>
          <div className="space-y-2">
            {circular.map((c, idx) => (
              <div
                key={`c-${idx}`}
                className="rounded-lg border border-red-500/20 bg-white dark:bg-[#0f172a] p-3 flex flex-wrap items-center justify-between gap-2"
              >
                <span className="font-mono text-xs text-slate-800 dark:text-slate-200">
                  {(c.cycle || c.path || c.modules || []).join(' → ') || c.description}
                </span>
                <SeverityBadge severity={c.severity || 'HIGH'} />
              </div>
            ))}
            {circularEdges.map((d, idx) => (
              <div
                key={`e-${idx}`}
                className="rounded-lg border border-red-500/20 bg-white dark:bg-[#0f172a] p-3 flex flex-wrap items-center justify-between gap-2"
              >
                <span className="font-mono text-xs text-slate-800 dark:text-slate-200">
                  {d.sourceModule || d.from || d.source} ↔ {d.targetModule || d.to || d.target}
                </span>
                <SeverityBadge severity="HIGH" />
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Layer Violations */}
      <div className="space-y-3">
        <h2 className="text-sm font-semibold">Layer Violations</h2>
        {archQuery.isLoading ? (
          <TableSkeleton rows={4} cols={4} />
        ) : violations.length === 0 && violationEdges.length === 0 ? (
          <EmptyState
            icon={Layers}
            title="No layer violations detected"
            description="Your repository boundaries and architectural layering look clean."
          />
        ) : (
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-4 py-3">Severity</th>
                    <th className="px-4 py-3">From</th>
                    <th className="px-4 py-3">To</th>
                    <th className="px-4 py-3">Rule / Reason</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                  {violations.map((v, i) => (
                    <tr key={`v-${i}`}>
                      <td className="px-4 py-3">
                        <SeverityBadge severity={v.severity || 'MEDIUM'} />
                      </td>
                      <td className="px-4 py-3 font-mono text-xs">{v.from || v.source}</td>
                      <td className="px-4 py-3 font-mono text-xs">{v.to || v.target}</td>
                      <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-300">
                        {v.reason || v.description || v.rule || '—'}
                      </td>
                    </tr>
                  ))}
                  {violationEdges.map((d, i) => (
                    <tr key={`ve-${i}`}>
                      <td className="px-4 py-3">
                        <SeverityBadge severity="MEDIUM" />
                      </td>
                      <td className="px-4 py-3 font-mono text-xs">
                        {d.sourceModule || d.from || d.source}
                      </td>
                      <td className="px-4 py-3 font-mono text-xs">
                        {d.targetModule || d.to || d.target}
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-300">
                        {d.violationNote || 'Layer boundary violation'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </div>

      {/* Module Dependency List */}
      <div className="space-y-3">
        <h2 className="text-sm font-semibold">Module Dependencies</h2>
        {dependencies.length === 0 ? (
          <EmptyState
            icon={Network}
            title="No dependency graph data yet"
            description="Upload or scan a repository to compute its module dependency graph."
          />
        ) : (
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                    <th className="px-4 py-3">Source Module</th>
                    <th className="px-4 py-3">Target Module</th>
                    <th className="px-4 py-3">Relationship</th>
                    <th className="px-4 py-3">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                  {dependencies.map((d, i) => (
                    <tr key={d.id || i}>
                      <td className="px-4 py-2.5 font-mono text-xs">
                        {d.sourceModule || d.from || d.source}
                      </td>
                      <td className="px-4 py-2.5 font-mono text-xs">
                        {d.targetModule || d.to || d.target}
                      </td>
                      <td className="px-4 py-2.5 text-xs text-slate-500">
                        {d.dependencyType || d.type || 'depends_on'}
                      </td>
                      <td className="px-4 py-2.5">
                        {d.circular ? (
                          <SeverityBadge severity="HIGH" />
                        ) : d.violation ? (
                          <SeverityBadge severity="MEDIUM" />
                        ) : (
                          <span className="text-xs font-medium text-emerald-500">Clean</span>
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
    </div>
  );
};
