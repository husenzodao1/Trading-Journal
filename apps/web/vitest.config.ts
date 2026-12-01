import { defineConfig } from 'vitest/config';
import { resolve } from 'node:path';

export default defineConfig({
  resolve: { alias: { '@': resolve(__dirname, 'src'), 'server-only': resolve(__dirname, 'test/server-only-stub.ts') } },
  test: { environment: 'node', include: ['test/**/*.test.ts'] },
});
