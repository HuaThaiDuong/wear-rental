import { useState } from "react";
import { api } from "../api/client.js";

// Nút tải file có đăng nhập. path: đường dẫn API, filename: tên file lưu về máy
export default function DownloadButton({ path, filename, className, children, disabled = false }) {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const handleClick = async () => {
    if (loading) return;
    setError("");
    setLoading(true);
    try {
      await api.download(path, filename);
    } catch (err) {
      setError(err?.message || "Không tải được file");
    } finally {
      setLoading(false);
    }
  };

  return (
    <span className="download-button">
      <button type="button" className={className} disabled={disabled || loading} onClick={handleClick}>
        {loading ? "Đang tạo file..." : children}
      </button>
      {error && <span className="field-error" role="alert">{error}</span>}
    </span>
  );
}
