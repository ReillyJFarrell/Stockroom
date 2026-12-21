import { OpenAPIHono } from "@hono/zod-openapi";
import type { AuthEnv } from "../auth/middleware";
import { ApiError } from "../errors";

/** A router for signed-in routes that reports validation failures as ApiErrors. */
export const createRouter = () =>
  new OpenAPIHono<AuthEnv>({
    defaultHook: (result) => {
      if (result.success) return;
      const issue = result.error.issues[0];
      const field = issue?.path.join(".");
      const message = issue?.message ?? "Invalid request";
      throw new ApiError(
        400,
        "invalid_request",
        field ? `${field}: ${message}` : message,
      );
    },
  });
