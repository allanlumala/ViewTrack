import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

const traccarDefaultUrl =
  (process.env.TRACCAR_DEFAULT_URL || '').trim().replace(/\/+$/, '') ||
  'https://demo.traccar.org';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  define: {
    __TRACCAR_DEFAULT_URL__: JSON.stringify(traccarDefaultUrl)
  },
  server: {
    host: '0.0.0.0',
    port: 3000,
    allowedHosts: true,
    hmr: process.env.DISABLE_HMR !== 'true'
  }
});
