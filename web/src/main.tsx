import { forwardRef, StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Link as RouterLink } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LinkProvider, Toasty, type LinkComponentProps } from '@cloudflare/kumo';
import { ApiError } from './api/client';
import { AuthProvider } from './auth/AuthContext';
import { App } from './App';
import './styles.css';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 10_000,
      refetchOnWindowFocus: false,
      // Não repete erros de cliente (4xx): só falhas de rede/servidor
      retry: (count, error) => !(error instanceof ApiError && error.status >= 400 && error.status < 500) && count < 2,
    },
  },
});

/** Faz os links do Kumo (Link, LinkButton) navegarem pelo React Router, sem recarregar a página. */
const RouterAnchor = forwardRef<HTMLAnchorElement, LinkComponentProps>(function RouterAnchor({ href, to, ...rest }, ref) {
  const target = href ?? to ?? '#';
  if (/^(https?:|mailto:|#)/.test(target)) return <a ref={ref} href={target} {...rest} />;
  return <RouterLink ref={ref} to={target} {...rest} />;
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <LinkProvider component={RouterAnchor}>
          <Toasty>
            <AuthProvider>
              <App />
            </AuthProvider>
          </Toasty>
        </LinkProvider>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
);
