import { GetParameterCommand, SSMClient } from "@aws-sdk/client-ssm";
import { handle } from "@hono/aws-lambda";
import { createApp } from "./app";
import { createTokenVerifier } from "./auth/tokens";
import { requireEnv } from "./config";
import { createDb } from "./db";

/** The connection string holds a password, so it lives in Parameter Store. */
async function readSecret(name: string): Promise<string> {
  const { Parameter } = await new SSMClient().send(
    new GetParameterCommand({ Name: name, WithDecryption: true }),
  );
  if (!Parameter?.Value) throw new Error(`Parameter ${name} is empty`);
  return Parameter.Value;
}

const app = createApp({
  // Each Lambda instance handles one request at a time, so more connections
  // would only use up the database's limit.
  db: createDb(await readSecret(requireEnv("DATABASE_URL_PARAMETER")), 1),
  verifyToken: createTokenVerifier({
    issuer: requireEnv("AUTH_ISSUER"),
    audience: requireEnv("AUTH_AUDIENCE"),
  }),
});

export const handler = handle(app);
