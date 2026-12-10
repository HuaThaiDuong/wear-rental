import { Link } from "react-router-dom";
import { formatVND } from "../utils/format.js";
import Icon from "./Icon.jsx";

// Thẻ sản phẩm dùng chung (Home, /products). product là ProductCardDto (contract products mục 2)
export default function ProductCard({ product: p }) {
  return (
    <Link className="product" to={`/products/${encodeURIComponent(p.slug)}`}>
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
