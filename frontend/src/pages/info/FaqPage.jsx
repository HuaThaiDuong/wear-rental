import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../../api/client.js";
import { formatPolicyValue } from "../../utils/catalog.js";
import { FAQ_ITEMS } from "./faqContent.js";
import "../../styles/info.css";

export default function FaqPage() {
  // Map code → PolicyDto. null = đang tải, {} = lỗi (các số sẽ thay bằng chữ)
  const [policies, setPolicies] = useState(null);

  useEffect(() => {
    let cancelled = false;
    api
      .get("/policies")
      .then((list) => {
        if (!cancelled) setPolicies(Object.fromEntries(list.map((p) => [p.code, p])));
      })
      .catch(() => {
        if (!cancelled) setPolicies({});
      });
    return () => {
      cancelled = true;
    };
  }, []);

  // Có chỗ nào phải dùng chữ thay cho số không (để hiện dòng ghi chú)
  let usedFallback = false;

  // Hiện giá trị chính sách; thiếu/lỗi → "theo chính sách thuê"
  const v = (code) => {
    if (policies === null) return "...";
    const p = policies[code];
    if (p) return formatPolicyValue(p);
    usedFallback = true;
    return "theo chính sách thuê";
  };

  // Tính câu trả lời trước để biết có cần dòng ghi chú không
  const faqs = FAQ_ITEMS.map((item) => ({ q: item.question, a: item.answer(v) }));

  return (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">HỖ TRỢ</span>
        <h1>Câu hỏi thường gặp</h1>
        <p>Những điều bạn hay thắc mắc khi thuê đồ tại RentWear.</p>
      </div>

      <div className="info-faq">
        {/* Nội dung nằm ở faqContent.js (Thế Anh) */}
        {faqs.map((item) => (
          <details className="info-faq-item" key={item.q}>
            <summary>{item.q}</summary>
            <p>{item.a}</p>
          </details>
        ))}
      </div>

      {/* Ghi chú khi /policies lỗi hoặc thiếu code */}
      {usedFallback && (
        <p className="info-links" role="status">
          Không tải được số liệu chính sách, xem chi tiết tại <Link to="/policy">Chính sách thuê</Link>.
        </p>
      )}

      <p className="info-links">
        Chưa thấy câu trả lời? Xem <Link to="/policy">Chính sách thuê</Link>
      </p>
    </main>
  );
}
