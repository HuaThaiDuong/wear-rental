import { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../../api/client.js";
import "../../styles/forms.css";
import "../../styles/info.css";

const STEPS = [
  { title: "Chọn đồ", desc: "Lọc theo dịp, size, giá và xem chi tiết từng bộ." },
  { title: "Chọn ngày & đặt cọc", desc: "Chọn ngày nhận, ngày trả rồi đặt cọc để giữ đồ." },
  { title: "Nhận đồ", desc: "Nhận đồ đã giặt sạch tại cửa hàng đúng ngày hẹn." },
  { title: "Trả đồ, nhận lại cọc", desc: "Trả đồ đúng hẹn, cửa hàng kiểm tra rồi hoàn cọc." },
];

// Danh sách cửa hàng: đang tải / lỗi + Thử lại / rỗng / thẻ
function StoreList() {
  const [stores, setStores] = useState(null); // null = đang tải
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setStores(null);
    setError("");
    try {
      setStores(await api.get("/stores"));
    } catch (err) {
      setError(err?.message || "Không tải được danh sách cửa hàng");
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  if (error) {
    return (
      <div className="info-error">
        <div className="form-alert" role="alert">
          Không tải được danh sách cửa hàng: {error}
        </div>
        <button className="info-btn" type="button" onClick={load}>
          Thử lại
        </button>
      </div>
    );
  }
  if (stores === null) return <p className="info-muted">Đang tải danh sách cửa hàng...</p>;
  if (stores.length === 0) return <p className="info-muted">Chưa có cửa hàng nào.</p>;

  return (
    <div className="info-grid">
      {stores.map((s) => (
        <article className="info-card" key={s.id}>
          <h3>{s.name}</h3>
          <p>{[s.address, s.city].filter(Boolean).join(", ")}</p>
          {s.openingHours && <p className="info-muted">Giờ mở cửa: {s.openingHours}</p>}
          {s.phone && (
            <p className="info-muted">
              Điện thoại: <a href={`tel:${s.phone}`}>{s.phone}</a>
            </p>
          )}
          {s.mapUrl && (
            <a className="flow-link" href={s.mapUrl} target="_blank" rel="noreferrer">
              Xem bản đồ
            </a>
          )}
        </article>
      ))}
    </div>
  );
}

export default function AboutPage() {
  return (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">VỀ RENTWEAR</span>
        <h1>Thuê đồ đẹp cho mọi dịp quan trọng</h1>
        <p>
          RentWear cho thuê trang phục cưới, dạ hội, áo dài và cosplay với nhiều mẫu, nhiều size, đặt online và
          nhận tại cửa hàng gần bạn.
        </p>
        <p>Mọi bộ đồ đều được giặt sạch, kiểm tra kỹ trước mỗi lần thuê.</p>
      </div>

      <section className="info-section">
        <h2 className="info-title">4 bước thuê đồ</h2>
        <ol className="info-steps">
          {STEPS.map((step, i) => (
            <li className="info-card" key={step.title}>
              <span className="info-step-num">{i + 1}</span>
              <h3>{step.title}</h3>
              <p>{step.desc}</p>
            </li>
          ))}
        </ol>
      </section>

      <section className="info-section">
        <h2 className="info-title">Hệ thống cửa hàng</h2>
        <StoreList />
      </section>

      <p className="info-links">
        Xem thêm: <Link to="/faq">Câu hỏi thường gặp</Link> · <Link to="/policy">Chính sách thuê &amp; cọc</Link>
      </p>
    </main>
  );
}
