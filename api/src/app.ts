import { createRoute, OpenAPIHono, z } from "@hono/zod-openapi";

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

export function createApp() {
  const app = new OpenAPIHono();
  app.openapi(healthRoute, (c) => c.json({ status: "ok" as const }, 200));
  return app;
}
