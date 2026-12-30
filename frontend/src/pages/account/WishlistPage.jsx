import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Pagination from "../../components/Pagination.jsx";
import ProductCard from "../../components/ProductCard.jsx";
import { toQuery } from "../../utils/query.js";
import "../../styles/products.css";

export default function WishlistPage() {
  const [params, setParams] = useSearchParams();
  const rawPage = Number(params.get("page"));
  const page = Number.isInteger(rawPage) && rawPage > 0 ? rawPage : 1;
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setData(null);
    setError("");
    api.get("/me/wishlist" + toQuery({ page, limit: 12 }))
      .then((result) => {
        if (cancelled) return;
        if (!result.items?.length && page > 1) {
          setParams(toQuery({ page: 1 }), { replace: true });
        } else {
          setData(result);
        }
      })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [page, retry, setParams]);

  return (
    <main className="container flow-page">
      <h1>Sản phẩm yêu thích</h1>
      {error ? (
        <div className="products-state" role="alert">
          <p>{error}</p>
          <button type="button" className="products-state__btn" onClick={() => setRetry((n) => n + 1)}>Thử lại</button>
        </div>
      ) : !data ? <p role="status">Đang tải...</p> : !data.items?.length ? (
        <div className="products-state">
          <p>Bạn chưa thích sản phẩm nào</p>
          <Link className="products-state__btn" to="/products">Xem trang phục</Link>
        </div>
      ) : (
        <>
          <div className="products-grid">
            {data.items.map((product) => <ProductCard key={product.id} product={product} />)}
          </div>
          <Pagination page={page} totalPages={data.totalPages} onChange={(next) => setParams(toQuery({ page: next }))} />
        </>
      )}
    </main>
  );
}
