import { useEffect, useRef, useState } from "react";
import "../../styles/products-filters.css";

// Khung lọc (products-6 mục 3). Màn ≥ 768px: cột trái bình thường.
// Màn < 768px: nút "Bộ lọc (n)" mở khung phủ toàn màn hình. Hai trạng thái do một media query trong CSS quyết định.
export default function FilterDrawer({ activeCount = 0, resultCount = 0, children }) {
  const [open, setOpen] = useState(false);
  const toggleRef = useRef(null);
  const closeRef = useRef(null);

  useEffect(() => {
    if (!open) return;
    const onKey = (e) => e.key === "Escape" && setOpen(false);
    document.addEventListener("keydown", onKey);
    // Class chỉ khóa cuộn trong media query màn hẹp, nên xoay ngang sang màn rộng khi đang mở cũng không kẹt trang
    document.body.classList.add("filter-drawer-open");
    closeRef.current?.focus();
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.classList.remove("filter-drawer-open");
      toggleRef.current?.focus();
    };
  }, [open]);

  return (
    <div className="filter-drawer">
      <button
        type="button"
        ref={toggleRef}
        className="filter-drawer__toggle"
        aria-expanded={open}
        onClick={() => setOpen(true)}
      >
        Bộ lọc{activeCount > 0 && ` (${activeCount})`}
      </button>

      <aside
        className={`filter-drawer__panel${open ? " is-open" : ""}`}
        aria-label="Bộ lọc"
        role={open ? "dialog" : undefined}
        aria-modal={open || undefined}
      >
        <div className="filter-drawer__head">
          <h2>Bộ lọc</h2>
          <button type="button" ref={closeRef} aria-label="Đóng bộ lọc" onClick={() => setOpen(false)}>
            ×
          </button>
        </div>
        <div className="filter-drawer__body">{children}</div>
        <div className="filter-drawer__foot">
          <button type="button" onClick={() => setOpen(false)}>
            Xem {resultCount} kết quả
          </button>
        </div>
      </aside>
    </div>
  );
}
