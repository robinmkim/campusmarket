/** Line drawings made for this project, in the style of clip art on a photocopied flyer. */
const ART: Record<string, React.ReactNode> = {
  textbooks: (
    <>
      <path d="M18 74h84v14H18zM24 74V60h72v14M30 60V46h62v14" />
      <path d="M18 81h84M24 67h72M30 53h62" strokeWidth="1.5" />
      <path d="M44 46 60 22l28 10-6 14" />
      <path d="m66 30 14 5M62 36l14 5" strokeWidth="2" />
    </>
  ),
  electronics: (
    <>
      <path d="M20 20h80v52H20z" />
      <path d="M28 28h64v36H28z" strokeWidth="2" />
      <path d="M52 72v12M68 72v12M40 88h40" />
      <path d="m36 56 12-14 10 8 14-16 12 12" strokeWidth="2.5" />
    </>
  ),
  furniture: (
    <>
      <path d="M40 18h40v36H40zM36 54h48v10H36z" />
      <path d="M40 64v28M80 64v28M46 64v18M74 64v18" />
      <path d="M50 18v36M60 18v36M70 18v36" strokeWidth="2" />
    </>
  ),
  clothing: (
    <>
      <path d="M44 20 20 34l10 20 10-5v42h40V49l10 5 10-20-24-14c-4 9-28 9-32 0z" />
      <path d="M52 62h16v14H52zM40 84h40" strokeWidth="2" />
    </>
  ),
  bikes: (
    <>
      <circle cx="32" cy="68" r="19" />
      <circle cx="88" cy="68" r="19" />
      <path d="M32 68 48 38h30L58 68zM48 38l10 30M88 68 76 28h10M42 32h14M48 38l-2-6" />
      <circle cx="58" cy="68" r="4" strokeWidth="2" />
    </>
  ),
  kitchen: (
    <>
      <path d="M28 44h64v34c0 6-4 10-10 10H38c-6 0-10-4-10-10zM22 44h76" />
      <path d="M34 44c0-12 52-12 52 0M60 34v-6M18 56h10M92 56h10" />
      <path d="M46 14c-4 5 4 7 0 12M74 14c-4 5 4 7 0 12" strokeWidth="2" />
    </>
  ),
};

export function CategoryArt({ category }: { category: string }) {
  return (
    <svg className="art" viewBox="0 0 120 104" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="4"
      strokeLinejoin="round" strokeLinecap="round">
      {ART[category] ?? <path d="M24 28h72v52H24z" />}
    </svg>
  );
}
