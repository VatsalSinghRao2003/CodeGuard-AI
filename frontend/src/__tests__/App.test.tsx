import { describe, expect, it, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AppRoutes } from '../App';
import { useAuthStore } from '../store/authStore';
import { QualityGatePill, SeverityBadge } from '../components/ui/Badges';
import { detectLanguage, normalizeList } from '../lib/utils';

function renderWithRouter(initialEntry: string) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <AppRoutes />
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('CodeGuard AI Frontend', () => {
  beforeEach(() => {
    localStorage.clear();
    useAuthStore.getState().clearAuth();
  });

  it('redirects unauthenticated users to login page', () => {
    renderWithRouter('/');
    expect(screen.getByText(/Sign in to your account/i)).toBeInTheDocument();
  });

  it('renders register page', () => {
    renderWithRouter('/register');
    expect(screen.getByText(/Create your workspace account/i)).toBeInTheDocument();
  });

  it('renders SeverityBadge and QualityGatePill with crisp labels', () => {
    render(
      <div>
        <SeverityBadge severity="CRITICAL" />
        <QualityGatePill status="REQUIRE_HUMAN_APPROVAL" />
        <QualityGatePill status="PASS" />
      </div>
    );
    expect(screen.getByText('CRITICAL')).toBeInTheDocument();
    expect(screen.getByText('REQUIRE HUMAN APPROVAL')).toBeInTheDocument();
    expect(screen.getByText('PASS')).toBeInTheDocument();
  });

  it('detects languages and normalizes paginated responses', () => {
    expect(detectLanguage('src/main/java/App.java')).toBe('java');
    expect(detectLanguage('app/main.py')).toBe('python');
    expect(detectLanguage('web/index.tsx')).toBe('typescript');
    expect(normalizeList([1, 2, 3])).toEqual([1, 2, 3]);
    expect(normalizeList({ content: ['a', 'b'] })).toEqual(['a', 'b']);
    expect(normalizeList({ items: [{ id: '1' }] })).toEqual([{ id: '1' }]);
    expect(normalizeList(null)).toEqual([]);
  });
});
