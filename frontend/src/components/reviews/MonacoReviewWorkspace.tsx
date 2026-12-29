import React, { useEffect, useMemo, useRef, useState } from 'react';
import Editor, { type OnMount } from '@monaco-editor/react';
import type * as Monaco from 'monaco-editor';
import {
  Check,
  FileCode2,
  Flag,
  FolderOpen,
  Search,
  Sparkles,
  ThumbsDown,
  XCircle,
} from 'lucide-react';
import type { FeedbackAction, ReviewFile, ReviewFinding, Severity } from '../../types';
import { cn, detectLanguage, SEVERITY_ORDER } from '../../lib/utils';
import { CategoryBadge, SeverityBadge } from '../ui/Badges';
import { useThemeStore } from '../../store/themeStore';
import { EmptyState } from '../ui/EmptyState';

interface MonacoReviewWorkspaceProps {
  files: ReviewFile[];
  findings: ReviewFinding[];
  onFeedback: (findingId: string, action: FeedbackAction, comment?: string) => Promise<void>;
  submittingFeedback?: boolean;
}

export const MonacoReviewWorkspace: React.FC<MonacoReviewWorkspaceProps> = ({
  files,
  findings,
  onFeedback,
  submittingFeedback,
}) => {
  const { theme } = useThemeStore();
  const editorRef = useRef<Monaco.editor.IStandaloneCodeEditor | null>(null);
  const decorationsRef = useRef<string[]>([]);

  const getFilePath = (file?: ReviewFile | null) => file?.filePath || file?.path || '';
  const getFindingPath = (f: ReviewFinding) => f.filePath || f.path || '';
  const getFindingLine = (f: ReviewFinding) => f.startLine || f.lineStart || f.line;
  const getFindingEndLine = (f: ReviewFinding) => f.endLine || f.lineEnd;

  const [selectedPath, setSelectedPath] = useState<string>(getFilePath(files[0]));
  const [selectedFindingId, setSelectedFindingId] = useState<string | null>(null);
  const [severityFilter, setSeverityFilter] = useState<string>('ALL');
  const [search, setSearch] = useState('');
  const [comment, setComment] = useState('');

  useEffect(() => {
    if (!selectedPath && files.length > 0) {
      setSelectedPath(getFilePath(files[0]));
    }
  }, [files, selectedPath]);

  const findingsByFile = useMemo(() => {
    const map = new Map<string, number>();
    findings.forEach((f) => {
      const p = getFindingPath(f);
      if (p) map.set(p, (map.get(p) || 0) + 1);
    });
    return map;
  }, [findings]);

  const activeFile = useMemo(
    () => files.find((f) => getFilePath(f) === selectedPath) || files[0],
    [files, selectedPath]
  );

  const filteredFindings = useMemo(() => {
    return findings
      .filter((f) => {
        if (severityFilter !== 'ALL' && f.severity?.toUpperCase() !== severityFilter) {
          return false;
        }
        if (search.trim()) {
          const q = search.toLowerCase();
          const hay = `${f.title} ${f.description || ''} ${f.message || ''} ${getFindingPath(f)} ${f.ruleId || ''} ${f.cweId || f.cwe || ''} ${f.owaspCategory || f.owasp || ''}`.toLowerCase();
          if (!hay.includes(q)) return false;
        }
        return true;
      })
      .sort(
        (a, b) =>
          (SEVERITY_ORDER[a.severity as Severity] ?? 9) -
          (SEVERITY_ORDER[b.severity as Severity] ?? 9)
      );
  }, [findings, severityFilter, search]);

  const activeFileFindings = useMemo(() => {
    if (!activeFile) return [];
    const afp = getFilePath(activeFile);
    return findings.filter((f) => {
      const p = getFindingPath(f);
      return p === afp || p.endsWith(afp) || afp.endsWith(p);
    });
  }, [activeFile, findings]);

  const selectedFinding = useMemo(
    () => findings.find((f) => f.id === selectedFindingId) || filteredFindings[0] || null,
    [findings, selectedFindingId, filteredFindings]
  );

  const applyDecorations = (editor: Monaco.editor.IStandaloneCodeEditor | null) => {
    if (!editor) return;
    const decs: Monaco.editor.IModelDeltaDecoration[] = activeFileFindings
      .filter((f) => Boolean(getFindingLine(f)))
      .map((f) => {
        const start = Math.max(1, getFindingLine(f) || 1);
        const end = Math.max(start, getFindingEndLine(f) || start);
        const sev = (f.severity || 'INFO').toLowerCase();
        return {
          range: {
            startLineNumber: start,
            startColumn: 1,
            endLineNumber: end,
            endColumn: 1,
          },
          options: {
            isWholeLine: true,
            className: `monaco-line-${sev}`,
            glyphMarginClassName: `monaco-glyph-${sev}`,
            hoverMessage: {
              value: `**${f.severity}: ${f.title}**\n\n${f.description || f.message || ''}`,
            },
          },
        };
      });
    decorationsRef.current = editor.deltaDecorations(decorationsRef.current, decs);
  };

  useEffect(() => {
    applyDecorations(editorRef.current);
  });

  const handleMount: OnMount = (editor) => {
    editorRef.current = editor;
    applyDecorations(editor);
  };

  const jumpToFinding = (f: ReviewFinding) => {
    setSelectedFindingId(f.id);
    const fPath = getFindingPath(f);
    if (fPath) {
      const matched = files.find((file) => {
        const fp = getFilePath(file);
        return fp === fPath || fp.endsWith(fPath) || fPath.endsWith(fp);
      });
      const mp = getFilePath(matched);
      if (matched && mp !== selectedPath) {
        setSelectedPath(mp);
      }
    }
    const line = getFindingLine(f);
    if (line && editorRef.current) {
      setTimeout(() => {
        editorRef.current?.revealLineInCenter(line);
        editorRef.current?.setPosition({ lineNumber: line, column: 1 });
      }, 60);
    }
  };

  const handleAction = async (action: FeedbackAction) => {
    if (!selectedFinding) return;
    await onFeedback(selectedFinding.id, action, comment.trim() || undefined);
    setComment('');
  };

  if (files.length === 0) {
    return (
      <EmptyState
        icon={FileCode2}
        title="No source snapshots available"
        description="This review did not include readable source files for the interactive editor. You can still inspect findings in the Overview tab."
      />
    );
  }

  return (
    <div className="grid grid-cols-1 xl:grid-cols-12 gap-4 min-h-[640px]">
      {/* File Explorer */}
      <div className="xl:col-span-2 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] flex flex-col overflow-hidden max-h-[680px]">
        <div className="px-3.5 py-2.5 border-b border-slate-200 dark:border-[#1e293b] flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
          <FolderOpen className="w-3.5 h-3.5" />
          Files ({files.length})
        </div>
        <div className="flex-1 overflow-y-auto p-1.5 space-y-0.5">
          {files.map((file) => {
            const fp = getFilePath(file);
            const count = file.findingsCount ?? findingsByFile.get(fp) ?? 0;
            const active = getFilePath(activeFile) === fp;
            return (
              <button
                key={fp}
                onClick={() => setSelectedPath(fp)}
                className={cn(
                  'w-full flex items-center justify-between gap-2 px-2.5 py-1.5 rounded-lg text-left text-xs font-mono transition-colors',
                  active
                    ? 'bg-indigo-500/15 text-indigo-600 dark:text-indigo-300 font-medium'
                    : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800/70'
                )}
                title={fp}
              >
                <span className="truncate">{fp.split('/').pop()}</span>
                {count > 0 && (
                  <span className="px-1.5 py-0.5 rounded-full text-[10px] font-sans font-semibold bg-red-500/15 text-red-600 dark:text-red-400 shrink-0">
                    {count}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </div>

      {/* Monaco Code Editor */}
      <div className="xl:col-span-6 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] flex flex-col overflow-hidden min-h-[500px] max-h-[680px]">
        <div className="px-4 py-2.5 border-b border-slate-200 dark:border-[#1e293b] flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <FileCode2 className="w-4 h-4 text-cyan-500 shrink-0" />
            <span className="font-mono text-xs truncate">{getFilePath(activeFile)}</span>
          </div>
          <span className="text-[11px] text-slate-500 dark:text-slate-400 shrink-0">
            {activeFileFindings.length} finding{activeFileFindings.length === 1 ? '' : 's'} in file
          </span>
        </div>
        <div className="flex-1 min-h-[450px]">
          <Editor
            height="100%"
            language={activeFile?.language || detectLanguage(getFilePath(activeFile))}
            value={activeFile?.content || ''}
            theme={theme === 'dark' ? 'vs-dark' : 'light'}
            onMount={handleMount}
            options={{
              readOnly: true,
              minimap: { enabled: false },
              fontSize: 13,
              fontFamily: "'JetBrains Mono', ui-monospace, monospace",
              glyphMargin: true,
              scrollBeyondLastLine: false,
              lineNumbersMinChars: 3,
              automaticLayout: true,
              renderLineHighlight: 'all',
            }}
          />
        </div>
      </div>

      {/* Findings Inspector & Feedback */}
      <div className="xl:col-span-4 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] flex flex-col overflow-hidden max-h-[680px]">
        <div className="p-3 border-b border-slate-200 dark:border-[#1e293b] space-y-2">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Findings ({filteredFindings.length})
            </span>
            <select
              value={severityFilter}
              onChange={(e) => setSeverityFilter(e.target.value)}
              className="text-xs rounded-md border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] px-2 py-1 focus:outline-none"
            >
              <option value="ALL">All severities</option>
              <option value="CRITICAL">Critical</option>
              <option value="HIGH">High</option>
              <option value="MEDIUM">Medium</option>
              <option value="LOW">Low</option>
              <option value="INFO">Info</option>
            </select>
          </div>
          <div className="relative">
            <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search findings, rules, CWE..."
              className="w-full pl-8 pr-3 py-1.5 text-xs rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] focus:outline-none focus:ring-1 focus:ring-indigo-500"
            />
          </div>
        </div>

        {/* List */}
        <div className="flex-1 overflow-y-auto divide-y divide-slate-100 dark:divide-[#1e293b]">
          {filteredFindings.length === 0 ? (
            <div className="p-6 text-center text-xs text-slate-500 dark:text-slate-400">
              No findings match the current filter.
            </div>
          ) : (
            filteredFindings.map((f) => {
              const isSelected = selectedFinding?.id === f.id;
              return (
                <button
                  key={f.id}
                  onClick={() => jumpToFinding(f)}
                  className={cn(
                    'w-full text-left p-3 transition-colors hover:bg-slate-50 dark:hover:bg-slate-800/40',
                    isSelected && 'bg-indigo-500/10'
                  )}
                >
                  <div className="flex items-center justify-between gap-2 mb-1">
                    <SeverityBadge severity={f.severity} />
                    <span className="text-[11px] font-mono text-slate-400">
                      {getFindingPath(f).split('/').pop()}
                      {getFindingLine(f) ? `:${getFindingLine(f)}` : ''}
                    </span>
                  </div>
                  <p className="text-xs font-medium text-slate-900 dark:text-slate-100 line-clamp-2">
                    {f.title}
                  </p>
                  {f.feedbackAction && (
                    <span className="inline-block mt-1.5 text-[10px] font-semibold uppercase tracking-wide px-1.5 py-0.5 rounded bg-emerald-500/10 text-emerald-500">
                      {f.feedbackAction.replace(/_/g, ' ')}
                    </span>
                  )}
                </button>
              );
            })
          )}
        </div>

        {/* Selected finding details & feedback */}
        {selectedFinding && (
          <div className="border-t border-slate-200 dark:border-[#1e293b] p-3.5 bg-slate-50/70 dark:bg-[#0b1120]/80 space-y-2.5 max-h-[300px] overflow-y-auto">
            <div className="flex flex-wrap items-center gap-1.5">
              <SeverityBadge severity={selectedFinding.severity} />
              <CategoryBadge category={selectedFinding.category} />
              {(selectedFinding.cweId || selectedFinding.cwe) && (
                <span className="text-[11px] font-mono px-1.5 py-0.5 rounded bg-slate-200/70 dark:bg-slate-800 text-slate-600 dark:text-slate-300">
                  {selectedFinding.cweId || selectedFinding.cwe}
                </span>
              )}
              {(selectedFinding.toolSource || selectedFinding.tool) && (
                <span className="text-[11px] text-slate-400">
                  {selectedFinding.toolSource || selectedFinding.tool}
                </span>
              )}
            </div>
            <h4 className="text-xs font-semibold text-slate-900 dark:text-slate-100">
              {selectedFinding.title}
            </h4>
            {(selectedFinding.description || selectedFinding.message) && (
              <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
                {selectedFinding.description || selectedFinding.message}
              </p>
            )}
            {(selectedFinding.evidence || selectedFinding.codeSnippet || selectedFinding.snippet) && (
              <div>
                <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400 mb-1">
                  Evidence
                </p>
                <pre className="text-[11px] font-mono p-2 rounded-lg bg-slate-900 text-slate-200 overflow-x-auto">
                  {selectedFinding.evidence || selectedFinding.codeSnippet || selectedFinding.snippet}
                </pre>
              </div>
            )}
            {(selectedFinding.suggestedFix || selectedFinding.remediation) && (
              <div className="rounded-lg border border-emerald-500/20 bg-emerald-500/5 p-2.5">
                <div className="flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-wider text-emerald-500 mb-1">
                  <Sparkles className="w-3 h-3" />
                  Suggested Fix
                </div>
                <p className="text-[11px] text-slate-700 dark:text-slate-300 whitespace-pre-wrap">
                  {selectedFinding.suggestedFix || selectedFinding.remediation}
                </p>
              </div>
            )}

            <input
              type="text"
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              placeholder="Optional feedback comment..."
              className="w-full px-2.5 py-1.5 text-xs rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] focus:outline-none focus:ring-1 focus:ring-indigo-500"
            />
            <div className="grid grid-cols-3 gap-1.5">
              <button
                type="button"
                disabled={submittingFeedback}
                onClick={() => handleAction('ACCEPTED')}
                className="inline-flex items-center justify-center gap-1 px-2 py-1.5 rounded-lg text-[11px] font-medium bg-emerald-600/15 text-emerald-600 dark:text-emerald-400 hover:bg-emerald-600/25 border border-emerald-500/20"
              >
                <Check className="w-3 h-3" />
                Accept
              </button>
              <button
                type="button"
                disabled={submittingFeedback}
                onClick={() => handleAction('DISMISSED')}
                className="inline-flex items-center justify-center gap-1 px-2 py-1.5 rounded-lg text-[11px] font-medium bg-slate-500/15 text-slate-600 dark:text-slate-300 hover:bg-slate-500/25 border border-slate-500/20"
              >
                <XCircle className="w-3 h-3" />
                Dismiss
              </button>
              <button
                type="button"
                disabled={submittingFeedback}
                onClick={() => handleAction('FALSE_POSITIVE')}
                className="inline-flex items-center justify-center gap-1 px-2 py-1.5 rounded-lg text-[11px] font-medium bg-amber-500/15 text-amber-600 dark:text-amber-400 hover:bg-amber-500/25 border border-amber-500/20"
              >
                <ThumbsDown className="w-3 h-3" />
                False Pos
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
