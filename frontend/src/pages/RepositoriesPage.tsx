import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ExternalLink,
  GitBranch,
  Github,
  Loader2,
  Play,
  Plus,
  Search,
  Trash2,
  UploadCloud,
} from 'lucide-react';
import { githubApi, repoApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { toast } from '../store/toastStore';
import { extractApiError, formatRelativeTime, normalizeList } from '../lib/utils';
import { EmptyState } from '../components/ui/EmptyState';
import { TableSkeleton } from '../components/ui/Skeleton';
import { QualityGatePill } from '../components/ui/Badges';
import { Modal } from '../components/ui/Modal';
import { ZipUploadModal } from '../components/reviews/ZipUploadModal';
import type { Repository } from '../types';

export const RepositoriesPage: React.FC = () => {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { activeOrgId } = useAuthStore();

  const [search, setSearch] = useState('');
  const [createOpen, setCreateOpen] = useState(false);
  const [uploadOpen, setUploadOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const [newUrl, setNewUrl] = useState('');
  const [newBranch, setNewBranch] = useState('main');
  const [newLang, setNewLang] = useState('java');

  const reposQuery = useQuery({
    queryKey: ['repositories', activeOrgId],
    queryFn: () => repoApi.list(activeOrgId ? { organizationId: activeOrgId } : undefined),
    retry: 1,
  });

  const ghStatusQuery = useQuery({
    queryKey: ['integrations', 'github', 'status', activeOrgId],
    queryFn: () => githubApi.status(activeOrgId || undefined),
    retry: 1,
  });

  const createMutation = useMutation({
    mutationFn: () =>
      repoApi.create({
        organizationId: activeOrgId || undefined,
        name: newName.trim(),
        cloneUrl: newUrl.trim() || undefined,
        defaultBranch: newBranch.trim() || 'main',
        primaryLanguage: newLang,
      }),
    onSuccess: () => {
      toast.success('Repository created');
      queryClient.invalidateQueries({ queryKey: ['repositories'] });
      setCreateOpen(false);
      setNewName('');
      setNewUrl('');
    },
    onError: (err) => toast.error('Create failed', extractApiError(err)),
  });

  const scanMutation = useMutation({
    mutationFn: (id: string) => repoApi.scan(id),
    onSuccess: (review) => {
      toast.success('Scan triggered', 'Review pipeline has started.');
      queryClient.invalidateQueries({ queryKey: ['reviews'] });
      if (review?.id) navigate(`/reviews/${review.id}`);
    },
    onError: (err) => toast.error('Scan failed', extractApiError(err)),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => repoApi.remove(id),
    onSuccess: () => {
      toast.success('Repository deleted');
      queryClient.invalidateQueries({ queryKey: ['repositories'] });
    },
    onError: (err) => toast.error('Delete failed', extractApiError(err)),
  });

  const handleConnectGitHub = async () => {
    try {
      const res = await githubApi.connect(activeOrgId || undefined);
      const target = res.authorizationUrl || res.authorizeUrl || res.url || res.redirectUrl;
      if (target) {
        window.location.href = target;
      } else {
        toast.info(
          'GitHub Integration',
          res.message || 'Configure GitHub OAuth credentials on the server to connect.'
        );
      }
    } catch (err) {
      toast.error('GitHub connect failed', extractApiError(err));
    }
  };

  const ghConnected =
    Boolean(ghStatusQuery.data?.connected) ||
    ghStatusQuery.data?.status === 'CONNECTED';

  const repos = normalizeList<Repository>(reposQuery.data).filter((r) => {
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return `${r.name} ${r.fullName || ''} ${r.primaryLanguage || r.language || ''} ${r.cloneUrl || r.url || ''}`
      .toLowerCase()
      .includes(q);
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            Repositories
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Connect GitHub repositories or upload ZIP archives for automated analysis.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            onClick={handleConnectGitHub}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            <Github className="w-4 h-4" />
            {ghConnected ? 'GitHub Connected' : 'Connect GitHub'}
          </button>
          <button
            onClick={() => setUploadOpen(true)}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] hover:bg-slate-50 dark:hover:bg-slate-800"
          >
            <UploadCloud className="w-4 h-4 text-cyan-500" />
            Upload ZIP
          </button>
          <button
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
          >
            <Plus className="w-4 h-4" />
            New Repository
          </button>
        </div>
      </div>

      {/* Search */}
      <div className="relative max-w-md">
        <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Filter repositories..."
          className="w-full pl-9 pr-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500/40"
        />
      </div>

      {reposQuery.isLoading ? (
        <TableSkeleton rows={5} cols={6} />
      ) : repos.length === 0 ? (
        <EmptyState
          icon={GitBranch}
          title="No repositories yet"
          description="Create a repository, connect your GitHub account, or upload a ZIP archive to start scanning."
          action={
            <div className="flex flex-wrap gap-2 justify-center">
              <button
                onClick={() => setUploadOpen(true)}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
              >
                <UploadCloud className="w-4 h-4" />
                Upload ZIP
              </button>
              <button
                onClick={() => setCreateOpen(true)}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b]"
              >
                <Plus className="w-4 h-4" />
                Create Repository
              </button>
            </div>
          }
        />
      ) : (
        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  <th className="px-4 py-3">Repository</th>
                  <th className="px-4 py-3">Branch</th>
                  <th className="px-4 py-3">Language</th>
                  <th className="px-4 py-3">Quality Gate</th>
                  <th className="px-4 py-3">Last Scan</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                {repos.map((repo) => (
                  <tr
                    key={repo.id}
                    className="hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors"
                  >
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900 dark:text-slate-100 flex items-center gap-2">
                        <GitBranch className="w-4 h-4 text-indigo-500 shrink-0" />
                        <span>{repo.fullName || repo.name}</span>
                      </div>
                      {(repo.cloneUrl || repo.url) && (
                        <a
                          href={repo.cloneUrl || repo.url}
                          target="_blank"
                          rel="noreferrer"
                          className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-indigo-500 mt-0.5"
                        >
                          {repo.cloneUrl || repo.url}
                          <ExternalLink className="w-3 h-3" />
                        </a>
                      )}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600 dark:text-slate-300">
                      {repo.defaultBranch || 'main'}
                    </td>
                    <td className="px-4 py-3 text-xs uppercase text-slate-600 dark:text-slate-300">
                      {repo.primaryLanguage || repo.language || '—'}
                    </td>
                    <td className="px-4 py-3">
                      <QualityGatePill status={repo.qualityGateStatus} />
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">
                      {formatRelativeTime(repo.lastScannedAt || repo.lastScanAt)}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          onClick={() => scanMutation.mutate(repo.id)}
                          disabled={scanMutation.isPending}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-medium bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 hover:bg-indigo-500/20 border border-indigo-500/20"
                        >
                          {scanMutation.isPending && scanMutation.variables === repo.id ? (
                            <Loader2 className="w-3.5 h-3.5 animate-spin" />
                          ) : (
                            <Play className="w-3.5 h-3.5" />
                          )}
                          Scan
                        </button>
                        <button
                          onClick={() => {
                            if (window.confirm(`Delete repository "${repo.name}"?`)) {
                              deleteMutation.mutate(repo.id);
                            }
                          }}
                          className="p-1.5 rounded-lg text-slate-400 hover:text-red-500 hover:bg-red-500/10 transition-colors"
                          aria-label={`Delete ${repo.name}`}
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Create Repository Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Add Repository"
        description="Register a repository to track scans, pull requests, and quality gates."
        size="md"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label className="block text-xs font-medium mb-1.5">Repository Name</label>
            <input
              type="text"
              required
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="payments-api"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium mb-1.5">Repository URL (optional)</label>
            <input
              type="url"
              value={newUrl}
              onChange={(e) => setNewUrl(e.target.value)}
              placeholder="https://github.com/org/payments-api"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium mb-1.5">Default Branch</label>
              <input
                type="text"
                value={newBranch}
                onChange={(e) => setNewBranch(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm font-mono"
              />
            </div>
            <div>
              <label className="block text-xs font-medium mb-1.5">Primary Language</label>
              <select
                value={newLang}
                onChange={(e) => setNewLang(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
              >
                <option value="java">Java</option>
                <option value="python">Python</option>
                <option value="typescript">TypeScript</option>
                <option value="javascript">JavaScript</option>
                <option value="go">Go</option>
                <option value="other">Other</option>
              </select>
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b]"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
            >
              {createMutation.isPending && <Loader2 className="w-4 h-4 animate-spin" />}
              Create Repository
            </button>
          </div>
        </form>
      </Modal>

      <ZipUploadModal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        onSuccess={(review) => {
          queryClient.invalidateQueries({ queryKey: ['repositories'] });
          navigate(`/reviews/${review.id}`);
        }}
      />
    </div>
  );
};
