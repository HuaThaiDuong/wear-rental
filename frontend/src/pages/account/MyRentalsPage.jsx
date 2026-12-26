import { useEffect, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Countdown from "../../components/Countdown.jsx";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import Pagination from "../../components/Pagination.jsx";
import { formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { CUSTOMER_TABS, isAwaitingPickupPayment } from "../../utils/orders.js";
import "../../styles/flows.css";
import "../../styles/my-rentals.css";

export default function MyRentalsPage() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const tabKey = searchParams.get("tab") || "all";
  const parsedPage = Number.parseInt(searchParams.get("page") || "1", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 1 ? parsedPage : 1;
  const tab = CUSTOMER_TABS.find((t) => t.key === tabKey) || CUSTOMER_TABS[0];

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const status = tab.statuses.join(",");
    api
      .get(`/me/orders?status=${status}&page=${page}&limit=10`)
      .then((res) => {
        if (!cancelled) {
          setData(res);
          setError("");
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err?.message || "Không tải được danh sách đơn thuê");
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [tab.key, page, reloadKey]);

  const handleTabChange = (nextKey) => {
    if (nextKey === "all") {
      setSearchParams({});
    } else {
      setSearchParams({ tab: nextKey, page: "1" });
    }
  };

  const handlePageChange = (nextPage) => {
    const next = {};
    if (tab.key !== "all") next.tab = tab.key;
    if (nextPage > 1 || tab.key !== "all") next.page = String(nextPage);
    setSearchParams(next);
  };

  const triggerReload = () => setReloadKey((k) => k + 1);
  const items = data?.items ?? [];
  const totalPages = data?.totalPages ?? 0;

  let body;
  if (loading && data === null && !error) {
    body = <div className="flow-card">Đang tải đơn thuê...</div>;
  } else if (error) {
    body = (
      <div className="flow-card rental-state">
        <div className="form-alert" role="alert">
          {error}
        </div>
        <div>
          <button type="button" className="rental-btn" onClick={triggerReload}>
            Thử lại
          </button>
        </div>
      </div>
    );
  } else if (items.length === 0) {
    body = (
      <div className="flow-empty rental-empty">
        <h2>Chưa có đơn nào</h2>
        <p>Chọn trang phục phù hợp để bắt đầu đặt thuê.</p>
        <Link className="rental-btn rental-btn--primary" to="/products">
          Xem trang phục
        </Link>
      </div>
    );
  } else {
    body = (
      <>
        <div className={`rental-list${loading ? " is-loading" : ""}`}>
          {items.map((order) => {
            const firstItem = order.firstItem;
            const extraCount = Math.max(0, (order.itemCount ?? 0) - 1);
            const itemTitle = firstItem?.productName
              ? extraCount > 0
                ? `${firstItem.productName} và ${extraCount} món khác`
                : firstItem.productName
              : `${order.itemCount ?? 0} món`;

            return (
              <article
                key={order.id}
                className="flow-card rental-order-card"
                role="button"
                tabIndex={0}
                onClick={() => navigate(`/account/rentals/${order.id}`)}
                onKeyDown={(e) => {
                  if (e.key === "Enter" || e.key === " ") {
                    e.preventDefault();
                    navigate(`/account/rentals/${order.id}`);
                  }
                }}
              >
                <div className="rental-order-card__top">
                  <strong className="rental-order-card__code">{order.code}</strong>
                  <OrderStatusBadge status={order.status} awaitingPickup={isAwaitingPickupPayment(order)} />
                </div>

                <div className="rental-order-card__main">
                  {firstItem?.thumbnailUrl ? (
                    <img
                      className="rental-order-card__thumb"
                      src={firstItem.thumbnailUrl}
                      alt={firstItem.productName || order.code}
                    />
                  ) : (
                    <div
                      className="rental-order-card__thumb rental-order-card__thumb--empty"
                      aria-hidden="true"
                    />
                  )}

                  <div className="rental-order-card__info">
                    <h2 className="rental-order-card__name">{itemTitle}</h2>
                    <p className="rental-order-card__dates">
                      Nhận {formatDateShort(order.startDate)} – Trả {formatDateShort(order.endDate)} ·{" "}
                      {order.rentalDays} ngày
                    </p>
                  </div>

                  <div className="rental-order-card__total">{formatVND(order.totalAmount)}</div>
                </div>

                {order.status === "PENDING_PAYMENT" && (
                  <div className="rental-order-card__pending">
                    <span className="rental-order-card__countdown">
                      Còn <Countdown to={order.holdExpiresAt} onExpire={triggerReload} /> để thanh toán
                    </span>
                    <Link
                      className="rental-btn rental-btn--primary"
                      to={`/payment/${order.id}`}
                      onClick={(e) => e.stopPropagation()}
                    >
                      Thanh toán
                    </Link>
                  </div>
                )}
              </article>
            );
          })}
        </div>

        <Pagination page={page} totalPages={totalPages} onChange={handlePageChange} />
      </>
    );
  }

  return (
    <main className="container flow-page">
      <div className="rental-detail">
        <div className="flow-heading rental-heading">
          <span className="flow-kicker">TÀI KHOẢN CỦA BẠN</span>
          <h1>Đơn thuê của tôi</h1>
        </div>

        <nav className="rental-tabs" aria-label="Lọc theo trạng thái đơn thuê">
          {CUSTOMER_TABS.map((t) => {
            const active = t.key === tab.key;
            return (
              <button
                key={t.key}
                type="button"
                className={`rental-tab${active ? " is-active" : ""}`}
                aria-current={active ? "page" : undefined}
                onClick={() => handleTabChange(t.key)}
              >
                {t.label}
              </button>
            );
          })}
        </nav>

        {body}
      </div>
    </main>
  );
}
