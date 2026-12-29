import React, { useRef, useState } from 'react';
import { AlertCircle, UploadCloud, FileArchive, X, Loader2 } from 'lucide-react';
import { Modal } from '../ui/Modal';
import { uploadApi } from '../../lib/api';
import { useAuthStore } from '../../store/authStore';
import { toast } from '../../store/toastStore';
import { extractApiError, cn } from '../../lib/utils';
import type { Review } from '../../types';

interface ZipUploadModalProps {
  open: boolean;
  onClose: () => void;
  onSuccess?: (review: Review) => void;
  defaultRepoName?: string;
}

export const ZipUploadModal: React.FC<ZipUploadModalProps> = ({
  open,
  onClose,
  onSuccess,
  defaultRepoName = '',
}) => {
  const { activeOrgId } = useAuthStore();
  const inputRef = useRef<HTMLInputElement>(null);

  const [file, setFile] = useState<File | null>(null);
  const [repositoryName, setRepositoryName] = useState(defaultRepoName);
  const [dragging, setDragging] = useState(false);
  const [progress, setProgress] = useState(0);
  const [uploading, setUploading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const handleFile = (f?: File | null) => {
    setErrorMsg(null);
    if (!f) return;
    if (!f.name.toLowerCase().endsWith('.zip')) {
      const msg = 'Please select a .zip archive.';
      setErrorMsg(msg);
      toast.error('Invalid file type', msg);
      return;
    }
    setFile(f);
    if (!repositoryName) {
      setRepositoryName(f.name.replace(/\.zip$/i, ''));
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    if (!file) {
      toast.warning('No file selected', 'Drop or browse a ZIP repository archive.');
      return;
    }
    setUploading(true);
    setProgress(0);
    try {
      const review = await uploadApi.repositoryZip(
        file,
        {
          organizationId: activeOrgId || undefined,
          repositoryName: repositoryName.trim() || undefined,
        },
        setProgress
      );
      toast.success('Repository uploaded', 'Analysis pipeline has started.');
      setFile(null);
      setRepositoryName('');
      setProgress(0);
      setErrorMsg(null);
      onClose();
      onSuccess?.(review);
    } catch (err) {
      const status = (err as { response?: { status?: number } })?.response?.status;
      const backendMsg = extractApiError(err);
      let displayMsg = backendMsg;
      if (status === 413) {
        displayMsg = backendMsg || 'Archive exceeds the maximum allowed upload size.';
      } else if (status === 400) {
        displayMsg = backendMsg || 'Invalid ZIP archive or no supported source files found.';
      } else if (status === 500) {
        displayMsg = backendMsg || 'Server error while extracting or analyzing the repository ZIP.';
      }
      setErrorMsg(displayMsg);
      toast.error('Upload failed', displayMsg);
    } finally {
      setUploading(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={uploading ? () => {} : onClose}
      title="Upload Repository ZIP"
      description="Upload a zipped source repository to run full static analysis, security scanning, and AI code review."
      size="md"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        {errorMsg && (
          <div
            role="alert"
            className="flex items-start gap-2.5 p-3 rounded-lg bg-red-500/10 border border-red-500/25 text-xs text-red-600 dark:text-red-400"
          >
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span className="break-words">{errorMsg}</span>
          </div>
        )}
        <div>
          <label className="block text-xs font-medium text-slate-700 dark:text-slate-300 mb-1.5">
            Repository Name (optional)
          </label>
          <input
            type="text"
            value={repositoryName}
            onChange={(e) => setRepositoryName(e.target.value)}
            placeholder="e.g. billing-service"
            className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40 focus:border-indigo-500"
          />
        </div>

        <div
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            handleFile(e.dataTransfer.files?.[0]);
          }}
          onClick={() => inputRef.current?.click()}
          className={cn(
            'cursor-pointer rounded-xl border-2 border-dashed p-8 text-center transition-colors',
            dragging
              ? 'border-indigo-500 bg-indigo-500/10'
              : 'border-slate-300 dark:border-slate-700 hover:border-indigo-500/60 bg-slate-50/70 dark:bg-[#0b1120]/60'
          )}
        >
          <input
            ref={inputRef}
            type="file"
            accept=".zip,application/zip"
            className="hidden"
            onChange={(e) => handleFile(e.target.files?.[0])}
          />
          {file ? (
            <div className="flex items-center justify-center gap-3">
              <FileArchive className="w-8 h-8 text-indigo-500 shrink-0" />
              <div className="text-left min-w-0">
                <p className="text-sm font-medium truncate">{file.name}</p>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  {(file.size / 1024 / 1024).toFixed(2)} MB
                </p>
              </div>
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  setFile(null);
                }}
                className="p-1 rounded-lg hover:bg-slate-200 dark:hover:bg-slate-800 text-slate-500"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          ) : (
            <>
              <UploadCloud className="w-10 h-10 text-indigo-500 mx-auto mb-3" />
              <p className="text-sm font-medium text-slate-800 dark:text-slate-200">
                Drag and drop your repository .zip here
              </p>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
                or click to browse from your computer
              </p>
            </>
          )}
        </div>

        {uploading && (
          <div className="space-y-1.5">
            <div className="flex justify-between text-xs text-slate-500 dark:text-slate-400">
              <span>Uploading archive...</span>
              <span>{progress}%</span>
            </div>
            <div className="h-2 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
              <div
                className="h-full bg-gradient-to-r from-indigo-500 to-cyan-500 transition-all"
                style={{ width: `${progress}%` }}
              />
            </div>
          </div>
        )}

        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onClose}
            disabled={uploading}
            className="px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={uploading || !file}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50 transition-colors"
          >
            {uploading && <Loader2 className="w-4 h-4 animate-spin" />}
            Upload &amp; Analyze
          </button>
        </div>
      </form>
    </Modal>
  );
};
