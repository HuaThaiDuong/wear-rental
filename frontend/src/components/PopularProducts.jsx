import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { apiGet } from "../api/client.js";
import Icon from "./Icon.jsx";
import ProductCard from "./ProductCard.jsx";

export default function PopularProducts() {
  const [products, setProducts] = useState(null); // null = đang tải
  const [error, setError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    apiGet("/products?sort=popular&limit=8")
      .then((data) => { if (!cancelled) setProducts(data ?? []); })
      .catch((err) => {
        if (cancelled) return;
        console.error(err);
        setError(err);
      });
    return () => { cancelled = true; };
  }, []);

  let content;
  if (error) {
    content = <p className="status-text">Không tải được sản phẩm. Vui lòng thử lại sau.</p>;
  } else if (products === null) {
    content = <p className="status-text">Đang tải sản phẩm...</p>;
  } else if (products.length === 0) {
    content = <p className="status-text">Chưa có sản phẩm nào.</p>;
  } else {
    content = (
      <div className="grid-4 products">
        {products.map((p) => (
          <ProductCard key={p.id} product={p} />
        ))}
      </div>
    );
  }

  return (
    <section>
      <div className="section-head">
        <h2>Đang được thuê nhiều</h2>
        <Link className="pill" to="/products?sort=popular">
          Xem tất cả
          <Icon name="i-chevron-right" size={13} />
        </Link>
      </div>
      {content}
    </section>
  );
}
