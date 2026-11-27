import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import path from "path";

export default defineConfig({
  plugins: [react()],
  base: "./",
  build: {
    outDir: "../../apps/Android App/app/src/main/assets/splash",
    emptyOutDir: true,
    rollupOptions: {
      input: {
        splash: path.resolve(__dirname, "splash.html")
      }
    }
  }
});
