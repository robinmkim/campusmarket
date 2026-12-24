/** The API's error shape (RFC 9457 problem+json with a stable code). */
export type Problem = { status: number; code: string; detail: string; errors: Record<string, string> };

export class ApiError extends Error {
  readonly problem: Problem;
  constructor(problem: Problem) {
    super(problem.detail);
    this.name = "ApiError";
    this.problem = problem;
  }
}

export async function toApiError(response: Response): Promise<ApiError> {
  let body: Partial<Problem> = {};
  try {
    body = (await response.json()) as Partial<Problem>;
  } catch {
    // Not JSON, for example an HTML error page from something in between.
  }
  return new ApiError({
    status: response.status,
    code: body.code ?? "error",
    detail: body.detail ?? "That did not work. Try again in a moment.",
    errors: body.errors ?? {},
  });
}
