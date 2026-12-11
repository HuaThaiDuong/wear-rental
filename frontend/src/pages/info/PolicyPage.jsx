import { useCallback, useEffect, useState } from "react";
import { api } from "../../api/client.js";
import { formatPolicyValue } from "../../utils/catalog.js";
import "../../styles/forms.css";
import "../../styles/info.css";

// Lưới chính sách lấy từ API, giữ đúng thứ tự API trả
function PolicyGrid() {
  const [policies, setPolicies] = useState(null); // null = đang tải
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setPolicies(null);
    setError("");
    try {
      setPolicies(await api.get("/policies"));
    } catch (err) {
      setError(err?.message || "Không tải được chính sách");
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  if (error) {
    return (
      <div className="info-error">
        <div className="form-alert" role="alert">
          Không tải được chính sách: {error}
        </div>
        <button className="info-btn" type="button" onClick={load}>
          Thử lại
        </button>
      </div>
    );
  }
  if (policies === null) return <p className="info-muted">Đang tải chính sách...</p>;

  return (
    <div className="info-grid">
      {policies.map((p) => (
        <article className="info-card" key={p.code}>
          <h3>{p.name}</h3>
          <p className="info-value">{formatPolicyValue(p)}</p>
          {p.description && <p className="info-muted">{p.description}</p>}
        </article>
      ))}
    </div>
  );
}

export default function PolicyPage() {
  return (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">CHÍNH SÁCH</span>
        <h1>Chính sách thuê &amp; cọc</h1>
        <p>Các quy định áp dụng cho mọi đơn thuê tại RentWear.</p>
      </div>

      <section className="info-section">
        <PolicyGrid />
      </section>

      {/* Phần chữ cố định, luôn hiện kể cả khi API lỗi */}
      <section className="info-section info-text">
        <article className="flow-card">
          <h2 className="info-title">Đặt cọc</h2>
          <p>
            Mức cọc tính theo từng sản phẩm và hiện trên trang sản phẩm. Tiền cọc được hoàn lại sau khi cửa hàng
            kiểm tra đồ bạn trả.
          </p>
        </article>
        <article className="flow-card">
          <h2 className="info-title">Hư hỏng &amp; mất đồ</h2>
          <p>
            Cửa hàng kiểm tra đồ khi nhận lại. Chi phí sửa chữa hoặc đền bù (nếu có) được trừ vào tiền cọc. Trường
            hợp mất đồ, bạn đền theo giá trị của bộ đồ.
          </p>
        </article>
        <article className="flow-card">
          <h2 className="info-title">Vệ sinh</h2>
          <p>
            Đồ đã được giặt sạch trước khi giao, bạn không cần giặt khi trả. Vết bẩn khó tẩy sẽ được tính phí vệ
            sinh.
          </p>
        </article>
      </section>
    </main>
  );
}
