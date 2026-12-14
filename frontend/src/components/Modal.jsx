import { useEffect, useId, useRef } from "react";
import { createPortal } from "react-dom";
import "../styles/rental.css";

// <Modal open={open} title="Hủy đơn" onClose={...} footer={<>...nút...</>}>nội dung</Modal>
// Esc hoặc bấm nền để đóng, khóa cuộn trang khi mở, focus vào hộp khi mở, đóng thì trả focus về chỗ cũ.
export default function Modal({ open, title, onClose, footer, children }) {
  const titleId = useId();
  const boxRef = useRef(null);
  // onClose để trong ref: cha truyền hàm mới mỗi lần render mà effect không chạy lại (không cướp focus khỏi ô đang gõ)
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  useEffect(() => {
    if (!open) return;
    const prevFocus = document.activeElement;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    boxRef.current?.focus();

    const onKey = (e) => {
      if (e.key === "Escape") onCloseRef.current?.();
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = prevOverflow;
      prevFocus?.focus?.();
    };
  }, [open]);

  if (!open) return null;

  return createPortal(
    <div
      className="modal-backdrop"
      // mousedown thay vì click: kéo bôi chữ từ trong hộp ra nền không làm đóng hộp
      onMouseDown={(e) => e.target === e.currentTarget && onCloseRef.current?.()}
    >
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby={titleId} tabIndex={-1} ref={boxRef}>
        <div className="modal__head">
          <h2 className="modal__title" id={titleId}>
            {title}
          </h2>
          <button type="button" className="modal__close" aria-label="Đóng" onClick={() => onCloseRef.current?.()}>
            ×
          </button>
        </div>
        <div className="modal__body">{children}</div>
        {footer && <div className="modal__foot">{footer}</div>}
      </div>
    </div>,
    document.body
  );
}
