import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Chat } from "@/components/chat";
import { LISTING_STATUS } from "@/lib/labels";
import { formatPrice } from "@/lib/money";
import { ApiError } from "@/lib/problem";
import { apiGet, requireMe } from "@/lib/server-api";
import type { Conversation, MessagePage } from "@/lib/types";

export const metadata: Metadata = { title: "Conversation" };

export default async function ConversationPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const me = await requireMe(`/messages/${id}`);
  const path = `/conversations/${encodeURIComponent(id)}`;
  const [conversation, messages] = await Promise.all([
    apiGet<Conversation>(path),
    apiGet<MessagePage>(`${path}/messages`),
  ]).catch((e: unknown) => {
    if (e instanceof ApiError && [400, 404].includes(e.problem.status)) notFound();
    throw e;
  });
  const { listing, otherPerson } = conversation;
  return (
    <div className="desk wide-desk">
      <p><Link href="/messages">All messages</Link></p>
      <h1>{otherPerson.displayName}</h1>
      <p className="about" data-paper={listing.category}>
        <Link href={`/listings/${listing.id}`}>{listing.title}</Link>{" "}
        {formatPrice(listing.priceCents)}, {LISTING_STATUS[listing.status].toLowerCase()}
      </p>
      <Chat conversation={conversation} meId={me.id} initial={messages} />
    </div>
  );
}
