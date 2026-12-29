/**
 * Intentionally flawed benchmark fixture for CodeGuard AI static analysis evaluation.
 * DO NOT use in production. Contains no real credentials.
 */

// Benchmark flaw: hardcoded placeholder secret
const SERVICE_SECRET = "DEMO_PLACEHOLDER_SECRET_NOT_REAL_abcdef";

export function renderLegacyHtml(target: HTMLElement, userHtml: string): void {
  // Benchmark flaw: direct innerHTML assignment with untrusted input
  target.innerHTML = userHtml;
}

export function buildUnsafeReactProp(userHtml: string): {
  dangerouslySetInnerHTML: { __html: string };
} {
  // Benchmark flaw: dangerouslySetInnerHTML usage
  return {
    dangerouslySetInnerHTML: { __html: userHtml },
  };
}

export function computeDynamicValue(expression: string): unknown {
  // Benchmark flaw: eval on dynamic input
  return eval(expression);
}

export async function fetchWithFallback(url: string): Promise<string | null> {
  try {
    const response = await fetch(url, {
      headers: {
        Authorization: `Bearer ${SERVICE_SECRET}`,
      },
    });
    return await response.text();
  } catch (_err) {
    // Benchmark flaw: empty catch block hides failure
  }
  return null;
}
