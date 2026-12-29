import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Building2, History, Loader2, Plus, UserPlus, Users } from 'lucide-react';
import { orgApi } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import { toast } from '../store/toastStore';
import { extractApiError, formatDateTime, normalizeList } from '../lib/utils';
import { EmptyState } from '../components/ui/EmptyState';
import { RoleBadge } from '../components/ui/Badges';
import { Modal } from '../components/ui/Modal';
import type { AuditLog, Organization, OrgMember } from '../types';

export const OrganizationsPage: React.FC = () => {
  const queryClient = useQueryClient();
  const { activeOrgId, setActiveOrgId } = useAuthStore();

  const [createOpen, setCreateOpen] = useState(false);
  const [inviteOpen, setInviteOpen] = useState(false);
  const [orgName, setOrgName] = useState('');
  const [orgDesc, setOrgDesc] = useState('');
  const [editName, setEditName] = useState('');
  const [editDesc, setEditDesc] = useState('');
  const [inviteEmail, setInviteEmail] = useState('');
  const [inviteRole, setInviteRole] = useState('DEVELOPER');

  const orgsQuery = useQuery({
    queryKey: ['organizations'],
    queryFn: orgApi.list,
    retry: 1,
  });

  const orgs = normalizeList<Organization>(orgsQuery.data);
  const activeOrg = orgs.find((o) => o.id === activeOrgId) || orgs[0];

  useEffect(() => {
    if (activeOrg) {
      setEditName(activeOrg.name || '');
      setEditDesc(activeOrg.description || '');
    }
  }, [activeOrg?.id]);

  const membersQuery = useQuery({
    queryKey: ['organization', activeOrg?.id, 'members'],
    queryFn: () => orgApi.members(activeOrg!.id),
    enabled: Boolean(activeOrg?.id),
    retry: 1,
  });

  const logsQuery = useQuery({
    queryKey: ['organization', activeOrg?.id, 'audit-logs'],
    queryFn: () => orgApi.auditLogs(activeOrg!.id),
    enabled: Boolean(activeOrg?.id),
    retry: 1,
  });

  const createMutation = useMutation({
    mutationFn: () => orgApi.create({ name: orgName.trim(), description: orgDesc.trim() || undefined }),
    onSuccess: (created) => {
      toast.success('Organization created');
      queryClient.invalidateQueries({ queryKey: ['organizations'] });
      if (created?.id) setActiveOrgId(created.id);
      setCreateOpen(false);
      setOrgName('');
      setOrgDesc('');
    },
    onError: (err) => toast.error('Create failed', extractApiError(err)),
  });

  const updateMutation = useMutation({
    mutationFn: () =>
      orgApi.update(activeOrg!.id, { name: editName.trim(), description: editDesc.trim() }),
    onSuccess: () => {
      toast.success('Organization updated');
      queryClient.invalidateQueries({ queryKey: ['organizations'] });
    },
    onError: (err) => toast.error('Update failed', extractApiError(err)),
  });

  const inviteMutation = useMutation({
    mutationFn: () =>
      orgApi.inviteMember(activeOrg!.id, { email: inviteEmail.trim(), role: inviteRole }),
    onSuccess: () => {
      toast.success('Invitation sent');
      queryClient.invalidateQueries({ queryKey: ['organization', activeOrg?.id, 'members'] });
      setInviteOpen(false);
      setInviteEmail('');
    },
    onError: (err) => toast.error('Invite failed', extractApiError(err)),
  });

  const members = normalizeList<OrgMember>(membersQuery.data);
  const logs = normalizeList<AuditLog>(logsQuery.data);

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            Organizations
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Manage workspace settings, team members, role permissions, and audit logs.
          </p>
        </div>
        <button
          onClick={() => setCreateOpen(true)}
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white"
        >
          <Plus className="w-4 h-4" />
          New Organization
        </button>
      </div>

      {!activeOrg ? (
        <EmptyState
          icon={Building2}
          title="No organizations yet"
          description="Create an organization to collaborate with your engineering team."
          action={
            <button
              onClick={() => setCreateOpen(true)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 text-white"
            >
              <Plus className="w-4 h-4" />
              Create Organization
            </button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          {/* Org Settings */}
          <div className="rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] p-5 space-y-4">
            <div className="flex items-center gap-2">
              <Building2 className="w-4 h-4 text-indigo-500" />
              <h2 className="text-sm font-semibold">Organization Settings</h2>
            </div>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                updateMutation.mutate();
              }}
              className="space-y-3"
            >
              <div>
                <label className="block text-xs font-medium mb-1">Name</label>
                <input
                  type="text"
                  required
                  value={editName}
                  onChange={(e) => setEditName(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-medium mb-1">Description</label>
                <textarea
                  rows={3}
                  value={editDesc}
                  onChange={(e) => setEditDesc(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
                />
              </div>
              <button
                type="submit"
                disabled={updateMutation.isPending}
                className="w-full inline-flex items-center justify-center gap-2 py-2 rounded-lg text-sm font-medium bg-indigo-600 hover:bg-indigo-500 text-white disabled:opacity-50"
              >
                {updateMutation.isPending && <Loader2 className="w-4 h-4 animate-spin" />}
                Save Changes
              </button>
            </form>
          </div>

          {/* Members */}
          <div className="lg:col-span-2 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200 dark:border-[#1e293b] flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Users className="w-4 h-4 text-cyan-500" />
                <h2 className="text-sm font-semibold">Members ({members.length})</h2>
              </div>
              <button
                onClick={() => setInviteOpen(true)}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 hover:bg-indigo-500/20 border border-indigo-500/20"
              >
                <UserPlus className="w-3.5 h-3.5" />
                Invite Member
              </button>
            </div>
            {members.length === 0 ? (
              <div className="p-8 text-center text-xs text-slate-500">
                No members listed yet.
              </div>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                {members.map((m) => (
                  <div key={m.id || m.email} className="px-5 py-3 flex items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-sm font-medium truncate">
                        {m.fullName || m.name || m.email.split('@')[0]}
                      </p>
                      <p className="text-xs text-slate-500 truncate">{m.email}</p>
                    </div>
                    <RoleBadge role={m.role} />
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Audit Logs */}
          <div className="lg:col-span-3 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200 dark:border-[#1e293b] flex items-center gap-2">
              <History className="w-4 h-4 text-slate-400" />
              <h2 className="text-sm font-semibold">Audit Log</h2>
            </div>
            {logs.length === 0 ? (
              <div className="p-8 text-center text-xs text-slate-500">
                No audit events recorded yet.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-[#1e293b] text-left text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      <th className="px-5 py-3">Action</th>
                      <th className="px-5 py-3">Actor</th>
                      <th className="px-5 py-3">Resource</th>
                      <th className="px-5 py-3 text-right">Timestamp</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-[#1e293b]">
                    {logs.map((log) => (
                      <tr key={log.id}>
                        <td className="px-5 py-2.5 font-mono text-xs">{log.action}</td>
                        <td className="px-5 py-2.5 text-xs text-slate-600 dark:text-slate-300">
                          {log.actorEmail || log.actorName || 'System'}
                        </td>
                        <td className="px-5 py-2.5 text-xs text-slate-500">
                          {log.resource || `${log.resourceType || ''} ${log.resourceId || ''}`.trim() || '—'}
                        </td>
                        <td className="px-5 py-2.5 text-right text-xs text-slate-500">
                          {formatDateTime(log.createdAt)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Create Org Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Create Organization"
        size="sm"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label className="block text-xs font-medium mb-1.5">Organization Name</label>
            <input
              type="text"
              required
              value={orgName}
              onChange={(e) => setOrgName(e.target.value)}
              placeholder="Acme Engineering"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium mb-1.5">Description (optional)</label>
            <input
              type="text"
              value={orgDesc}
              onChange={(e) => setOrgDesc(e.target.value)}
              placeholder="Platform & Security Team"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="px-4 py-2 rounded-lg text-sm border border-slate-200 dark:border-[#1e293b]"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 text-white"
            >
              Create
            </button>
          </div>
        </form>
      </Modal>

      {/* Invite Member Modal */}
      <Modal
        open={inviteOpen}
        onClose={() => setInviteOpen(false)}
        title="Invite Team Member"
        size="sm"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            inviteMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label className="block text-xs font-medium mb-1.5">Email Address</label>
            <input
              type="email"
              required
              value={inviteEmail}
              onChange={(e) => setInviteEmail(e.target.value)}
              placeholder="colleague@company.com"
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium mb-1.5">Role</label>
            <select
              value={inviteRole}
              onChange={(e) => setInviteRole(e.target.value)}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0b1120] text-sm"
            >
              <option value="ORGANIZATION_ADMIN">ORGANIZATION_ADMIN</option>
              <option value="REVIEWER">REVIEWER</option>
              <option value="DEVELOPER">DEVELOPER</option>
              <option value="VIEWER">VIEWER</option>
            </select>
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setInviteOpen(false)}
              className="px-4 py-2 rounded-lg text-sm border border-slate-200 dark:border-[#1e293b]"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={inviteMutation.isPending}
              className="px-4 py-2 rounded-lg text-sm font-medium bg-indigo-600 text-white"
            >
              Send Invite
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
