import type { Metadata } from "next";
import Link from "next/link";
import "@fontsource-variable/archivo/wdth.css";
import "./globals.css";
import { LogoutButton } from "@/components/logout-button";
import { getMe } from "@/lib/server-api";

export const metadata: Metadata = {
  title: { default: "CampusMarket", template: "%s | CampusMarket" },
  description: "Buy and sell used things with other students. A demo with made-up people and items.",
};

export const dynamic = "force-dynamic"; // every page shows who is logged in, and the CSP nonce is per request

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  // If the API is down, the page below explains it. The header should not fail as well.
  const me = await getMe().catch(() => null);
  return (
    <html lang="en">
      <body>
        <a className="skip" href="#main">Skip to content</a>
        <header className="top">
          <Link href="/" className="wordmark">CampusMarket</Link>
          <nav aria-label="Main">
            {me ? (
              <>
                <Link href="/saved">Saved</Link>
                <Link href="/selling">Selling</Link>
                <Link href="/offers">Offers</Link>
                <Link href="/messages">Messages</Link>
                <Link href="/listings/new" className="button primary">Post an item</Link>
                <span className="who">{me.displayName}</span>
                <LogoutButton />
              </>
            ) : (
              <>
                <Link href="/login">Log in</Link>
                <Link href="/signup" className="button primary">Create account</Link>
              </>
            )}
          </nav>
        </header>
        <main id="main">{children}</main>
        <footer className="bottom">A learning project. The people and items are made up, and nothing here is for sale.</footer>
      </body>
    </html>
  );
}
