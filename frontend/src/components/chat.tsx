"use client";
import { useCallback, useEffect, useRef, useState } from "react";
import { LocalTime } from "./local-time";
import { api, describe } from "@/lib/client-api";
import { useLive, type LiveStatus } from "@/lib/use-live";
import type { Conversation, Message, MessagePage } from "@/lib/types";

/** Combines lists by id. The same message can arrive over WebSocket, from history and as the reply to sending it. */
export function mergeMessages(a: Message[], b: Message[]): Message[] {
  return [...new Map([...a, ...b].map((m) => [m.id, m])).values()].sort((x, y) => x.id - y.id);
}

const STATUS: Record<LiveStatus, string> = {
  connecting: "Connecting",
  live: "Live",
  offline: "Reconnecting. New messages will appear when the connection is back.",
  "logged-out": "Your login ended. Log in again to continue.",
};

type Props = { conversation: Conversation; meId: string; initial: MessagePage };

export function Chat({ conversation, meId, initial }: Props) {
  const [messages, setMessages] = useState(initial.items);
  const [hasEarlier, setHasEarlier] = useState(initial.hasMore);
  const [draft, setDraft] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  const log = useRef<HTMLOListElement>(null);
  const url = `/conversations/${conversation.id}/messages`;

  // How far history is known to be complete. Live messages do not move it: after a dropped connection, a new live
  // message can arrive while older ones are still missing, and fetching "after the newest" would skip those.
  const completeTo = useRef(initial.items.at(-1)?.id ?? 0);

  const catchUp = useCallback(async () => {
    try {
      for (let more = true; more; ) {
        const page = await api.get<MessagePage>(`${url}?after=${completeTo.current}&limit=100`);
        setMessages((old) => mergeMessages(old, page.items));
        completeTo.current = page.items.at(-1)?.id ?? completeTo.current;
        more = page.hasMore;
      }
    } catch (e) {
      setError(describe(e));
    }
  }, [url]);

  const status = useLive((event) => {
    if (event.type === "message.created" && event.data.conversationId === conversation.id) {
      setMessages((old) => mergeMessages(old, [event.data]));
    }
  }, catchUp);

  const newest = messages.at(-1)?.id;
  useEffect(() => {
    log.current?.scrollTo({ top: log.current.scrollHeight });
  }, [newest]);

  async function loadEarlier() {
    try {
      const page = await api.get<MessagePage>(`${url}?before=${messages[0]!.id}`);
      setMessages((old) => mergeMessages(old, page.items));
      setHasEarlier(page.hasMore);
    } catch (e) {
      setError(describe(e));
    }
  }

  async function send(event: React.FormEvent) {
    event.preventDefault();
    if (!draft.trim() || busy) return;
    setBusy(true);
    setError(undefined);
    try {
      const sent = await api.post<Message>(url, { body: draft });
      setMessages((old) => mergeMessages(old, [sent]));
      setDraft("");
    } catch (e) {
      setError(describe(e)); // the draft stays in the box
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="chat" aria-label={`Messages with ${conversation.otherPerson.displayName}`}>
      <p className="chat-status" data-status={status} role="status">{STATUS[status]}</p>
      {hasEarlier && <button type="button" className="button" onClick={loadEarlier}>Show earlier messages</button>}
      <ol className="chat-log" ref={log} aria-live="polite" tabIndex={0} aria-label="Message history">
        {messages.length === 0 && (
          <li className="chat-empty">
            Nothing here yet. Ask {conversation.otherPerson.displayName} when and where to meet.
          </li>
        )}
        {messages.map((m) => (
          <li key={m.id} className="bubble" data-mine={m.senderId === meId}>
            <span className="sr-only">{m.senderId === meId ? "You" : conversation.otherPerson.displayName}: </span>
            <p>{m.body}</p>
            <LocalTime iso={m.createdAt} />
          </li>
        ))}
      </ol>
      {error && <p role="alert" className="notice-error">{error}</p>}
      <form onSubmit={send} className="chat-form">
        <label htmlFor="draft" className="sr-only">Message</label>
        <input id="draft" value={draft} maxLength={2000} autoComplete="off" onChange={(e) => setDraft(e.target.value)}
          placeholder={`Write to ${conversation.otherPerson.displayName}`} />
        <button className="button primary" disabled={busy || !draft.trim()}>Send</button>
      </form>
    </section>
  );
}
