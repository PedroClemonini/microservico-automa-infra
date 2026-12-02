import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// Em desenvolvimento, o Vite faz o papel do NGINX: encaminha /api e /ws para os serviços.
// Ajuste as URLs com AUTH_SERVICE_URL / APP_SERVICE_URL se os serviços rodarem em outras portas.
const authService = process.env.AUTH_SERVICE_URL ?? 'http://localhost:8081';
const appService = process.env.APP_SERVICE_URL ?? 'http://localhost:8082';
const terminalService = process.env.TERMINAL_SERVICE_URL ?? 'http://localhost:8084';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/api/auth': authService,
      '/api/users': authService,
      '/api': appService,
      '/ws': { target: appService, ws: true },
      '/terminal': { target: terminalService, ws: true },
    },
  },
});
