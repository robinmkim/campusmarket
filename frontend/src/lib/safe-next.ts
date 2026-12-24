/** Where to go after login. Only paths on this site: anything else could send people to a look-alike page. */
export function safeNext(value: string | string[] | null | undefined): string {
  if (typeof value !== "string" || !value.startsWith("/")) return "/";
  // Browsers read "//host" and "/\host" as another site. Resolving the URL catches those and odd encodings alike.
  const url = new URL(value, "http://this.site");
  return url.origin === "http://this.site" ? url.pathname + url.search : "/";
}
