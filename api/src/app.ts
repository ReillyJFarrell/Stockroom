import { createRoute, OpenAPIHono, z } from "@hono/zod-openapi";
import { HTTPException } from "hono/http-exception";
import { type AuthEnv, requireUser } from "./auth/middleware";
import type { VerifyToken } from "./auth/tokens";
import type { Db } from "./db";
import { ApiError } from "./errors";
import { itemRoutes } from "./routes/items";
import { locationRoutes } from "./routes/locations";
import { syncRoutes } from "./routes/sync";

export interface AppDependencies {
  db: Db;
  verifyToken: VerifyToken;
}

export const openApiInfo = {
  openapi: "3.1.0",
  info: { title: "Stockroom API", version: "1.0.0" },
};

const healthRoute = createRoute({
  method: "get",
  path: "/health",
  summary: "Check that the API is up",
  responses: {
    200: {
      description: "The API is up",
      content: { "application/json": { schema: z.object({ status: z.literal("ok") }) } },
    },
  },
});

export function createApp({ db, verifyToken }: AppDependencies) {
  const app = new OpenAPIHono<AuthEnv>();

  app.openAPIRegistry.registerComponent("securitySchemes", "accessToken", {
    type: "http",
    scheme: "bearer",
    bearerFormat: "JWT",
  });

  app.onError((error, c) => {
    if (error instanceof ApiError) {
      return c.json(
        { error: { code: error.code, message: error.message } },
        error.status,
      );
    }
    if (error instanceof HTTPException) {
      return c.json(
        { error: { code: "bad_request", message: error.message } },
        error.status,
      );
    }
    console.error("Unhandled error", error);
    return c.json({ error: { code: "internal", message: "Something went wrong" } }, 500);
  });
  app.notFound((c) =>
    c.json({ error: { code: "not_found", message: "No such endpoint" } }, 404),
  );

  app.openapi(healthRoute, (c) => c.json({ status: "ok" as const }, 200));
  app.use("/v1/*", requireUser(db, verifyToken));
  app.route("/v1/items", itemRoutes(db));
  app.route("/v1/locations", locationRoutes(db));
  app.route("/v1/sync", syncRoutes(db));

  return app;
}
