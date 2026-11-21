/// <reference types="vitest/config" />
import { defineConfig, loadEnv, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

const originOf = (url: string | undefined): string | null => {
  try {
    return url ? new URL(url).origin : null
  } catch {
    return null
  }
}

// Content-Security-Policy of the production build; not in dev, where Vite injects inline scripts
const contentSecurityPolicy = (env: Record<string, string>): Plugin => {
  const api = originOf(env.VITE_API_URL || 'http://localhost:8000')
  const authDomain = env.VITE_FIREBASE_AUTH_DOMAIN ? `https://${env.VITE_FIREBASE_AUTH_DOMAIN}` : null
  const policy = [
    "default-src 'self'",
    "script-src 'self' https://apis.google.com",
    // Inline style attributes and the <style> of the login page
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: blob: https:",
    "font-src 'self'",
    ['connect-src', "'self'", api, 'https://*.googleapis.com'].filter(Boolean).join(' '),
    ['frame-src', authDomain, 'https://accounts.google.com'].filter(Boolean).join(' '),
    "worker-src 'self'",
    "manifest-src 'self'",
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
  ].join('; ')

  return {
    name: 'content-security-policy',
    apply: 'build',
    transformIndexHtml: () => [
      { tag: 'meta', attrs: { 'http-equiv': 'Content-Security-Policy', content: policy }, injectTo: 'head-prepend' },
    ],
  }
}

export default defineConfig(({ mode }) => ({
  plugins: [
    react(),
    tailwindcss(),
    contentSecurityPolicy(loadEnv(mode, process.cwd(), 'VITE_')),
  ],
  server: {
    // HTTPS tunnels for testing the installed app and push notifications on a phone
    allowedHosts: ['.trycloudflare.com', '.ngrok-free.app', '.ngrok-free.dev', '.ngrok.app'],
    proxy: {
      '/api': 'http://127.0.0.1:8000',
    },
  },
  test: {
    environment: 'node',
    setupFiles: ['tests/setup.ts'],
  },
}))
