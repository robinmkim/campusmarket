import type { Metadata } from "next";
import Link from "next/link";
import { LiveRefresh } from "@/components/live-refresh";
import { LocalTime } from "@/components/local-time";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Conversation, Page } from "@/lib/types";

export const metadata: Metadata = { title: "Messages" };

export default async function MessagesPage() {
  const me = await requireMe("/messages");
  const { items, totalItems } = await apiGet<Page<Conversation>>("/conversations");
  return (
    <div className="desk wide-desk">
      <LiveRefresh on={["message.created"]} />
      <h1>Messages</h1>
      {items.length === 0 ? (
        <p className="muted">No messages yet. Open an item and choose Message to ask about it. <Link href="/">See what is for sale</Link></p>
      ) : (
        <ul className="slips">
          {items.map((c) => (
            <li key={c.id}>
              <Link href={`/messages/${c.id}`} className="slip" data-paper={c.listing.category}>
                <span>
                  <strong>{c.otherPerson.displayName}</strong> about {c.listing.title}
                  <span className="preview">
                    {c.lastMessage
                      ? `${c.lastMessage.senderId === me.id ? "You: " : ""}${c.lastMessage.body}`
                      : "Nothing sent yet"}
                  </span>
                </span>
                {c.lastMessage && <LocalTime iso={c.lastMessage.createdAt} />}
              </Link>
            </li>
          ))}
        </ul>
      )}
      {totalItems > items.length && <p className="muted">Showing the newest {items.length} of {totalItems}.</p>}
    </div>
  );
}
