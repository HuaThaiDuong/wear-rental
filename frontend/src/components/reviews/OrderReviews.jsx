import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../../api/client.js";
import Stars from "../Stars.jsx";
import ReviewModal from "./ReviewModal.jsx";
import "../../styles/reviews.css";

export default function OrderReviews({ orderId }) {
  const [lines, setLines] = useState(null);
  const [error, setError] = useState("");
  const [retry, setRetry] = useState(0);
  const [selected, setSelected] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLines(null);
    setError("");
    api.get(`/me/orders/${orderId}/reviews`)
      .then((result) => { if (!cancelled) setLines(result); })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [orderId, retry]);

  return (
    <section className="flow-card rental-card review-section">
      <h2>Đánh giá sản phẩm</h2>
      {error ? <div role="alert"><p>{error}</p><button type="button" className="rental-btn" onClick={() => setRetry((n) => n + 1)}>Thử lại</button></div>
        : !lines ? <p role="status">Đang tải...</p>
        : !lines.length ? <p>Không có sản phẩm để đánh giá</p>
        : <div className="review-list">
          {lines.map((line) => (
            <article className="review-order-line" key={line.productId}>
              {line.thumbnailUrl && <img src={line.thumbnailUrl} alt="" loading="lazy" />}
              <div className="review-order-line__body">
                <Link to={`/products/${encodeURIComponent(line.productSlug)}`}>{line.productName}</Link>
                {line.review && <>
                  <Stars value={line.review.rating} />
                  {line.review.hidden && <span>Đã bị ẩn</span>}
                  {line.review.content && <p className="review-content">{line.review.content}</p>}
                </>}
              </div>
              {line.canReview && !line.review && <button type="button" className="rental-btn" onClick={() => setSelected(line)}>Đánh giá</button>}
            </article>
          ))}
        </div>}
      {selected && <ReviewModal open orderId={orderId} productId={selected.productId} productName={selected.productName}
        onClose={() => setSelected(null)}
        onSubmitted={(updated) => setLines((prev) => prev.map((line) => line.productId === updated.productId ? updated : line))} />}
    </section>
  );
}
