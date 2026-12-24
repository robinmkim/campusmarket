import nextJest from "next/jest.js";

/** @type {import("jest").Config} */
const config = {
  testEnvironment: "jsdom",
  setupFilesAfterEnv: ["<rootDir>/jest.setup.ts"],
  moduleNameMapper: { "^@/(.*)$": "<rootDir>/src/$1" },
  modulePathIgnorePatterns: ["<rootDir>/.next/"],
  // Server-rendered pages are exercised by scripts/smoke.mjs against the running stack. They count here as uncovered
  // rather than being left out, so the overall number is honest about what Jest reaches.
  collectCoverageFrom: ["src/**/*.{ts,tsx}", "!src/**/*.d.ts", "!src/lib/types.ts"],
  coverageThreshold: { "./src/components/": { lines: 90 }, "./src/lib/": { lines: 90 }, "./src/app/api/": { lines: 90 } },
};
export default nextJest({ dir: "./" })(config);
