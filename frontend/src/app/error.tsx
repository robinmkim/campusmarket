"use client";
import { useRouter } from "next/navigation";
import { startTransition } from "react";

export default function ErrorPage({ reset }: { error: Error; reset: () => void }) {
  const router = useRouter();
  return (
    <section className="board">
      <div className="blank" role="alert">
        <h1>This page did not load</h1>
        <p>The marketplace server is not answering. Your account and listings are not affected.</p>
        <button type="button" className="button" onClick={() => startTransition(() => { router.refresh(); reset(); })}>
          Try again
        </button>
      </div>
    </section>
  );
}
