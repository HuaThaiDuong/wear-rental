// Số trang cần hiện: trang đầu, trang cuối, trang hiện tại ± 1; chỗ hở thành "…"
function pageList(page, totalPages) {
  const pages = [];
  for (let n = 1; n <= totalPages; n++) {
    if (n === 1 || n === totalPages || Math.abs(n - page) <= 1) {
      if (pages.length && n - pages[pages.length - 1] > 1) pages.push("…");
      pages.push(n);
    }
  }
  return pages;
}

const STYLE = `
.pager { display: flex; flex-wrap: wrap; justify-content: center; align-items: center; gap: 6px; margin: 24px 0; }
.pager button { min-width: 36px; height: 36px; padding: 0 10px; border: 1px solid var(--border, #e6e8e3);
  border-radius: 8px; background: var(--surface, #fff); color: var(--text, #1d211c); font: inherit; cursor: pointer; }
.pager button:hover:not(:disabled) { border-color: var(--green-700, #40813d); }
.pager button[aria-current="page"] { background: var(--green-700, #40813d); border-color: var(--green-700, #40813d); color: #fff; }
.pager button:disabled { opacity: .4; cursor: default; }
.pager span { min-width: 20px; text-align: center; color: var(--muted, #5f655d); }
`;

// Chỉ báo onChange(page); không tự đổi URL. page bắt đầu từ 1.
export default function Pagination({ page, totalPages, onChange }) {
  if (!totalPages || totalPages <= 1) return null;

  return (
    <nav className="pager" aria-label="Phân trang">
      <style>{STYLE}</style>
      <button type="button" aria-label="Trang trước" disabled={page <= 1} onClick={() => onChange(page - 1)}>
        ‹
      </button>
      {pageList(page, totalPages).map((n, i) =>
        n === "…" ? (
          <span key={`gap-${i}`} aria-hidden="true">…</span>
        ) : (
          <button
            type="button"
            key={n}
            aria-current={n === page ? "page" : undefined}
            onClick={() => n !== page && onChange(n)}
          >
            {n}
          </button>
        ),
      )}
      <button type="button" aria-label="Trang sau" disabled={page >= totalPages} onClick={() => onChange(page + 1)}>
        ›
      </button>
    </nav>
  );
}
