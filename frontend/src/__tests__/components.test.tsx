import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { Activity, FolderGit2 } from 'lucide-react';
import { QualityGatePill, SeverityBadge, StatusBadge } from '../components/ui/Badges';
import { EmptyState } from '../components/ui/EmptyState';
import { KpiCard } from '../components/ui/KpiCard';

describe('UI Components', () => {
  it('renders SeverityBadge for all severity levels', () => {
    render(
      <div>
        <SeverityBadge severity="CRITICAL" />
        <SeverityBadge severity="HIGH" />
        <SeverityBadge severity="MEDIUM" />
        <SeverityBadge severity="LOW" />
        <SeverityBadge severity="INFO" />
        <SeverityBadge />
      </div>
    );

    expect(screen.getByText('CRITICAL')).toBeInTheDocument();
    expect(screen.getByText('HIGH')).toBeInTheDocument();
    expect(screen.getByText('MEDIUM')).toBeInTheDocument();
    expect(screen.getByText('LOW')).toBeInTheDocument();
    expect(screen.getAllByText('INFO')).toHaveLength(2);
  });

  it('renders QualityGatePill for all decision statuses', () => {
    render(
      <div>
        <QualityGatePill status="PASS" />
        <QualityGatePill status="WARN" />
        <QualityGatePill status="REQUIRE_HUMAN_APPROVAL" />
        <QualityGatePill status="BLOCK" />
        <QualityGatePill status="RUNNING" />
        <QualityGatePill />
      </div>
    );

    expect(screen.getByText('PASS')).toBeInTheDocument();
    expect(screen.getByText('WARN')).toBeInTheDocument();
    expect(screen.getByText('REQUIRE HUMAN APPROVAL')).toBeInTheDocument();
    expect(screen.getByText('BLOCK')).toBeInTheDocument();
    expect(screen.getByText('RUNNING')).toBeInTheDocument();
    expect(screen.getByText('PENDING')).toBeInTheDocument();
  });

  it('renders StatusBadge with formatted labels', () => {
    render(
      <div>
        <StatusBadge status="COMPLETED" />
        <StatusBadge status="IN_PROGRESS" />
        <StatusBadge status="QUEUED" />
        <StatusBadge status="FAILED" />
        <StatusBadge />
      </div>
    );

    expect(screen.getByText('COMPLETED')).toBeInTheDocument();
    expect(screen.getByText('IN PROGRESS')).toBeInTheDocument();
    expect(screen.getByText('QUEUED')).toBeInTheDocument();
    expect(screen.getByText('FAILED')).toBeInTheDocument();
    expect(screen.getByText('PENDING')).toBeInTheDocument();
  });

  it('renders EmptyState with title, description, and action', () => {
    render(
      <EmptyState
        icon={FolderGit2}
        title="No repositories yet"
        description="Connect a repository or upload a ZIP archive to begin."
        action={<button type="button">Upload ZIP</button>}
      />
    );

    expect(screen.getByText('No repositories yet')).toBeInTheDocument();
    expect(screen.getByText('Connect a repository or upload a ZIP archive to begin.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Upload ZIP' })).toBeInTheDocument();
  });

  it('renders KpiCard with label, value, and sublabel', () => {
    render(
      <KpiCard
        label="Total Reviews"
        value={42}
        sublabel="+6 this week"
        icon={Activity}
        accent="cyan"
      />
    );

    expect(screen.getByText('Total Reviews')).toBeInTheDocument();
    expect(screen.getByText('42')).toBeInTheDocument();
    expect(screen.getByText('+6 this week')).toBeInTheDocument();
  });
});
