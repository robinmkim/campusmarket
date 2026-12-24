import Link from "next/link";

type Props = { page: number; totalPages: number; href: (page: number) => string };

export function Pager({ page, totalPages, href }: Props) {
  if (totalPages <= 1) return null;
  return (
    <nav className="pager" aria-label="Pages">
      {page > 0 ? <Link className="button" href={href(page - 1)}>Previous</Link> : <span />}
      <span>Page {page + 1} of {totalPages}</span>
      {page + 1 < totalPages ? <Link className="button" href={href(page + 1)}>Next</Link> : <span />}
    </nav>
  );
}
