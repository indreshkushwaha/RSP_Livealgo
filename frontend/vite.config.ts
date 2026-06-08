import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import path from 'path'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react()],

  // sockjs-client references Node's `global`, which browsers don't have
  define: {
    global: 'globalThis',
  },

  resolve: {
    alias: {
      // Allows imports like: import { Button } from '@/components/common/Button'
      '@': path.resolve(__dirname, './src'),
    },
  },

  server: {
    port: 5173,
    // Single proxy for REST + SockJS/STOMP (HTTP handshake + WS upgrade)
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        secure: false,
        ws: true,
      },
    },
  },

  build: {
    outDir: 'dist',
    sourcemap: true,
    // Raise chunk size warning threshold (trading charts are larger)
    chunkSizeWarningLimit: 1000,
    rollupOptions: {
      output: {
        manualChunks: {
          vendor: ['react', 'react-dom', 'react-router-dom'],
          query: ['@tanstack/react-query'],
          charts: ['recharts'],
        },
      },
    },
  },

  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    css: true,
  },
})
