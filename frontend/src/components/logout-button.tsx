"use client";
import { useState } from "react";
import { session } from "@/lib/client-api";

// eslint-disable-next-line @next/next/no-location-assign-relative-destination -- a full load drops cached private pages
const reloadHome = () => window.location.assign("/");

export function LogoutButton({ onDone = reloadHome }: { onDone?: () => void }) {
  const [failed, setFailed] = useState(false);
  return (
    <button type="button" className="link-button"
      onClick={() => session.logout().then(onDone, () => setFailed(true))}>
      {failed ? "Still logged in. Try again" : "Log out"}
    </button>
  );
}
