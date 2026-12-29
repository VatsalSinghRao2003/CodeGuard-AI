import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import type { User } from '../types';
import { authApi } from '../lib/api';

interface AuthState {
  user: User | null;
  accessToken: string | null;
  refreshToken: string | null;
  activeOrgId: string | null;
  isHydrated: boolean;
  setSession: (payload: {
    user?: User | null;
    accessToken: string;
    refreshToken?: string | null;
  }) => void;
  setTokens: (accessToken: string, refreshToken?: string | null) => void;
  setUser: (user: User | null) => void;
  setActiveOrgId: (orgId: string | null) => void;
  login: (email: string, password: string) => Promise<void>;
  register: (name: string, email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  loadMe: () => Promise<User | null>;
  clearAuth: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set, get) => ({
      user: null,
      accessToken: null,
      refreshToken: null,
      activeOrgId: null,
      isHydrated: false,

      setSession: ({ user, accessToken, refreshToken }) =>
        set({
          user: user ?? get().user,
          accessToken,
          refreshToken: refreshToken !== undefined ? refreshToken : get().refreshToken,
        }),

      setTokens: (accessToken, refreshToken) =>
        set({
          accessToken,
          refreshToken: refreshToken !== undefined ? refreshToken : get().refreshToken,
        }),

      setUser: (user) => set({ user }),
      setActiveOrgId: (activeOrgId) => set({ activeOrgId }),

      login: async (email, password) => {
        const res = await authApi.login({ email, password });
        const accessToken = res.accessToken || res.token || '';
        const defaultOrgId = res.organizations?.[0]?.id ?? get().activeOrgId;
        set({
          accessToken,
          refreshToken: res.refreshToken ?? null,
          user: res.user ?? null,
          activeOrgId: defaultOrgId ?? null,
        });
        if (!res.user && accessToken) {
          try {
            const me = await authApi.me();
            set({
              user: me.user ?? null,
              activeOrgId: get().activeOrgId ?? me.organizations?.[0]?.id ?? null,
            });
          } catch {
            // allow session to continue; ProtectedRoute handles failures
          }
        }
      },

      register: async (name, email, password) => {
        const res = await authApi.register({ name, fullName: name, email, password });
        const accessToken = res.accessToken || res.token || '';
        const defaultOrgId = res.organizations?.[0]?.id ?? get().activeOrgId;
        set({
          accessToken,
          refreshToken: res.refreshToken ?? null,
          user: res.user ?? null,
          activeOrgId: defaultOrgId ?? null,
        });
        if (!res.user && accessToken) {
          try {
            const me = await authApi.me();
            set({
              user: me.user ?? null,
              activeOrgId: get().activeOrgId ?? me.organizations?.[0]?.id ?? null,
            });
          } catch {
            // ignore
          }
        }
      },

      logout: async () => {
        try {
          if (get().accessToken) {
            await authApi.logout();
          }
        } catch {
          // always clear local session on logout
        } finally {
          set({ user: null, accessToken: null, refreshToken: null, activeOrgId: null });
        }
      },

      loadMe: async () => {
        if (!get().accessToken) return null;
        try {
          const me = await authApi.me();
          const user = me.user ?? null;
          set({
            user,
            activeOrgId: get().activeOrgId ?? me.organizations?.[0]?.id ?? null,
          });
          return user;
        } catch {
          return null;
        }
      },

      clearAuth: () =>
        set({ user: null, accessToken: null, refreshToken: null, activeOrgId: null }),
    }),
    {
      name: 'codeguard-auth',
      onRehydrateStorage: () => (state) => {
        if (state) {
          state.isHydrated = true;
        }
      },
    }
  )
);

if (typeof window !== 'undefined') {
  window.addEventListener('codeguard:unauthorized', () => {
    useAuthStore.getState().clearAuth();
  });
  window.addEventListener('codeguard:token-refreshed', (ev) => {
    const custom = ev as CustomEvent<{ accessToken: string; refreshToken?: string | null }>;
    if (custom.detail?.accessToken) {
      useAuthStore.getState().setTokens(custom.detail.accessToken, custom.detail.refreshToken);
    }
  });
}
