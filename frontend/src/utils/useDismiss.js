import { useEffect } from "react";

// Đóng popup (setOpen(false)) khi bấm ra ngoài ref hoặc nhấn phím Escape
export default function useDismiss(open, ref, setOpen) {
  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event) => {
      if (ref.current && !ref.current.contains(event.target)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event) => {
      if (event.key === "Escape") {
        setOpen(false);
      }
    };

    document.addEventListener("mousedown", handleMouseDown);
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("mousedown", handleMouseDown);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [open, ref, setOpen]);
}
