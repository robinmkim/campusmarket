"use client";
import Link from "next/link";
import { useState } from "react";
import { Field } from "./field";
import { describe, session } from "@/lib/client-api";
import { ApiError } from "@/lib/problem";

type Props = { mode: "login" | "signup"; next: string; onDone?: (path: string) => void };

// A full page load, not a client navigation: it drops anything cached while logged out.
const go = (path: string) => window.location.assign(path);

export function AuthForm({ mode, next, onDone = go }: Props) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  const [errors, setErrors] = useState<Record<string, string>>({});
  const signup = mode === "signup";

  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError(undefined);
    setErrors({});
    try {
      await (signup ? session.signup(form) : session.login(form));
      onDone(next);
    } catch (e) {
      setErrors(e instanceof ApiError ? e.problem.errors : {});
      setError(describe(e));
      setBusy(false);
    }
  }

  const other = `${signup ? "/login" : "/signup"}?next=${encodeURIComponent(next)}`;
  return (
    <form onSubmit={submit} className="stack" noValidate>
      {error && <p role="alert" className="notice-error">{error}</p>}
      <Field label="Campus email" name="email" error={errors.email}
        hint={signup ? "Must end in @campus.example. This demo does not send email." : undefined}>
        {(p) => <input {...p} type="email" autoComplete="email" required />}
      </Field>
      {signup && (
        <Field label="Display name" name="displayName" error={errors.displayName} hint="Other students see this.">
          {(p) => <input {...p} autoComplete="nickname" maxLength={60} required />}
        </Field>
      )}
      <Field label="Password" name="password" error={errors.password} hint={signup ? "At least 10 characters." : undefined}>
        {(p) => <input {...p} type="password" autoComplete={signup ? "new-password" : "current-password"} required />}
      </Field>
      <button className="button primary" disabled={busy}>
        {signup ? (busy ? "Creating account" : "Create account") : busy ? "Logging in" : "Log in"}
      </button>
      <p>
        {signup ? "Already have an account? " : "New here? "}
        <Link href={other}>{signup ? "Log in" : "Create an account"}</Link>
      </p>
    </form>
  );
}
