import { defineConfig } from "vitest/config";

// The compose service `viz` publishes port 5173: the dev server must listen on every interface.
export default defineConfig({
    server: {
        host: "0.0.0.0",
        port: 5173,
        strictPort: true,
    },
    test: {
        include: ["test/**/*.test.ts"],
        environment: "node",
    },
});
