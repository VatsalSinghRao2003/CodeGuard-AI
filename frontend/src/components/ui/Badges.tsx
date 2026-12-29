import React from 'react';
import type { QualityGateStatus, Role, Severity } from '../../types';
import { cn, formatGateLabel } from '../../lib/utils';
import {
  AlertOctagon,
  AlertTriangle,
  CheckCircle2,
  Info,
  ShieldAlert,
  UserCheck,
  XCircle,
} from 'lucide-react';

export const SeverityBadge: React.FC<{ severity?: Severity | string; className?: string }> = ({
  severity = 'INFO',
  className,
}) => {
  const s = severity.toUpperCase();
  const styles: Record<string, string> = {
    CRITICAL:
      'bg-red-500/10 text-red-600 dark:text-red-400 border-red-500/25',
    HIGH:
      'bg-orange-500/10 text-orange-600 dark:text-orange-400 border-orange-500/25',
    MEDIUM:
      'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25',
    LOW:
      'bg-blue-500/10 text-blue-600 dark:text-blue-400 border-blue-500/25',
    INFO:
      'bg-slate-500/10 text-slate-600 dark:text-slate-400 border-slate-500/25',
  };

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold tracking-wide border uppercase whitespace-nowrap',
        styles[s] || styles.INFO,
        className
      )}
    >
      <span
        className={cn(
          'w-1.5 h-1.5 rounded-full',
          s === 'CRITICAL' && 'bg-red-500',
          s === 'HIGH' && 'bg-orange-500',
          s === 'MEDIUM' && 'bg-amber-500',
          s === 'LOW' && 'bg-blue-500',
          s !== 'CRITICAL' && s !== 'HIGH' && s !== 'MEDIUM' && s !== 'LOW' && 'bg-slate-400'
        )}
      />
      {s}
    </span>
  );
};

export const QualityGatePill: React.FC<{
  status?: QualityGateStatus | string;
  className?: string;
}> = ({ status, className }) => {
  const s = (status || 'PENDING').toUpperCase();
  let style =
    'bg-slate-500/10 text-slate-600 dark:text-slate-300 border-slate-500/25';
  let Icon = Info;

  if (s === 'PASS' || s === 'PASSED') {
    style =
      'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25';
    Icon = CheckCircle2;
  } else if (s === 'WARN' || s === 'WARNING') {
    style =
      'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25';
    Icon = AlertTriangle;
  } else if (s === 'REQUIRE_HUMAN_APPROVAL') {
    style =
      'bg-orange-500/10 text-orange-600 dark:text-orange-400 border-orange-500/25';
    Icon = UserCheck;
  } else if (s === 'BLOCK' || s === 'BLOCKED' || s === 'FAIL' || s === 'FAILED') {
    style =
      'bg-red-500/10 text-red-600 dark:text-red-400 border-red-500/25';
    Icon = s === 'BLOCK' || s === 'BLOCKED' ? AlertOctagon : XCircle;
  } else if (s === 'RUNNING' || s === 'IN_PROGRESS') {
    style =
      'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25';
    Icon = ShieldAlert;
  }

  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-semibold tracking-wide border whitespace-nowrap',
        style,
        className
      )}
    >
      <Icon className="w-3 h-3" />
      {formatGateLabel(s)}
    </span>
  );
};

export const StatusBadge: React.FC<{ status?: string; className?: string }> = ({
  status = 'PENDING',
  className,
}) => {
  const s = status.toUpperCase();
  const styles: Record<string, string> = {
    COMPLETED:
      'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25',
    PARTIALLY_COMPLETED:
      'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25',
    EXECUTED:
      'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25',
    SUCCESS:
      'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25',
    RUNNING:
      'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25',
    ANALYZING:
      'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25',
    AI_REVIEW:
      'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25',
    IN_PROGRESS:
      'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25',
    QUEUED:
      'bg-cyan-500/10 text-cyan-600 dark:text-cyan-400 border-cyan-500/25',
    PENDING:
      'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25',
    FAILED:
      'bg-red-500/10 text-red-600 dark:text-red-400 border-red-500/25',
    ERROR:
      'bg-red-500/10 text-red-600 dark:text-red-400 border-red-500/25',
    UNAVAILABLE:
      'bg-slate-500/10 text-slate-600 dark:text-slate-400 border-slate-500/25',
    SKIPPED:
      'bg-slate-500/10 text-slate-600 dark:text-slate-400 border-slate-500/25',
  };

  return (
    <span
      className={cn(
        'inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-medium border uppercase tracking-wide whitespace-nowrap',
        styles[s] || 'bg-slate-500/10 text-slate-600 dark:text-slate-400 border-slate-500/25',
        className
      )}
    >
      {s.replace(/_/g, ' ')}
    </span>
  );
};

export const RoleBadge: React.FC<{ role?: Role }> = ({ role = 'MEMBER' }) => {
  const r = role.toUpperCase();
  const styles: Record<string, string> = {
    OWNER: 'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25',
    SUPER_ADMIN: 'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border-indigo-500/25',
    ORGANIZATION_ADMIN: 'bg-cyan-500/10 text-cyan-600 dark:text-cyan-400 border-cyan-500/25',
    ADMIN: 'bg-cyan-500/10 text-cyan-600 dark:text-cyan-400 border-cyan-500/25',
    REVIEWER: 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25',
    DEVELOPER: 'bg-slate-500/10 text-slate-600 dark:text-slate-300 border-slate-500/25',
    MEMBER: 'bg-slate-500/10 text-slate-600 dark:text-slate-300 border-slate-500/25',
    VIEWER: 'bg-slate-500/10 text-slate-500 dark:text-slate-400 border-slate-500/20',
  };

  return (
    <span
      className={cn(
        'inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-semibold border uppercase tracking-wide',
        styles[r] || styles.MEMBER
      )}
    >
      {r}
    </span>
  );
};

export const CategoryBadge: React.FC<{ category?: string }> = ({ category }) => {
  if (!category) return null;
  return (
    <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-medium bg-slate-100 dark:bg-slate-800/80 text-slate-700 dark:text-slate-300 border border-slate-200 dark:border-slate-700/80 whitespace-nowrap">
      {category.replace(/_/g, ' ')}
    </span>
  );
};
