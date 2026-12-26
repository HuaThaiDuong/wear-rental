import { Link } from "react-router-dom";
import { formatVND } from "../utils/format.js";
import { toQuery } from "../utils/query.js";
import Icon from "./Icon.jsx";
import HeartButton from "./HeartButton.jsx";
import "../styles/product-card.css";

// Thẻ sản phẩm dùng chung (Home, /products). product là ProductCardDto (contract products mục 2).
// linkParams: tham số gắn thêm vào link, vd { start, end }; giá trị rỗng thì bỏ.
// hideStock: ẩn "Còn N bộ" / "Hết hôm nay · đặt trước được" / "Tạm hết", vì nhãn này là tình trạng hiện tại, không phải của ngày đang tìm
export default function ProductCard({ product: p, linkParams = {}, hideStock = false }) {
  return (
    <Link className="product" to={`/products/${encodeURIComponent(p.slug)}${toQuery(linkParams)}`}>
      <div className="product__media">
        {p.image ? (
          <img src={p.image} alt={p.name} loading="lazy" />
        ) : (
          <Icon name="i-hanger" size={36} />
        )}
        <HeartButton productId={p.id} productName={p.name} />
      </div>
      <div className="product__body">
        <h3>{p.name}</h3>
        <span className="product__meta">
          {p.size && `Size ${p.size} · `}Cọc {formatVND(p.deposit)}
        </span>
        {!hideStock && (
          <span className={`product__stock${p.availableCount === 0 ? " product__stock--out" : ""}`}>{p.availability}</span>
        )}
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
