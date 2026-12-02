import type { ReactNode } from 'react';
import { Badge, Banner, Button, Empty, LayerCard, Loader, Pagination as KumoPagination, cn } from '@cloudflare/kumo';
import { ArrowLeftIcon, WarningCircleIcon } from '@phosphor-icons/react';
import { Link } from 'react-router-dom';
import { APPLICATION_STATUS, DEPLOYMENT_STATUS, type Tone } from '../lib/status';
import type { ApplicationStatus, DeploymentStatus } from '../types';

const BADGE_VARIANT = {
  neutral: 'neutral',
  info: 'info',
  success: 'success',
  warning: 'warning',
  danger: 'error',
} as const satisfies Record<Tone, string>;

export function ToneBadge({ tone, children, live }: { tone: Tone; children: ReactNode; live?: boolean }) {
  return (
    <Badge variant={BADGE_VARIANT[tone]}>
      {live && <span className="mr-1 inline-block size-1.5 animate-pulse rounded-full bg-current" aria-hidden />}
      {children}
    </Badge>
  );
}

export function StatusBadge({ status }: { status: ApplicationStatus }) {
  const info = APPLICATION_STATUS[status] ?? { label: status, tone: 'neutral' as Tone };
  return (
    <ToneBadge tone={info.tone} live={status === 'DEPLOYING' || status === 'DESTROYING' || status === 'CONFIGURING'}>
      {info.label}
    </ToneBadge>
  );
}

export function DeploymentStatusBadge({ status }: { status: DeploymentStatus }) {
  const info = DEPLOYMENT_STATUS[status] ?? { label: status, tone: 'neutral' as Tone };
  return (
    <ToneBadge tone={info.tone} live={status === 'RUNNING'}>
      {info.label}
    </ToneBadge>
  );
}

export function BackLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link to={to} className="mb-2 inline-flex items-center gap-1 text-sm text-kumo-subtle hover:text-kumo-default">
      <ArrowLeftIcon size={14} /> {children}
    </Link>
  );
}

export function PageHeader({ title, subtitle, actions, back }: { title: ReactNode; subtitle?: ReactNode; actions?: ReactNode; back?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div className="min-w-0">
        {back}
        <h1 className="flex flex-wrap items-center gap-3 text-2xl font-semibold tracking-tight text-kumo-default">{title}</h1>
        {subtitle && <p className="mt-1.5 max-w-[70ch] text-kumo-subtle">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </div>
  );
}

/** Cartão de conteúdo (LayerCard do Kumo) com título opcional. */
export function Card({ title, children, className }: { title?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <LayerCard className={cn('p-5', className)}>
      {title && <h2 className="mb-3 text-base font-semibold text-kumo-default">{title}</h2>}
      {children}
    </LayerCard>
  );
}

/** Cartão sem padding, para tabelas e listas que vão até a borda. */
export function TableCard({ children }: { children: ReactNode }) {
  return <LayerCard className="overflow-hidden p-0">{children}</LayerCard>;
}

export function Spinner({ label = 'Carregando...' }: { label?: string }) {
  return (
    <div className="flex items-center gap-3 p-6 text-kumo-subtle" role="status">
      <Loader size="sm" />
      <span>{label}</span>
    </div>
  );
}

export function EmptyState({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return <Empty className="py-10" title={title} description={description} contents={action} />;
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="p-4">
      <Banner
        variant="error"
        icon={<WarningCircleIcon weight="fill" />}
        title="Não foi possível carregar"
        description={message}
        action={onRetry && <Button size="sm" onClick={onRetry}>Tentar de novo</Button>}
      />
    </div>
  );
}

/** Paginação do Kumo; a API do backend é 0-based, o componente é 1-based. */
export function Pagination({
  page,
  totalElements,
  pageSize,
  onChange,
}: {
  page: number;
  totalElements: number;
  pageSize: number;
  onChange: (page: number) => void;
}) {
  if (totalElements <= pageSize) return null;
  return (
    <div className="mt-4 flex justify-end">
      <KumoPagination
        page={page + 1}
        perPage={pageSize}
        totalCount={totalElements}
        setPage={(p) => onChange(p - 1)}
        controls="simple"
      />
    </div>
  );
}

/** Lista de pares rótulo/valor (detalhes de uma entidade). */
export function Details({ items }: { items: { label: string; value: ReactNode; mono?: boolean }[] }) {
  return (
    <dl className="grid grid-cols-[repeat(auto-fit,minmax(200px,1fr))] gap-x-6 gap-y-4">
      {items.map((item) => (
        <div key={item.label}>
          <dt className="text-xs font-semibold uppercase tracking-wide text-kumo-subtle">{item.label}</dt>
          <dd className={cn('mt-0.5 text-kumo-default', item.mono && 'font-mono text-sm')}>{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}
