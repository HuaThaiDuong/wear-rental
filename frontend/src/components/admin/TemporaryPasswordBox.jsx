import { useRef, useState } from "react";

// Hiển thị mật khẩu tạm một lần, không lưu vào storage/URL/console
export default function TemporaryPasswordBox({ password }) {
  const [copied, setCopied] = useState(false);
  const codeRef = useRef(null);

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(password);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Trình duyệt chặn clipboard → bôi đen sẵn để người dùng Ctrl+C
      const el = codeRef.current;
      if (el && window.getSelection) {
        const range = document.createRange();
        range.selectNodeContents(el);
        const sel = window.getSelection();
        sel.removeAllRanges();
        sel.addRange(range);
      }
    }
  }

  return (
    <div className="acc-temp-box">
      <div className="acc-temp-row">
        <code ref={codeRef} className="acc-temp-code">
          {password}
        </code>
        <button type="button" className="rental-btn" onClick={handleCopy}>
          {copied ? "Đã sao chép" : "Sao chép"}
        </button>
      </div>
      <p className="acc-temp-warn">
        Chỉ hiện một lần, hãy gửi riêng cho nhân viên. Đóng hộp này sẽ không xem lại được.
      </p>
    </div>
  );
}
