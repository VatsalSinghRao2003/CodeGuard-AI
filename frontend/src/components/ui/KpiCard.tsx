import React from 'react';
import type { LucideIcon } from 'lucide-react';
import { cn } from '../../lib/utils';

interface KpiCardProps {
  label: string;
  value: string | number;
  sublabel?: string;
  icon: LucideIcon;
  accent?: 'indigo' | 'cyan' | 'emerald' | 'amber' | 'red' | 'orange';
}

const ACCENTS = {
  indigo: 'text-indigo-500 bg-indigo-500/10 border-indigo-500/20',
  cyan: 'text-cyan-500 bg-cyan-500/10 border-cyan-500/20',
  emerald: 'text-emerald-500 bg-emerald-500/10 border-emerald-500/20',
  amber: 'text-amber-500 bg-amber-500/10 border-amber-500/20',
  orange: 'text-orange-500 bg-orange-500/10 border-orange-500/20',
  red: 'text-red-500 bg-red-500/10 border-red-500/20',
};

export const KpiCard: React.FC<KpiCardProps> = ({
  label,
  value,
  sublabel,
  icon: Icon,
  accent = 'indigo',
}) => {
  return (
    <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 hover:border-slate-300 dark:hover:border-slate-700 transition-colors">
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="text-xs font-medium text-slate-500 dark:text-slate-400 uppercase tracking-wider">
            {label}
          </p>
          <p className="text-2xl font-bold text-slate-900 dark:text-slate-100 mt-1.5 tabular-nums">
            {value}
          </p>
          {sublabel && (
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
              {sublabel}
            </p>
          )}
        </div>
        <div
          className={cn(
            'w-10 h-10 rounded-lg border flex items-center justify-center shrink-0',
            ACCENTS[accent]
          )}
        >
          <Icon className="w-5 h-5" />
        </div>
      </div>
    </div>
  );
};
