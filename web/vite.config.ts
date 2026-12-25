import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { VitePWA } from 'vite-plugin-pwa'
import pkg from './package.json'

export default defineConfig({
  define: {
    __APP_VERSION__: JSON.stringify(pkg.version)
  },
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      manifest: {
        id: '/',
        name: '食鉴 · NutriLens',
        short_name: '食鉴',
        description: '读懂营养成分表与配料表，记录每天怎么吃。',
        lang: 'zh-CN',
        start_url: '/',
        scope: '/',
        display: 'standalone',
        orientation: 'portrait',
        background_color: '#FAF7F2',
        theme_color: '#2F6B4F',
        icons: [
          { src: '/icons/icon-192.png', sizes: '192x192', type: 'image/png', purpose: 'any' },
          { src: '/icons/icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'any' }
        ]
      },
      workbox: {
        navigateFallback: '/index.html',
        globPatterns: ['**/*.{js,css,html,svg,png,woff2}'],
        // iOS 启动图、示例图与百科/餐食缩略图不进入离线预缓存，避免安装体积无谓膨胀；走运行时 CacheFirst。
        globIgnores: ['splash/**', 'samples/**', 'vegetables/**', 'foods/**', 'schools/**', 'meals/**'],
        runtimeCaching: [
          {
            urlPattern: /\/samples\/.+\.(?:jpg|jpeg|png|webp)$/i,
            handler: 'CacheFirst',
            options: {
              cacheName: 'nutrilens-samples',
              expiration: { maxEntries: 16, maxAgeSeconds: 30 * 24 * 3600 }
            }
          },
          {
            urlPattern: /\/(?:vegetables|foods|schools|meals)\/.+\.(?:jpg|jpeg|png|webp)$/i,
            handler: 'CacheFirst',
            options: {
              cacheName: 'nutrilens-food-media',
              expiration: { maxEntries: 180, maxAgeSeconds: 30 * 24 * 3600 }
            }
          }
        ],
        maximumFileSizeToCacheInBytes: 6 * 1024 * 1024
      }
    })
  ],
  server: { host: true, port: 5173, allowedHosts: true },
  preview: { host: true, port: 4173, allowedHosts: true }
})
