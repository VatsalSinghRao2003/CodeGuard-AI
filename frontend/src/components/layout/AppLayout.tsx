import React, { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Bell,
  Building2,
  Check,
  ChevronDown,
  FileCode2,
  FlaskConical,
  GitBranch,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  Network,
  Settings,
  ShieldCheck,
  ShieldAlert,
  Sparkles,
  Sun,
  TrendingDown,
  User as UserIcon,
  X,
} from 'lucide-react';
import { useAuthStore } from '../../store/authStore';
import { useThemeStore } from '../../store/themeStore';
import { notificationsApi, orgApi } from '../../lib/api';
import { cn, formatRelativeTime, getDisplayName, getInitials, normalizeList } from '../../lib/utils';
import type { NotificationItem, Organization } from '../../types';

const NAV_ITEMS = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/repositories', label: 'Repositories', icon: GitBranch },
  { to: '/reviews', label: 'Reviews', icon: FileCode2 },
  { to: '/security', label: 'Security Center', icon: ShieldAlert },
  { to: '/architecture', label: 'Architecture', icon: Network },
  { to: '/testing', label: 'Testing Intel', icon: FlaskConical },
  { to: '/debt', label: 'Technical Debt', icon: TrendingDown },
  { to: '/ai', label: 'AI Assistant', icon: Sparkles },
  { to: '/organizations', label: 'Organizations', icon: Building2 },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export const AppLayout: React.FC = () => {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { user, activeOrgId, setActiveOrgId, logout } = useAuthStore();
  const { theme, toggleTheme } = useThemeStore();

  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  const [userMenuOpen, setUserMenuOpen] = useState(false);
  const [orgMenuOpen, setOrgMenuOpen] = useState(false);

  const notifRef = useRef<HTMLDivElement>(null);
  const userRef = useRef<HTMLDivElement>(null);
  const orgRef = useRef<HTMLDivElement>(null);

  const orgsQuery = useQuery({
    queryKey: ['organizations'],
    queryFn: orgApi.list,
    retry: 1,
  });

  const orgs = normalizeList<Organization>(orgsQuery.data);

  useEffect(() => {
    if (!activeOrgId && orgs.length > 0) {
      setActiveOrgId(orgs[0].id);
    }
  }, [activeOrgId, orgs, setActiveOrgId]);

  const activeOrg = orgs.find((o) => o.id === activeOrgId) || orgs[0];

  const notifQuery = useQuery({
    queryKey: ['notifications'],
    queryFn: notificationsApi.list,
    refetchInterval: 30000,
    retry: 1,
  });

  const notifications = normalizeList<NotificationItem>(notifQuery.data);
  const unreadCount = notifications.filter((n) => !n.read).length;

  const markReadMutation = useMutation({
    mutationFn: (id: string) => notificationsApi.markRead(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
  });

  useEffect(() => {
    const onClickOutside = (e: MouseEvent) => {
      if (notifRef.current && !notifRef.current.contains(e.target as Node)) {
        setNotifOpen(false);
      }
      if (userRef.current && !userRef.current.contains(e.target as Node)) {
        setUserMenuOpen(false);
      }
      if (orgRef.current && !orgRef.current.contains(e.target as Node)) {
        setOrgMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', onClickOutside);
    return () => document.removeEventListener('mousedown', onClickOutside);
  }, []);

  const handleLogout = async () => {
    await logout();
    queryClient.clear();
    navigate('/login');
  };

  const displayName = getDisplayName(user);

  const SidebarContent = (
    <div className="flex flex-col h-full bg-white dark:bg-[#0b1120] border-r border-slate-200 dark:border-[#1e293b]">
      {/* Brand */}
      <div className="h-16 px-5 flex items-center justify-between border-b border-slate-200 dark:border-[#1e293b]">
        <Link to="/" className="flex items-center gap-2.5 group">
          <div className="w-8 h-8 rounded-lg bg-gradient-to-br from-indigo-500 to-cyan-500 flex items-center justify-center shadow-md shadow-indigo-500/20">
            <ShieldCheck className="w-5 h-5 text-white" />
          </div>
          <div className="leading-none">
            <div className="text-sm font-bold tracking-tight text-slate-900 dark:text-white">
              CodeGuard <span className="text-cyan-500">AI</span>
            </div>
            <div className="text-[10px] font-medium text-slate-500 dark:text-slate-400 tracking-wider uppercase mt-0.5">
              Security &amp; Quality
            </div>
          </div>
        </Link>
        <button
          onClick={() => setSidebarOpen(false)}
          className="lg:hidden p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
          aria-label="Close sidebar"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      {/* Nav links */}
      <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-1">
        {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={() => setSidebarOpen(false)}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-3 px-3 py-2 rounded-lg text-sm font-medium transition-all',
                isActive
                  ? 'bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border border-indigo-500/20'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-800/60 border border-transparent'
              )
            }
          >
            <Icon className="w-4 h-4 shrink-0" />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      {/* Footer indicator */}
      <div className="p-4 border-t border-slate-200 dark:border-[#1e293b]">
        <div className="rounded-lg bg-slate-50 dark:bg-[#0f172a] border border-slate-200 dark:border-[#1e293b] p-3">
          <div className="flex items-center gap-2 text-xs font-medium text-slate-700 dark:text-slate-300">
            <span className="w-2 h-2 rounded-full bg-emerald-500" />
            Workspace Connected
          </div>
          <p className="text-[11px] text-slate-500 dark:text-slate-400 mt-1 truncate">
            {activeOrg?.name || 'Default Organization'}
          </p>
        </div>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen flex bg-slate-50 dark:bg-[#0b1120] text-slate-900 dark:text-slate-100">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:block w-64 shrink-0 fixed inset-y-0 left-0 z-30">
        {SidebarContent}
      </aside>

      {/* Mobile Sidebar */}
      {sidebarOpen && (
        <div className="fixed inset-0 z-40 lg:hidden flex">
          <div
            className="fixed inset-0 bg-slate-950/70 backdrop-blur-sm"
            onClick={() => setSidebarOpen(false)}
          />
          <aside className="relative z-10 w-64 max-w-[80vw] h-full">{SidebarContent}</aside>
        </div>
      )}

      {/* Main Column */}
      <div className="flex-1 flex flex-col lg:pl-64 min-w-0">
        {/* Top Header */}
        <header className="sticky top-0 z-20 h-16 bg-white/80 dark:bg-[#0b1120]/85 backdrop-blur-md border-b border-slate-200 dark:border-[#1e293b] px-4 sm:px-6 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              onClick={() => setSidebarOpen(true)}
              className="lg:hidden p-2 rounded-lg text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
              aria-label="Open menu"
            >
              <Menu className="w-5 h-5" />
            </button>

            {/* Organization switcher */}
            <div className="relative" ref={orgRef}>
              <button
                onClick={() => setOrgMenuOpen((v) => !v)}
                className="flex items-center gap-2 px-3 py-1.5 rounded-lg border border-slate-200 dark:border-[#1e293b] bg-slate-50 dark:bg-[#0f172a] hover:border-slate-300 dark:hover:border-slate-700 text-sm transition-colors max-w-[220px]"
              >
                <Building2 className="w-4 h-4 text-indigo-500 shrink-0" />
                <span className="truncate font-medium">
                  {activeOrg?.name || 'All Organizations'}
                </span>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400 shrink-0" />
              </button>

              {orgMenuOpen && (
                <div className="absolute left-0 mt-2 w-64 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] shadow-xl py-1.5 z-50">
                  <div className="px-3 py-1.5 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                    Organizations
                  </div>
                  {orgs.length === 0 ? (
                    <div className="px-3 py-2 text-xs text-slate-500 dark:text-slate-400">
                      No organizations yet
                    </div>
                  ) : (
                    orgs.map((org) => (
                      <button
                        key={org.id}
                        onClick={() => {
                          setActiveOrgId(org.id);
                          setOrgMenuOpen(false);
                        }}
                        className="w-full flex items-center justify-between gap-2 px-3 py-2 text-left text-sm hover:bg-slate-100 dark:hover:bg-slate-800/70"
                      >
                        <span className="truncate">{org.name}</span>
                        {org.id === activeOrg?.id && (
                          <Check className="w-4 h-4 text-indigo-500 shrink-0" />
                        )}
                      </button>
                    ))
                  )}
                  <div className="border-t border-slate-200 dark:border-[#1e293b] mt-1 pt-1 px-2">
                    <Link
                      to="/organizations"
                      onClick={() => setOrgMenuOpen(false)}
                      className="block w-full text-center text-xs font-medium text-indigo-500 hover:text-indigo-400 py-1.5 rounded-lg hover:bg-indigo-500/10"
                    >
                      Manage Organizations
                    </Link>
                  </div>
                </div>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2">
            {/* Theme toggle */}
            <button
              onClick={toggleTheme}
              className="p-2 rounded-lg text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 border border-transparent hover:border-slate-200 dark:hover:border-[#1e293b] transition-colors"
              aria-label="Toggle theme"
              title={`Switch to ${theme === 'dark' ? 'light' : 'dark'} mode`}
            >
              {theme === 'dark' ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </button>

            {/* Notifications popover */}
            <div className="relative" ref={notifRef}>
              <button
                onClick={() => setNotifOpen((v) => !v)}
                className="relative p-2 rounded-lg text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 border border-transparent hover:border-slate-200 dark:hover:border-[#1e293b] transition-colors"
                aria-label="Notifications"
              >
                <Bell className="w-4 h-4" />
                {unreadCount > 0 && (
                  <span className="absolute top-1.5 right-1.5 w-2 h-2 rounded-full bg-red-500 ring-2 ring-white dark:ring-[#0b1120]" />
                )}
              </button>

              {notifOpen && (
                <div className="absolute right-0 mt-2 w-80 sm:w-96 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] shadow-xl overflow-hidden z-50">
                  <div className="px-4 py-3 border-b border-slate-200 dark:border-[#1e293b] flex items-center justify-between">
                    <span className="text-sm font-semibold">Notifications</span>
                    <span className="text-xs text-slate-500 dark:text-slate-400">
                      {unreadCount} unread
                    </span>
                  </div>
                  <div className="max-h-80 overflow-y-auto divide-y divide-slate-100 dark:divide-[#1e293b]">
                    {notifications.length === 0 ? (
                      <div className="px-4 py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                        You're all caught up. No notifications yet.
                      </div>
                    ) : (
                      notifications.map((n) => (
                        <div
                          key={n.id}
                          className={cn(
                            'px-4 py-3 flex items-start gap-3 hover:bg-slate-50 dark:hover:bg-slate-800/40',
                            !n.read && 'bg-indigo-500/5'
                          )}
                        >
                          <div
                            className={cn(
                              'w-2 h-2 rounded-full mt-1.5 shrink-0',
                              n.read ? 'bg-slate-300 dark:bg-slate-700' : 'bg-indigo-500'
                            )}
                          />
                          <div className="flex-1 min-w-0">
                            {n.title && (
                              <p className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                                {n.title}
                              </p>
                            )}
                            <p className="text-xs text-slate-600 dark:text-slate-300 mt-0.5 break-words">
                              {n.message}
                            </p>
                            <p className="text-[11px] text-slate-400 mt-1">
                              {formatRelativeTime(n.createdAt)}
                            </p>
                          </div>
                          {!n.read && (
                            <button
                              onClick={() => markReadMutation.mutate(n.id)}
                              className="text-[11px] font-medium text-indigo-500 hover:text-indigo-400 shrink-0"
                            >
                              Mark read
                            </button>
                          )}
                        </div>
                      ))
                    )}
                  </div>
                </div>
              )}
            </div>

            {/* User menu */}
            <div className="relative" ref={userRef}>
              <button
                onClick={() => setUserMenuOpen((v) => !v)}
                className="flex items-center gap-2 pl-1.5 pr-2.5 py-1 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
              >
                <div className="w-7 h-7 rounded-full bg-gradient-to-br from-indigo-500 to-cyan-500 text-white text-xs font-semibold flex items-center justify-center">
                  {getInitials(displayName)}
                </div>
                <span className="hidden sm:block text-sm font-medium max-w-[130px] truncate">
                  {displayName}
                </span>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400" />
              </button>

              {userMenuOpen && (
                <div className="absolute right-0 mt-2 w-56 rounded-xl border border-slate-200 dark:border-[#1e293b] bg-white dark:bg-[#0f172a] shadow-xl py-1.5 z-50">
                  <div className="px-3.5 py-2 border-b border-slate-200 dark:border-[#1e293b]">
                    <p className="text-sm font-medium truncate">{displayName}</p>
                    <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                      {user?.email || 'Authenticated'}
                    </p>
                  </div>
                  <Link
                    to="/settings"
                    onClick={() => setUserMenuOpen(false)}
                    className="flex items-center gap-2 px-3.5 py-2 text-sm text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
                  >
                    <UserIcon className="w-4 h-4" />
                    Account &amp; Settings
                  </Link>
                  <button
                    onClick={handleLogout}
                    className="w-full flex items-center gap-2 px-3.5 py-2 text-sm text-red-600 dark:text-red-400 hover:bg-red-500/10"
                  >
                    <LogOut className="w-4 h-4" />
                    Sign out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        {/* Main Content */}
        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-[1600px] w-full mx-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
};
