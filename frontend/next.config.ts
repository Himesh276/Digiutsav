import type { NextConfig } from "next";

const backendOrigin = (process.env.BACKEND_INTERNAL_URL || "http://127.0.0.1:8080").replace(/\/$/, "");

const nextConfig: NextConfig = {
  images: {
    remotePatterns: [
      { protocol: "https", hostname: "images.unsplash.com" }
    ]
  },
  async rewrites() {
    // Thin reverse proxy only — Java/Spring Boot remains the single authoritative backend.
    return [
      { source: "/api/v1/:path*", destination: `${backendOrigin}/api/v1/:path*` },
      { source: "/swagger-ui.html", destination: `${backendOrigin}/swagger-ui.html` },
      { source: "/swagger-ui/:path*", destination: `${backendOrigin}/swagger-ui/:path*` },
      { source: "/v3/api-docs", destination: `${backendOrigin}/v3/api-docs` },
      { source: "/v3/api-docs/:path*", destination: `${backendOrigin}/v3/api-docs/:path*` },
      { source: "/actuator/:path*", destination: `${backendOrigin}/actuator/:path*` },
    ];
  }
};

export default nextConfig;
