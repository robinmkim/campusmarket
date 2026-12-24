import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Chat } from "@/components/chat";
import { LiveRefresh } from "@/components/live-refresh";
import type { Message } from "@/lib/types";
import { conversation, message, mockFetch } from "./fixtures";

const router = { push: jest.fn(), refresh: jest.fn() };
jest.mock("next/navigation", () => ({ useRouter: () => router }));

class FakeSocket {
  static all: FakeSocket[] = [];
  onclose?: (() => void) | null;
  onmessage?: (frame: { data: string }) => void;
  closed = false;
  constructor(readonly url: string) { FakeSocket.all.push(this); }
  close() { this.closed = true; }
  ready() { this.onmessage?.({ data: '{"type":"ready"}' }); }
  receive(m: Message) { this.onmessage?.({ data: JSON.stringify({ type: "message.created", data: m }) }); }
}
const latest = () => FakeSocket.all.at(-1)!;

/** A server whose history the tests can add to. */
let history: Message[];
const serve = () => mockFetch((method, url, body) => {
  if (url === "/api/live") return { body: { url: "ws://live.test/ws", ticket: `t${FakeSocket.all.length + 1}` } };
  if (method === "POST") {
    const sent = message(history.length + 1, (body as { body: string }).body, "me");
    history.push(sent);
    return { status: 201, body: sent };
  }
  const params = new URL(url, "http://x").searchParams;
  if (params.has("before")) return { body: { items: history.filter((m) => m.id < Number(params.get("before"))), hasMore: false } };
  const after = history.filter((m) => m.id > Number(params.get("after")));
  return { body: { items: after.slice(0, 2), hasMore: after.length > 2 } }; // small pages, to exercise paging
});

const shown = () => within(screen.getByRole("list", { name: "Message history" })).getAllByRole("listitem")
  .map((li) => li.querySelector("p")?.textContent);

beforeEach(() => {
  jest.useFakeTimers();
  jest.clearAllMocks();
  FakeSocket.all = [];
  global.WebSocket = FakeSocket as unknown as typeof WebSocket;
  Element.prototype.scrollTo = jest.fn();
  history = [message(1), message(2)];
});
afterEach(() => jest.useRealTimers());

async function open(initial = { items: [message(1), message(2)], hasMore: false }) {
  const calls = serve();
  const view = render(<Chat conversation={conversation} meId="me" initial={initial} />);
  await act(async () => {});
  await act(async () => latest().ready());
  return { ...view, calls };
}

test("an open socket is not trusted until the server says it is ready", async () => {
  const calls = serve();
  render(<Chat conversation={conversation} meId="me" initial={{ items: [], hasMore: false }} />);
  await act(async () => {});
  expect(screen.getByRole("status")).toHaveTextContent("Connecting");
  expect(calls.filter((c) => c.url.includes("after="))).toHaveLength(0);
  await act(async () => latest().ready());
  expect(screen.getByRole("status")).toHaveTextContent("Live");
  expect(shown()).toEqual(["m1", "m2"]);
});

test("connects with a ticket and shows messages as they arrive, once each", async () => {
  await open();
  expect(latest().url).toBe("ws://live.test/ws?ticket=t1");
  expect(screen.getByRole("status")).toHaveTextContent("Live");
  act(() => { latest().receive(message(3)); latest().receive(message(3)); });
  act(() => latest().receive({ ...message(9, "someone else's"), conversationId: "other" }));
  expect(shown()).toEqual(["m1", "m2", "m3"]);
});

test("after a dropped connection it fetches everything it missed, even behind newer live messages", async () => {
  await open();
  act(() => latest().onclose?.());
  expect(screen.getByRole("status")).toHaveTextContent("Reconnecting");
  history.push(message(3), message(4), message(5), message(6)); // sent while we were away
  await act(async () => jest.advanceTimersByTimeAsync(1000));
  expect(FakeSocket.all).toHaveLength(2);
  expect(latest().url).toContain("ticket=t2"); // tickets are single use
  act(() => latest().receive(message(6))); // a live message beats the history request
  await act(async () => latest().ready());
  expect(shown()).toEqual(["m1", "m2", "m3", "m4", "m5", "m6"]);
});

test("sending clears the box and does not duplicate the live copy", async () => {
  const user = userEvent.setup({ advanceTimers: jest.advanceTimersByTime });
  await open();
  expect(screen.getByRole("button", { name: "Send" })).toBeDisabled();
  await user.type(screen.getByLabelText("Message"), "Hello{Enter}");
  act(() => latest().receive(message(3, "Hello", "me")));
  expect(shown()).toEqual(["m1", "m2", "Hello"]);
  expect(screen.getByLabelText("Message")).toHaveValue("");
});

test("a failed send keeps the draft", async () => {
  const user = userEvent.setup({ advanceTimers: jest.advanceTimersByTime });
  await open();
  mockFetch(() => ({ status: 502, body: { detail: "CampusMarket is not responding." } }));
  await user.type(screen.getByLabelText("Message"), "Important{Enter}");
  expect(await screen.findByRole("alert")).toHaveTextContent("not responding");
  expect(screen.getByLabelText("Message")).toHaveValue("Important");
});

test("message text is shown as text, never as HTML", async () => {
  await open({ items: [message(1, "<img src=x onerror=alert(1)>")], hasMore: false });
  expect(screen.getByText("<img src=x onerror=alert(1)>")).toBeInTheDocument();
  expect(document.querySelector("img")).toBeNull();
});

test("loads earlier messages on request", async () => {
  const user = userEvent.setup({ advanceTimers: jest.advanceTimersByTime });
  await open({ items: [message(2)], hasMore: true });
  await user.click(screen.getByRole("button", { name: "Show earlier messages" }));
  await waitFor(() => expect(shown()).toEqual(["m1", "m2"]));
  expect(screen.queryByRole("button", { name: "Show earlier messages" })).not.toBeInTheDocument();
});

test("stops retrying once the login has ended", async () => {
  mockFetch(() => ({ status: 401, body: { code: "unauthenticated" } }));
  render(<Chat conversation={conversation} meId="me" initial={{ items: [], hasMore: false }} />);
  await act(async () => jest.advanceTimersByTimeAsync(60_000));
  expect(screen.getByRole("status")).toHaveTextContent("Your login ended");
  expect(fetch).toHaveBeenCalledTimes(1);
  expect(screen.getByText(/Nothing here yet/)).toBeInTheDocument();
});

test("leaving the page closes the socket and does not reconnect", async () => {
  const { unmount } = await open();
  const socket = latest();
  unmount();
  expect(socket.closed).toBe(true);
  await act(async () => jest.advanceTimersByTimeAsync(60_000));
  expect(FakeSocket.all).toHaveLength(1);
});

test("LiveRefresh reloads on connect and for the events it was asked about", async () => {
  serve();
  render(<LiveRefresh on={["offer.changed"]} />);
  await act(async () => {});
  act(() => latest().ready());
  expect(router.refresh).toHaveBeenCalledTimes(1);
  act(() => latest().receive(message(1)));
  expect(router.refresh).toHaveBeenCalledTimes(1);
  act(() => latest().onmessage?.({ data: JSON.stringify({ type: "offer.changed", data: {} }) }));
  expect(router.refresh).toHaveBeenCalledTimes(2);
});
