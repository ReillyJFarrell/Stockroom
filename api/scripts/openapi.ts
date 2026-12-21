import { writeFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { createApp, openApiInfo } from "../src/app";
import { createDb } from "../src/db";

// Nothing connects while the spec is generated, so placeholders are enough.
const db = createDb("postgres://unused");
const app = createApp({ db, verifyToken: () => Promise.reject(new Error("unused")) });

const file = fileURLToPath(new URL("../openapi.json", import.meta.url));
await writeFile(
  file,
  `${JSON.stringify(app.getOpenAPI31Document(openApiInfo), null, 2)}\n`,
);
await db.destroy();
