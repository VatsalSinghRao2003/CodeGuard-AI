import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  CheckCircle2,
  Github,
  Loader2,
  Moon,
  ShieldCheck,
  Sparkles,
  Sun,
} from 'lucide-react';
import { githubApi, settingsApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { useThemeStore } from '../store/themeStore';
import { toast } from '../store/toastStore';
import { extractApiError } from '../lib/utils';
import { Modal } from '../components/ui/Modal';
import type { QualityGateStatus, QualityPolicy } from '../types';

export const SettingsPage: React.FC = () => {
  const queryClient = useQueryClient();
  const { activeOrgId } = useAuthStore();
  const { theme, setTheme } = useThemeStore();

  const [aiProvider, setAiProvider] = useState('none');
  const [aiModel, setAiModel] = useState('');
  const [aiLocalOnly, setAiLocalOnly] = useState(true);
  const [notifyOnCritical, setNotifyOnCritical] = useState(true);
  const [notifyOnReviewDone, setNotifyOnReviewDone] = useState(true);
  const [autoScanPr, setAutoScanPr] = useState(false);
  const [maxFilesPerScan, setMaxFilesPerScan] = useState(200);
  const [excludedPaths, setExcludedPaths] = useState('node_modules,dist,target,build,.git,coverage');

  const [policyModalOpen, setPolicyModalOpen] = useState(false);
  const [pName, setPName] = useState('Default Policy');
  const [pMaxCritical, setPMaxCritical] = useState(0);
  const [pMaxHigh, setPMaxHigh] = useState(2);
  const [pMaxMedium, setPMaxMedium] = useState(20);
  const [pBlockSecrets, setPBlockSecrets] = useState(true);
  const [pBlockBreakingApi, setPBlockBreakingApi] = useState(false);
  const [pCriticalAction, setPCriticalAction] = useState<QualityGateStatus>('BLOCK');
  const [pHighAction, setPHighAction] = useState<QualityGateStatus>('REQUIRE_HUMAN_APPROVAL');

  const settingsQuery = useQuery({
    queryKey: ['settings', activeOrgId],
    queryFn: () => settingsApi.get(activeOrgId || undefined),
    retry: 1,
  });

  const ghQuery = useQuery({
    queryKey: ['integrations', 'github', 'status', activeOrgId],
    queryFn: () => githubApi.status(activeOrgId || undefined),
    retry: 1,
  });

  const policyQuery = useQuery({
    queryKey: ['quality-policies', activeOrgId],
    queryFn: () => settingsApi.getPolicy(activeOrgId || undefined),
    retry: 1,
  });

  useEffect(() => {
    if (settingsQuery.data) {
      setAiProvider(settingsQuery.data.aiProvider || 'none');
      setAiModel(settingsQuery.data.aiModel || '');
      setAiLocalOnly(settingsQuery.data.aiLocalOnly ?? true);
      setNotifyOnCritical(settingsQuery.data.notifyOnCritical ?? true);
      setNotifyOnReviewDone(settingsQuery.data.notifyOnReviewDone ?? true);
      setAutoScanPr(settingsQuery.data.autoScanPr ?? false);
      setMaxFilesPerScan(settingsQuery.data.maxFilesPerScan ?? 200);
      setExcludedPaths(
        settingsQuery.data.excludedPaths || 'node_modules,dist,target,build,.git,coverage'
      );
    }
  }, [settingsQuery.data]);

  const saveSettingsMutation = useMutation({
    mutationFn: () =>
      settingsApi.update(
        {
          aiProvider,
          aiModel,
          aiLocalOnly,
          notifyOnCritical,
          notifyOnReviewDone,
          autoScanPr,
          maxFilesPerScan: Math.max(10, Math.min(5000, Number(maxFilesPerScan) || 200)),
          excludedPaths,
        },
        activeOrgId || undefined
      ),
    onSuccess: () => {
      toast.success('Settings saved');
      queryClient.invalidateQueries({ queryKey: ['settings'] });
    },
    onError: (err) => toast.error('Save failed', extractApiError(err)),
  });

  const savePolicyMutation = useMutation({
    mutationFn: () => {
      const payload: Partial<QualityPolicy> = {
        name: pName.trim(),
        maxCriticalFindings: Number(pMaxCritical),
        maxHighFindings: Number(pMaxHigh),
        maxMediumFindings: Number(pMaxMedium),
        blockOnSecrets: pBlockSecrets,
        blockOnBreakingApi: pBlockBreakingApi,
        allowAiOnlyBlocking: false,
        criticalAction: pCriticalAction,
        highAction: pHighAction,
        mediumAction: policyQuery.data?.mediumAction || 'WARN',
        lowAction: policyQuery.data?.lowAction || 'PASS',
      };
      return settingsApi.updatePolicy(payload, activeOrgId || undefined);
    },
    onSuccess: () => {
      toast.success('Quality gate policy updated');
      queryClient.invalidateQueries({ queryKey: ['quality-policies'] });
      setPolicyModalOpen(false);
    },
    onError: (err) => toast.error('Policy save failed', extractApiError(err)),
  });

  const openPolicyModal = (policy?: QualityPolicy) => {
    setPName(policy?.name || 'Default Policy');
    setPMaxCritical(policy?.maxCriticalFindings ?? policy?.maxCritical ?? 0);
    setPMaxHigh(policy?.maxHighFindings ?? policy?.maxHigh ?? 2);
    setPMaxMedium(policy?.maxMediumFindings ?? policy?.maxMedium ?? 20);
    setPBlockSecrets(policy?.blockOnSecrets ?? true);
    setPBlockBreakingApi(policy?.blockOnBreakingApi ?? false);
    setPCriticalAction(policy?.criticalAction || 'BLOCK');
    setPHighAction(policy?.highAction || 'REQUIRE_HUMAN_APPROVAL');
    setPolicyModalOpen(true);
  };

  const activePolicy = policyQuery.data;
  const gh = ghQuery.data;
  const ghConnected = Boolean(gh?.connected) || gh?.status === 'CONNECTED';
  const aiStatusRaw = settingsQuery.data?.aiStatus;
  const aiStatusLabel =
    typeof aiStatusRaw === 'string'
      ? aiStatusRaw
      : aiStatusRaw?.configuredProvider
        ? aiStatusRaw.configuredProvider.toUpperCase()
        : undefined;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
          Settings
        </h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          Configure AI providers, GitHub integration, quality gate policies, and appearance.
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* AI Provider */}
        <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Sparkles className="w-4 h-4 text-indigo-500" />
              <h2 className="text-sm font-semibold">AI Provider Configuration</h2>
            </div>
            {aiStatusLabel && (
              <span className="text-[11px] font-semibold uppercase px-2 py-0.5 rounded-full bg-emerald-500/10 text-emerald-500">
                {aiStatusLabel}
              </span>
            )}
          </div>

          <div className="space-y-3">
            <div>
              <label className="block text-xs font-medium mb-1">Provider</label>
              <select
                value={aiProvider}
                onChange={(e) => setAiProvider(e.target.value)}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
              >
                <option value="none">Disabled (Static Analysis Only)</option>
                <option value="openai">OpenAI Compatible</option>
                <option value="ollama">Ollama (Local)</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium mb-1">Model Identifier</label>
              <input
                type="text"
                value={aiModel}
                onChange={(e) => setAiModel(e.target.value)}
                placeholder="e.g. gpt-4o-mini or codellama"
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm font-mono"
              />
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium mb-1">Max Files per Scan</label>
                <input
                  type="number"
                  min={10}
                  max={5000}
                  value={maxFilesPerScan}
                  onChange={(e) => setMaxFilesPerScan(Number(e.target.value))}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-medium mb-1">Excluded Paths</label>
                <input
                  type="text"
                  value={excludedPaths}
                  onChange={(e) => setExcludedPaths(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-xs font-mono"
                />
              </div>
            </div>
            <div className="space-y-2 pt-1">
              <label className="flex items-center gap-2 text-sm cursor-pointer">
                <input
                  type="checkbox"
                  checked={aiLocalOnly}
                  onChange={(e) => setAiLocalOnly(e.target.checked)}
                  className="rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                Local-only AI mode (prevent sending source externally)
              </label>
              <label className="flex items-center gap-2 text-sm cursor-pointer">
                <input
                  type="checkbox"
                  checked={notifyOnCritical}
                  onChange={(e) => setNotifyOnCritical(e.target.checked)}
                  className="rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                Notify on critical findings
              </label>
              <label className="flex items-center gap-2 text-sm cursor-pointer">
                <input
                  type="checkbox"
                  checked={notifyOnReviewDone}
                  onChange={(e) => setNotifyOnReviewDone(e.target.checked)}
                  className="rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                Notify when reviews complete
              </label>
            </div>
            <button
              onClick={() => saveSettingsMutation.mutate()}
              disabled={saveSettingsMutation.isPending}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
            >
              {saveSettingsMutation.isPending && <Loader2 className="w-4 h-4 animate-spin" />}
              Save Settings
            </button>
          </div>
        </div>

        {/* GitHub Integration & Theme */}
        <div className="space-y-6">
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Github className="w-4 h-4" />
                <h2 className="text-sm font-semibold">GitHub Integration</h2>
              </div>
              {ghConnected ? (
                <span className="inline-flex items-center gap-1 text-xs font-medium text-emerald-500">
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  Connected
                </span>
              ) : (
                <span className="text-xs text-slate-500">
                  {gh?.status === 'CONFIGURATION_REQUIRED' ? 'Config required' : 'Not connected'}
                </span>
              )}
            </div>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {ghConnected
                ? `Connected as ${gh?.accountLogin || gh?.username || gh?.account || 'GitHub App'}.`
                : gh?.message ||
                  'Connect GitHub to automatically review pull requests and sync repositories.'}
            </p>
            <button
              onClick={async () => {
                try {
                  const res = await githubApi.connect(activeOrgId || undefined);
                  const url = res.authorizationUrl || res.authorizeUrl || res.url || res.redirectUrl;
                  if (url) window.location.href = url;
                  else toast.info('GitHub OAuth', res.message || 'Configure GitHub credentials on the backend.');
                } catch (err) {
                  toast.error('Connect failed', extractApiError(err));
                }
              }}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium border border-slate-200 dark:border-[#1e293b] hover:bg-slate-50 dark:hover:bg-slate-800"
            >
              <Github className="w-4 h-4" />
              {ghConnected ? 'Reconnect GitHub' : 'Connect GitHub'}
            </button>
          </div>

          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-3">
            <h2 className="text-sm font-semibold">Appearance</h2>
            <div className="grid grid-cols-2 gap-3">
              <button
                onClick={() => setTheme('dark')}
                className={`flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg border text-sm font-medium transition-colors ${
                  theme === 'dark'
                    ? 'border-indigo-500 bg-indigo-500/10 text-indigo-400'
                    : 'border-slate-200 dark:border-[#1e293b] text-slate-600 dark:text-slate-300'
                }`}
              >
                <Moon className="w-4 h-4" />
                Dark Mode
              </button>
              <button
                onClick={() => setTheme('light')}
                className={`flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg border text-sm font-medium transition-colors ${
                  theme === 'light'
                    ? 'border-indigo-500 bg-indigo-500/10 text-indigo-600'
                    : 'border-slate-200 dark:border-[#1e293b] text-slate-600 dark:text-slate-300'
                }`}
              >
                <Sun className="w-4 h-4" />
                Light Mode
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Active Quality Gate Policy */}
      <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200 dark:border-[#1e293b] flex items-center justify-between">
          <div className="flex items-center gap-2">
            <ShieldCheck className="w-4 h-4 text-emerald-500" />
            <h2 className="text-sm font-semibold">Active Quality Gate Policy</h2>
          </div>
          <button
            onClick={() => openPolicyModal(activePolicy)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
          >
            Edit Policy
          </button>
        </div>
        {!activePolicy ? (
          <div className="p-8 text-center text-xs text-slate-500">
            {policyQuery.isLoading ? 'Loading quality gate policy...' : 'No active policy loaded.'}
          </div>
        ) : (
          <div className="px-5 py-4 flex flex-wrap items-center justify-between gap-4">
            <div>
              <p className="text-sm font-semibold">{activePolicy.name}</p>
              <p className="text-xs text-slate-500 mt-1">
                Max Critical: {activePolicy.maxCriticalFindings ?? activePolicy.maxCritical ?? 0} ·
                Max High: {activePolicy.maxHighFindings ?? activePolicy.maxHigh ?? '—'} ·
                Max Medium: {activePolicy.maxMediumFindings ?? activePolicy.maxMedium ?? '—'}
                {activePolicy.blockOnSecrets ? ' · Blocks secrets' : ''}
                {activePolicy.blockOnBreakingApi ? ' · Blocks breaking API' : ''}
              </p>
            </div>
            <span className="text-xs font-mono text-slate-500">
              v{activePolicy.version ?? 1}
            </span>
          </div>
        )}
      </div>

      {/* Policy Modal */}
      <Modal
        open={policyModalOpen}
        onClose={() => setPolicyModalOpen(false)}
        title="Edit Quality Gate Policy"
        size="sm"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            savePolicyMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label className="block text-xs font-medium mb-1">Policy Name</label>
            <input
              type="text"
              required
              value={pName}
              onChange={(e) => setPName(e.target.value)}
              placeholder="Production Strict Gate"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            />
          </div>
          <div className="grid grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium mb-1">Max Critical</label>
              <input
                type="number"
                min={0}
                value={pMaxCritical}
                onChange={(e) => setPMaxCritical(Number(e.target.value))}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-medium mb-1">Max High</label>
              <input
                type="number"
                min={0}
                value={pMaxHigh}
                onChange={(e) => setPMaxHigh(Number(e.target.value))}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-medium mb-1">Max Medium</label>
              <input
                type="number"
                min={0}
                value={pMaxMedium}
                onChange={(e) => setPMaxMedium(Number(e.target.value))}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
              />
            </div>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium mb-1">Critical Action</label>
              <select
                value={pCriticalAction}
                onChange={(e) => setPCriticalAction(e.target.value as QualityGateStatus)}
                className="w-full px-2.5 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-xs"
              >
                <option value="BLOCK">BLOCK</option>
                <option value="REQUIRE_HUMAN_APPROVAL">REQUIRE APPROVAL</option>
                <option value="WARN">WARN</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium mb-1">High Action</label>
              <select
                value={pHighAction}
                onChange={(e) => setPHighAction(e.target.value as QualityGateStatus)}
                className="w-full px-2.5 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-xs"
              >
                <option value="BLOCK">BLOCK</option>
                <option value="REQUIRE_HUMAN_APPROVAL">REQUIRE APPROVAL</option>
                <option value="WARN">WARN</option>
                <option value="PASS">PASS</option>
              </select>
            </div>
          </div>
          <label className="flex items-center gap-2 text-sm cursor-pointer">
            <input
              type="checkbox"
              checked={pBlockSecrets}
              onChange={(e) => setPBlockSecrets(e.target.checked)}
              className="rounded border-slate-300 text-indigo-600"
            />
            Block on detected secrets
          </label>
          <label className="flex items-center gap-2 text-sm cursor-pointer">
            <input
              type="checkbox"
              checked={pBlockBreakingApi}
              onChange={(e) => setPBlockBreakingApi(e.target.checked)}
              className="rounded border-slate-300 text-indigo-600"
            />
            Block on breaking API changes
          </label>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setPolicyModalOpen(false)}
              className="px-4 py-2 rounded-lg text-sm border border-slate-200 dark:border-[#1e293b]"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={savePolicyMutation.isPending}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 text-white disabled:opacity-50"
            >
              {savePolicyMutation.isPending && <Loader2 className="w-4 h-4 animate-spin" />}
              Save Policy
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
