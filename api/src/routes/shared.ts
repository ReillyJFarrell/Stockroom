import { z } from "@hono/zod-openapi";

export const errorSchema = z
  .object({ error: z.object({ code: z.string(), message: z.string() }) })
  .openapi("Error");

export const idSchema = z.uuid().openapi({
  description: "Devices can create ids themselves, so new rows work offline",
});

export const idParams = z.object({
  id: idSchema.openapi({ param: { name: "id", in: "path" } }),
});

export const json = <T extends z.ZodType>(schema: T, description: string) => ({
  description,
  content: { "application/json": { schema } },
});

export const jsonBody = <T extends z.ZodType>(schema: T) => ({
  required: true,
  content: { "application/json": { schema } },
});

/** Every /v1 route can answer with these. */
export const commonErrors = {
  400: json(errorSchema, "The request is not valid"),
  401: json(errorSchema, "The access token is missing, invalid or expired"),
};

export const security = [{ accessToken: [] }];
