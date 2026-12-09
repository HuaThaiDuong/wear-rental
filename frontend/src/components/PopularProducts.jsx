import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { apiGet } from "../api/client.js";
import { formatVND } from "../utils/format.js";
import Icon from "./Icon.jsx";

function ProductCard({ product: p }) {
  return (
    <Link className="product" to={`/product?id=${encodeURIComponent(p.id)}`}>
      <div className="product__media">
        {p.image ? (
          <img src={p.image} alt={p.name} loading="lazy" />
        ) : (
          <Icon name="i-hanger" size={36} />
        )}
      </div>
      <div className="product__body">
        <h3>{p.name}</h3>
        <span className="product__meta">
          {p.size && `Size ${p.size} · `}Cọc {formatVND(p.deposit)}
        </span>
        <span className="product__stock">{p.availability}</span>
        <div className="price-box">
          <small>{p.rentalPlan}</small>
          <span className="price-box__price">{formatVND(p.price)}</span>
          {p.discountPercent > 0 && (
            <span className="price-box__discount">-{p.discountPercent}%</span>
          )}
        </div>
      </div>
    </Link>
  );
}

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
