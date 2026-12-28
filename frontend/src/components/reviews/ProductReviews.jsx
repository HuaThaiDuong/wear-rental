import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import Pagination from "../Pagination.jsx";
import Stars from "../Stars.jsx";
import { formatDateTime } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/reviews.css";

export default function ProductReviews({ slug }) {
  const [page, setPage] = useState(1);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setData(null);
    setError("");
    api.get(`/products/${encodeURIComponent(slug)}/reviews` + toQuery({ page, limit: 5 }))
      .then((result) => { if (!cancelled) setData(result); })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [slug, page, retry]);

  const summary = data?.summary;
  return (
    <section className="detail-section review-section">
      <h2>Đánh giá</h2>
      {error ? (
        <div role="alert"><p>{error}</p><button type="button" className="rental-btn" onClick={() => setRetry((n) => n + 1)}>Thử lại</button></div>
      ) : !data ? <p role="status">Đang tải...</p> : !summary?.count ? <p>Chưa có đánh giá</p> : (
        <>
          <div className="review-summary">
            <div className="review-summary__score">
              <strong>{summary.average?.toFixed(1)}</strong>
              <Stars value={summary.average} />
              <span>{summary.count} đánh giá</span>
            </div>
            <div className="review-summary__bars">
              {[5, 4, 3, 2, 1].map((n) => {
                const count = summary.stars?.[n] ?? 0;
                return <div className="review-bar" key={n}>
                  <span>{n} sao</span>
                  <span className="review-bar__track"><span style={{ width: `${count / summary.count * 100}%` }} /></span>
                  <span>{count}</span>
                </div>;
              })}
            </div>
          </div>
          <div className="review-list">
            {(data.items ?? []).map((review) => (
              <article className="review-item" key={review.id}>
                <Stars value={review.rating} />
                <strong>{review.authorName}</strong>
                <div className="review-meta">
                  {review.sizes && <span>Đã thuê size {review.sizes}</span>}
                  <span>{formatDateTime(review.createdAt)}</span>
                </div>
                {review.content && <p className="review-content">{review.content}</p>}
              </article>
            ))}
          </div>
          <Pagination page={page} totalPages={data.totalPages} onChange={setPage} />
        </>
      )}
    </section>
  );
}
