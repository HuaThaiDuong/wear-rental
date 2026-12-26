import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import Pagination from "../../components/Pagination.jsx";
import { formatDate } from "../../utils/dates.js";
import { FITTING_STATUS } from "../../utils/orders.js";
import "../../styles/flows.css";
import "../../styles/my-rentals.css";
import "../../styles/fitting.css";

const WEEKDAY_FULL_VI = [
  "Chủ nhật",
  "Thứ Hai",
  "Thứ Ba",
  "Thứ Tư",
  "Thứ Năm",
  "Thứ Sáu",
  "Thứ Bảy",
];

function formatDateWithWeekday(iso) {
  if (!iso) return "";
  const [y, m, d] = iso.split("-").map(Number);
  const wd = WEEKDAY_FULL_VI[new Date(Date.UTC(y, m - 1, d)).getUTCDay()];
  return `${wd}, ${formatDate(iso)}`;
}

export default function MyFittingsPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const parsedPage = Number.parseInt(searchParams.get("page") || "1", 10);
  const page = Number.isFinite(parsedPage) && parsedPage >= 1 ? parsedPage : 1;

  const [flash, setFlash] = useState(() => location.state?.flash || "");
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelling, setCancelling] = useState(false);
  const [cancelError, setCancelError] = useState("");

  // Xóa state.flash khỏi history để F5 không hiện lại
  useEffect(() => {
    if (location.state?.flash) {
      navigate(location.pathname + location.search, { replace: true, state: null });
    }
  }, [location.pathname, location.search, location.state, navigate]);

  useEffect(() => {
    let ignore = false;
    setLoading(true);
    setError("");
    api
      .get(`/me/fittings?page=${page}&limit=10`)
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) setError(err?.message || "Không tải được danh sách lịch thử đồ");
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [page, reloadKey]);

  async function confirmCancel() {
    if (!cancelTarget || cancelling) return;
    setCancelling(true);
    setCancelError("");
    try {
      const updated = await api.post(`/me/fittings/${cancelTarget.id}/cancel`, { reason: null });
      setData((prev) =>
        prev
          ? {
              ...prev,
              items: prev.items.map((item) => (item.id === updated.id ? updated : item)),
            }
          : prev,
      );
      setCancelTarget(null);
    } catch (err) {
      setCancelError(err?.message || "Không hủy được lịch thử");
    } finally {
      setCancelling(false);
    }
  }

  const items = data?.items ?? [];
  const totalPages = data?.totalPages ?? 0;

  let body;
  if (loading && data === null && !error) {
    body = <div className="flow-card">Đang tải...</div>;
  } else if (error) {
    body = (
      <div className="flow-card rental-state">
        <div className="form-alert" role="alert">
          {error}
        </div>
        <div>
          <button
            type="button"
            className="rental-btn"
            onClick={() => setReloadKey((k) => k + 1)}
          >
            Thử lại
          </button>
        </div>
      </div>
    );
  } else if (items.length === 0) {
    body = (
      <div className="flow-empty rental-empty">
        <h2>Bạn chưa có lịch thử nào</h2>
        <p>Đặt lịch hẹn để tới cửa hàng thử trực tiếp trang phục bạn quan tâm.</p>
        <Link className="rental-btn rental-btn--primary" to="/fitting">
          Đặt lịch thử
        </Link>
      </div>
    );
  } else {
    body = (
      <>
        <div className={`rental-list${loading ? " is-loading" : ""}`}>
          {items.map((f) => {
            const st = FITTING_STATUS[f.status] ?? { label: f.status, tone: "neutral" };
            return (
              <article className="flow-card fit-my-card" key={f.id}>
                <div className="fit-my-card__head">
                  <div>
                    <div className="fit-my-card__when">
                      {formatDateWithWeekday(f.date)} · {f.timeLabel}
                    </div>
                  </div>
                  <span className={`status-badge status-badge--${st.tone}`}>{st.label}</span>
                </div>

                {f.store && (
                  <div className="fit-my-card__store">
                    <strong>{f.store.name}</strong>
                    {f.store.address ? ` — ${f.store.address}` : ""}
                    {f.store.phone ? ` · ĐT: ${f.store.phone}` : ""}
                  </div>
                )}

                <div className="fit-my-card__items">
                  {(f.items ?? []).map((item) => (
                    <div className="fit-my-card__item" key={`${f.id}-${item.productId}`}>
                      {item.thumbnailUrl ? (
                        <img
                          className="fit-search__thumb"
                          src={item.thumbnailUrl}
                          alt={item.productName}
                        />
                      ) : (
                        <div className="fit-search__thumb" aria-hidden="true" />
                      )}
                      <div>
                        <Link className="fit-item__name" to={`/products/${item.productSlug}`}>
                          {item.productName}
                        </Link>
                        <span className="fit-card__sub">
                          {item.size ? `Size ${item.size}` : "Chưa chọn size"}
                        </span>
                      </div>
                    </div>
                  ))}
                </div>

                {f.note && (
                  <p className="fit-reminder" style={{ color: "var(--text)" }}>
                    Ghi chú: {f.note}
                  </p>
                )}

                {f.status === "CANCELLED" && (
                  <div className="rental-alert rental-alert--neutral">
                    <p>
                      Đã hủy bởi {f.cancelledBy === "STAFF" ? "cửa hàng" : "bạn"}
                      {f.cancelReason ? `: ${f.cancelReason}` : ""}
                    </p>
                  </div>
                )}

                {f.canCancel && (
                  <div className="fit-my-card__foot">
                    <span />
                    <button
                      type="button"
                      className="rental-btn"
                      onClick={() => {
                        setCancelError("");
                        setCancelTarget(f);
                      }}
                    >
                      Hủy lịch
                    </button>
                  </div>
                )}
              </article>
            );
          })}
        </div>

        <Pagination
          page={page}
          totalPages={totalPages}
          onChange={(nextPage) => setSearchParams(nextPage > 1 ? { page: String(nextPage) } : {})}
        />
      </>
    );
  }

  return (
    <main className="container flow-page">
      <div className="rental-detail">
        <div className="flow-heading fit-head">
          <div>
            <span className="flow-kicker">TÀI KHOẢN CỦA BẠN</span>
            <h1>Lịch thử đồ</h1>
          </div>
          <Link className="rental-btn rental-btn--primary" to="/fitting">
            Đặt lịch mới
          </Link>
        </div>

        {flash && (
          <div className="fit-flash" role="status">
            {flash}
          </div>
        )}

        {body}
      </div>

      <Modal
        open={Boolean(cancelTarget)}
        title="Hủy lịch thử đồ"
        onClose={() => {
          if (!cancelling) setCancelTarget(null);
        }}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={cancelling}
              onClick={() => setCancelTarget(null)}
            >
              Giữ lại
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              disabled={cancelling}
              onClick={confirmCancel}
            >
              {cancelling ? "Đang hủy..." : "Xác nhận hủy"}
            </button>
          </>
        }
      >
        <p>
          Bạn chắc chắn muốn hủy lịch thử ngày{" "}
          <strong>{cancelTarget ? formatDate(cancelTarget.date) : ""}</strong> khung{" "}
          <strong>{cancelTarget?.timeLabel}</strong>?
        </p>
        {cancelError && (
          <div className="form-alert" role="alert">
            {cancelError}
          </div>
        )}
      </Modal>
    </main>
  );
}
