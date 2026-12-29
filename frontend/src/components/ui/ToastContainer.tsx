import React from 'react';
import { AlertCircle, CheckCircle2, Info, X, AlertTriangle } from 'lucide-react';
import { useToastStore } from '../../store/toastStore';
import { cn } from '../../lib/utils';

export const ToastContainer: React.FC = () => {
  const { toasts, dismiss } = useToastStore();

  if (toasts.length === 0) return null;

  return (
    <div className="fixed bottom-4 right-4 z-[60] flex flex-col gap-2 max-w-sm w-full pointer-events-none">
      {toasts.map((t) => {
        const Icon =
          t.type === 'success'
            ? CheckCircle2
            : t.type === 'error'
              ? AlertCircle
              : t.type === 'warning'
                ? AlertTriangle
                : Info;
        const color =
          t.type === 'success'
            ? 'border-emerald-500/30 bg-white dark:bg-[#0f172a] text-emerald-600 dark:text-emerald-400'
            : t.type === 'error'
              ? 'border-red-500/30 bg-white dark:bg-[#0f172a] text-red-600 dark:text-red-400'
              : t.type === 'warning'
                ? 'border-amber-500/30 bg-white dark:bg-[#0f172a] text-amber-600 dark:text-amber-400'
                : 'border-indigo-500/30 bg-white dark:bg-[#0f172a] text-indigo-600 dark:text-indigo-400';

        return (
          <div
            key={t.id}
            className={cn(
              'pointer-events-auto flex items-start gap-3 rounded-xl border p-3.5 shadow-lg',
              color
            )}
          >
            <Icon className="w-4 h-4 mt-0.5 shrink-0" />
            <div className="flex-1 min-w-0">
              <p className="text-sm font-medium text-slate-900 dark:text-slate-100">
                {t.title}
              </p>
              {t.description && (
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 break-words">
                  {t.description}
                </p>
              )}
            </div>
            <button
              onClick={() => dismiss(t.id)}
              className="text-slate-400 hover:text-slate-700 dark:hover:text-slate-200"
              aria-label="Dismiss notification"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          </div>
        );
      })}
    </div>
  );
};
