"use client";
import { useEffect, useRef, useState } from "react";
import { isLoggedOut, liveTicket } from "./client-api";
import type { LiveEvent } from "./types";

export type LiveStatus = "connecting" | "live" | "offline" | "logged-out";

/** 1s, 2s, 4s ... up to 30s, plus jitter so that clients do not all return at once after a server restart. */
export const retryDelay = (attempt: number, random = Math.random()) =>
  Math.min(1000 * 2 ** attempt, 30_000) * (0.5 + random / 2);

/**
 * Keeps one WebSocket open. Live events are best effort: anything sent while disconnected is gone, so onConnected
 * runs after every connect, including the first, for the caller to fetch what it missed.
 *
 * "Connected" means the server's "ready" frame, not onopen. The socket opens a moment before the server has
 * registered it, and history fetched in that moment could miss a message that was also not delivered live.
 */
export function useLive(onEvent: (event: LiveEvent) => void, onConnected: () => void): LiveStatus {
  const [status, setStatus] = useState<LiveStatus>("connecting");
  const handlers = useRef({ onEvent, onConnected });
  useEffect(() => {
    handlers.current = { onEvent, onConnected };
  });

  useEffect(() => {
    let stopped = false;
    let attempt = 0;
    let socket: WebSocket | undefined;
    let timer: ReturnType<typeof setTimeout> | undefined;

    const retry = () => {
      if (stopped) return;
      setStatus("offline");
      timer = setTimeout(connect, retryDelay(attempt++));
    };

    async function connect() {
      try {
        const { url, ticket } = await liveTicket(); // single use, so each attempt needs its own
        if (stopped) return;
        socket = new WebSocket(`${url}?ticket=${encodeURIComponent(ticket)}`);
      } catch (error) {
        if (stopped) return;
        if (isLoggedOut(error)) setStatus("logged-out");
        else retry();
        return;
      }
      socket.onmessage = (frame) => {
        const event = JSON.parse(String(frame.data)) as LiveEvent;
        if (event.type !== "ready") return handlers.current.onEvent(event);
        attempt = 0;
        setStatus("live");
        handlers.current.onConnected();
      };
      socket.onclose = retry;
    }

    void connect();
    return () => {
      stopped = true;
      clearTimeout(timer);
      if (socket) socket.onclose = null;
      socket?.close();
    };
  }, []);

  return status;
}
