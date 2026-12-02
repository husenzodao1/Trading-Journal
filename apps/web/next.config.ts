import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  reactStrictMode: true,
  transpilePackages: ['@tj/shared'],
  poweredByHeader: false,
  // Native chart renderer for the AI (server-side PNG) + its font
  serverExternalPackages: ['@resvg/resvg-js'],
  outputFileTracingIncludes: { '/api/ai/chat': ['./assets/fonts/**'] },
  async headers() {
    return [{
      source: '/(.*)',
      headers: [
        { key: 'X-Content-Type-Options', value: 'nosniff' },
        { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
        { key: 'X-Frame-Options', value: 'DENY' },
      ],
    }];
  },
};
export default nextConfig;
