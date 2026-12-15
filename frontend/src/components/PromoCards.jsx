import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../api/client.js";
import { formatPolicyValue } from "../utils/catalog.js";

export default function PromoCards() {
  const [cancelPolicy, setCancelPolicy] = useState(null);

  useEffect(() => {
    let cancelled = false;
    api
      .get("/policies")
      .then((list) => {
        if (cancelled || !Array.isArray(list)) return;
        setCancelPolicy(list.find((p) => p.code === "FREE_CANCEL_HOURS") ?? null);
      })
      .catch(() => {
        if (!cancelled) setCancelPolicy(null);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <section aria-label="Bộ sưu tập và ưu đãi">
      <div className="grid-4">
        <a className="promo promo--dark" href="collection.html?slug=mua-cuoi-2026">
          <span className="promo__tag">Bộ sưu tập</span>
          <h3>Mùa cưới<br />2026</h3>
        </a>
        <a className="promo promo--yellow" href="collection.html?slug=ao-dai-tet">
          <span className="promo__tag">Đặt sớm giữ size</span>
          <h3>Áo dài Tết</h3>
        </a>
        {cancelPolicy && (
          <Link className="promo promo--mint" to="/policy">
            <span className="promo__tag">Chính sách</span>
            <h3>
              Hủy miễn phí<br />trước {formatPolicyValue(cancelPolicy)}
            </h3>
          </Link>
        )}
        <a className="promo promo--white" href="delivery.html">
          <span className="promo__tag">Tiện lợi</span>
          <h3>Giao &amp; nhận<br />đồ tận nơi</h3>
        </a>
      </div>
    </section>
  );
}
