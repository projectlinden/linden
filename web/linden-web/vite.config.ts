import {defineConfig} from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
    plugins: [react()],
    server: {
        host: 'localhost',
        port: 5173,
        strictPort: true,
        proxy: {
            // Same origin for the browser: /api goes to the Spring Boot app – no CORS needed.
            '/api': 'http://localhost:8080',
        },
    },
});
