import { NavLink, Outlet } from 'react-router-dom';
import { Badge, Button, cn } from '@cloudflare/kumo';
import { CubeIcon, DesktopTowerIcon, PuzzlePieceIcon, SignOutIcon, SquaresFourIcon, UserCircleIcon, UsersThreeIcon } from '@phosphor-icons/react';
import { useAuth, useSession } from '../auth/AuthContext';
import { useRealtime } from '../realtime/RealtimeContext';
import { BrandMark } from './Brand';

const NAV = [
  { to: '/applications', label: 'Aplicações', Icon: CubeIcon },
  { to: '/virtual-machines', label: 'Máquinas virtuais', Icon: DesktopTowerIcon },
  // Catálogo: só administradores gerenciam
  { to: '/resources', label: 'Recursos', Icon: PuzzlePieceIcon, adminOnly: true },
  { to: '/resource-types', label: 'Tipos de recurso', Icon: SquaresFourIcon, adminOnly: true },
  // Cotas de recursos por usuário
  { to: '/users', label: 'Usuários', Icon: UsersThreeIcon, adminOnly: true },
];

export function Layout() {
  const { signOut } = useAuth();
  const session = useSession();
  const { connected } = useRealtime();

  return (
    <div className="grid min-h-screen md:grid-cols-[248px_1fr]">
      <aside className="flex flex-wrap items-center gap-2 border-b border-kumo-line bg-kumo-base p-3 md:sticky md:top-0 md:h-screen md:flex-col md:flex-nowrap md:items-stretch md:border-r md:border-b-0 md:p-4">
        <div className="flex items-center gap-2.5 px-2 font-semibold md:pb-5">
          <BrandMark />
          <span>Automa Infra</span>
        </div>
        <nav className="flex flex-wrap gap-0.5 md:flex-col">
          {NAV.filter((item) => !item.adminOnly || session.isAdmin).map(({ to, label, Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-2.5 rounded-md px-2.5 py-2 text-sm font-medium text-kumo-subtle transition-colors hover:bg-kumo-tint hover:text-kumo-default',
                  isActive && 'bg-kumo-tint text-kumo-default',
                )
              }
            >
              <Icon size={18} />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="ml-auto flex items-center gap-3 md:mt-auto md:ml-0 md:flex-col md:items-stretch md:border-t md:border-kumo-line md:pt-4">
          <div
            className="flex items-center gap-2 px-2 text-xs text-kumo-subtle"
            title={connected ? 'Atualizações de deploy em tempo real ativas' : 'Reconectando ao servidor de eventos...'}
          >
            <span className={cn('size-2 rounded-full', connected ? 'bg-kumo-success' : 'bg-kumo-fill')} aria-hidden />
            {connected ? 'Tempo real conectado' : 'Tempo real desconectado'}
          </div>
          <NavLink
            to="/account"
            title="Minha conta"
            className={({ isActive }) =>
              cn(
                'flex items-center gap-2 rounded-md px-2 py-1.5 transition-colors hover:bg-kumo-tint',
                isActive && 'bg-kumo-tint',
              )
            }
          >
            <UserCircleIcon size={22} className="shrink-0 text-kumo-subtle" />
            <span className="hidden min-w-0 md:block">
              <span className="flex items-center gap-2">
                <span className="truncate text-sm font-semibold text-kumo-default">{session.user.name}</span>
                {session.isAdmin && <Badge variant="info">Admin</Badge>}
              </span>
              <span className="block truncate text-xs text-kumo-subtle">{session.user.email}</span>
            </span>
          </NavLink>
          <Button variant="ghost" size="sm" icon={<SignOutIcon />} className="md:justify-start" onClick={() => signOut()}>
            Sair
          </Button>
        </div>
      </aside>
      <main className="w-full max-w-[1200px] min-w-0 px-4 pt-5 pb-12 md:px-10 md:pt-8 md:pb-16">
        <Outlet />
      </main>
    </div>
  );
}
