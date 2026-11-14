import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import fs from 'node:fs';
import path from 'node:path';

// 仅 dev 生效的截图落盘中间件：
// 浏览器把 canvas.toDataURL() 结果 POST 到 /__shot/<name>，直接写到 D:\cache\temp\<name>.png，
// 便于渲染结果的人工/自动化视觉核验。生产构建不包含此逻辑。
function screenshotSink() {
  const outDir = 'D:\\cache\\temp';
  return {
    name: 'twin-screenshot-sink',
    apply: 'serve' as const,
    configureServer(server: {
      middlewares: {
        use: (route: string, fn: (req: any, res: any) => void) => void;
      };
    }) {
      server.middlewares.use('/__shot', (req: any, res: any) => {
        let raw = '';
        req.on('data', (chunk: any) => (raw += chunk));
        req.on('end', () => {
          try {
            const name = (req.url || '/shot').replace(/^\//, '').split('?')[0] || 'shot';
            const b64 = raw.includes(',') ? raw.split(',').pop()! : raw;
            if (!fs.existsSync(outDir)) fs.mkdirSync(outDir, { recursive: true });
            const file = path.join(outDir, `${name}.png`);
            fs.writeFileSync(file, Buffer.from(b64, 'base64'));
            res.setHeader('Content-Type', 'text/plain');
            res.end(`ok ${file} ${fs.statSync(file).size}`);
          } catch (e: any) {
            res.statusCode = 500;
            res.end('error ' + e.message);
          }
        });
      });
    },
  };
}

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react(), screenshotSink()],
  server: {
    port: 5173,
    host: true,
    // 后端 API 代理，避免跨域；后端运行在 :8080
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      // AI 服务代理；FastAPI 运行在 :8000
      '/ai': {
        target: 'http://localhost:8000',
        changeOrigin: true,
      },
    },
  },
});
