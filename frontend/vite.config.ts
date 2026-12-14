import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// In development the browser talks only to Vite; /api is proxied to the Spring Boot backend.
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy: { '/api': { target: process.env.VITE_API_TARGET ?? 'http://localhost:8080', changeOrigin: true } } },
  build: { sourcemap: false, target: 'es2020' },
  test: { environment: 'node' },
});
