import { requireEnv } from "../src/config";
import { migrate } from "../src/db/migrate";

const applied = await migrate(requireEnv("DATABASE_URL"));
console.log(
  applied.length ? applied.map((m) => `Applied ${m.name}`).join("\n") : "Up to date",
);
