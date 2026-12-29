import React, { useState } from 'react';
import { Loader2, Plus, Sparkles, Trash2 } from 'lucide-react';
import { Modal } from '../ui/Modal';
import { reviewApi } from '../../lib/api';
import { useAuthStore } from '../../store/authStore';
import { toast } from '../../store/toastStore';
import { extractApiError } from '../../lib/utils';
import type { Review } from '../../types';

interface SnippetFile {
  path: string;
  content: string;
}

interface AnalyzeSnippetModalProps {
  open: boolean;
  onClose: () => void;
  onSuccess?: (review: Review) => void;
}

const DEFAULT_EXT_BY_LANG: Record<string, string> = {
  java: 'src/main/java/Example.java',
  python: 'app/example.py',
  javascript: 'src/index.js',
  typescript: 'src/service.ts',
};

export const AnalyzeSnippetModal: React.FC<AnalyzeSnippetModalProps> = ({
  open,
  onClose,
  onSuccess,
}) => {
  const { activeOrgId } = useAuthStore();
  const [title, setTitle] = useState('');
  const [repositoryName, setRepositoryName] = useState('snippet-review');
  const [files, setFiles] = useState<SnippetFile[]>([
    { path: 'src/main/java/Example.java', content: '' },
  ]);
  const [submitting, setSubmitting] = useState(false);

  const updateFile = (idx: number, patch: Partial<SnippetFile>) => {
    setFiles((prev) => prev.map((f, i) => (i === idx ? { ...f, ...patch } : f)));
  };

  const addFile = () => {
    setFiles((prev) => [...prev, { path: `src/file-${prev.length + 1}.ts`, content: '' }]);
  };

  const removeFile = (idx: number) => {
    if (files.length <= 1) return;
    setFiles((prev) => prev.filter((_, i) => i !== idx));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const validFiles = files.filter((f) => f.path.trim() && f.content.trim());
    if (validFiles.length === 0) {
      toast.warning('Code required', 'Paste code into at least one file before analyzing.');
      return;
    }

    setSubmitting(true);
    try {
      const review = await reviewApi.create({
        organizationId: activeOrgId || undefined,
        repositoryName: repositoryName.trim() || 'snippet-review',
        title: title.trim() || `Snippet Review (${validFiles[0].path})`,
        files: validFiles,
      });
      toast.success('Review started', 'Your code snippet is being analyzed.');
      setTitle('');
      setFiles([{ path: 'src/main/java/Example.java', content: '' }]);
      onClose();
      onSuccess?.(review);
    } catch (err) {
      toast.error('Failed to analyze snippet', extractApiError(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={submitting ? () => {} : onClose}
      title="Analyze Code Snippet"
      description="Paste Java, Python, JavaScript, or TypeScript source code to trigger a real security, quality, and architecture review."
      size="xl"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5">
              Review Title
            </label>
            <input
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g. Auth controller security check"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40 focus:border-indigo-500"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5">
              Repository Name
            </label>
            <input
              type="text"
              value={repositoryName}
              onChange={(e) => setRepositoryName(e.target.value)}
              placeholder="e.g. user-service"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40 focus:border-indigo-500"
            />
          </div>
        </div>

        <div className="space-y-4">
          {files.map((file, idx) => (
            <div
              key={idx}
              className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-slate-50/70 dark:bg-[#0b1120] overflow-hidden"
            >
              <div className="flex flex-wrap items-center gap-2 px-3 py-2 border-b border-slate-200 dark:border-[#1e293b] bg-slate-100/70 dark:bg-[#0f172a]">
                <input
                  type="text"
                  value={file.path}
                  onChange={(e) => updateFile(idx, { path: e.target.value })}
                  placeholder="path/to/File.java"
                  className="flex-1 min-w-[180px] px-2.5 py-1 rounded-md border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0b1120] font-mono text-xs focus:outline-none focus:ring-1 focus:ring-indigo-500"
                />
                <div className="flex items-center gap-1">
                  {Object.keys(DEFAULT_EXT_BY_LANG).map((lang) => (
                    <button
                      key={lang}
                      type="button"
                      onClick={() => updateFile(idx, { path: DEFAULT_EXT_BY_LANG[lang] })}
                      className="px-2 py-1 rounded text-[11px] font-medium text-slate-600 dark:text-slate-400 hover:bg-slate-200 dark:hover:bg-slate-800 capitalize"
                    >
                      {lang}
                    </button>
                  ))}
                </div>
                {files.length > 1 && (
                  <button
                    type="button"
                    onClick={() => removeFile(idx)}
                    className="p-1 rounded text-slate-400 hover:text-red-500 hover:bg-red-500/10"
                    aria-label="Remove file"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>
              <textarea
                value={file.content}
                onChange={(e) => updateFile(idx, { content: e.target.value })}
                rows={10}
                spellCheck={false}
                placeholder="Paste your source code here..."
                className="w-full p-3.5 font-mono text-xs leading-relaxed bg-transparent text-slate-900 dark:text-slate-100 focus:outline-none resize-y"
              />
            </div>
          ))}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 pt-2">
          <button
            type="button"
            onClick={addFile}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-200 dark:border-[#1e293b] hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <Plus className="w-3.5 h-3.5" />
            Add another file
          </button>

          <div className="flex gap-2">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50 transition-colors"
            >
              {submitting ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <Sparkles className="w-4 h-4" />
              )}
              Run Code Review
            </button>
          </div>
        </div>
      </form>
    </Modal>
  );
};
