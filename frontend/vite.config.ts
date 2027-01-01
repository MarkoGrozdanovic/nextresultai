import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  // The .env file in the project root. Only variables with the prefix VITE_ reach the website.
  envDir: '..',
  server: {
    port: 5173,
    // The live gateway accepts only this origin, so do not move to another port silently.
    strictPort: true,
    proxy: {
      // The first match wins, so these two must come before /api.
      '/api/predictions': 'http://localhost:8084',
      '/api/comments': 'http://localhost:8085',
      '/api': 'http://localhost:8082',
      // The browser opens the WebSocket on this origin too, which the live gateway allows.
      '/ws': { target: 'http://localhost:8083', ws: true },
    },
  },
  test: {
    environment: 'jsdom',
    // React Testing Library needs the global afterEach to clean up after each test.
    globals: true,
    // Kickoff times are shown in local time, so the tests need a fixed time zone.
    env: {
      TZ: 'Europe/Belgrade',
      VITE_KEYCLOAK_URL: 'https://id.example/realms/test',
      VITE_KEYCLOAK_CLIENT_ID: 'test-client',
    },
    // Vitest turns CSS into empty strings by default. The theme test reads this stylesheet as text.
    css: { include: [/src\/index\.css/] },
  },
});
