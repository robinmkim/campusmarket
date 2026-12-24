import Link from "next/link";

export default function NotFound() {
  return (
    <section className="board">
      <div className="blank">
        <h1>Nothing is pinned here</h1>
        <p>The item may have been taken down, or the address is wrong.</p>
        <Link className="button" href="/">See what is for sale</Link>
      </div>
    </section>
  );
}
