import { LinkButton } from '@cloudflare/kumo';
import { EmptyState } from '../components/ui';

export function NotFoundPage() {
  return (
    <EmptyState
      title="Página não encontrada"
      description="O endereço acessado não existe."
      action={<LinkButton variant="primary" href="/applications">Ir para aplicações</LinkButton>}
    />
  );
}
