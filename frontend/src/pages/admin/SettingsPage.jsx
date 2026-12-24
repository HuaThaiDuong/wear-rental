import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import { formatPolicyValue } from "../../utils/catalog.js";
import { formatDateTime } from "../../utils/format.js";
import "../../styles/admin-settings.css";
import "../../styles/my-rentals.css";
import "../../styles/rental.css";

const GROUPS = [
  {
    title: "Ngày thuê",
    codes: [
      "MIN_RENTAL_DAYS",
      "MAX_RENTAL_DAYS",
      "MIN_LEAD_DAYS",
      "BOOKING_WINDOW_DAYS",
      "SAME_DAY_CUTOFF_HOUR",
    ],
  },
  {
    title: "Giữ đồ & hủy",
    codes: [
      "CHECKOUT_HOLD_MINUTES",
      "FREE_CANCEL_HOURS",
      "CANCEL_FEE_PERCENT",
      "MAX_PENDING_ORDERS",
      "MAX_COD_ORDERS",
      "COD_PICKUP_GRACE_DAYS",
      "NO_SHOW_FEE_PERCENT",
    ],
  },
  {
    title: "Phí khi trả đồ",
    codes: [
      "LATE_FEE_PERCENT_PER_DAY",
      "MAX_DAMAGE_FEE_PERCENT",
      "LOST_FEE_PERCENT",
      "DEPOSIT_REFUND_DAYS",
    ],
  },
  {
    title: "Nhắc việc",
    codes: ["RETURN_REMINDER_DAYS"],
  },
  {
    title: "Lịch thử đồ",
    codes: ["FITTING_SLOT_CAPACITY", "FITTING_WINDOW_DAYS"],
  },
];

const UNIT_SHORT = {
  DAY: "ngày",
  HOUR: "giờ",
  MINUTE: "phút",
  COUNT: "đơn",
  PERSON: "khách",
  PERCENT: "%",
  VND: "đ",
};

function groupSettings(settings) {
  const known = new Set(GROUPS.flatMap((g) => g.codes));
  const sorted = [...settings].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  const sections = GROUPS.map((g) => ({
    title: g.title,
    items: sorted.filter((s) => g.codes.includes(s.code)),
  })).filter((g) => g.items.length > 0);
  const others = sorted.filter((s) => !known.has(s.code));
  if (others.length > 0) sections.push({ title: "Khác", items: others });
  return sections;
}

export default function SettingsPage() {
  const [settings, setSettings] = useState(null);
  const [drafts, setDrafts] = useState({});
  const [savingCode, setSavingCode] = useState("");
  const [rowErrors, setRowErrors] = useState({});
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);

  const [recentHistory, setRecentHistory] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(true);
  const [historyError, setHistoryError] = useState("");

  const [modalSetting, setModalSetting] = useState(null);
  const [modalHistory, setModalHistory] = useState(null);
  const [modalLoading, setModalLoading] = useState(false);
  const [modalError, setModalError] = useState("");

  function loadRecentHistory() {
    setHistoryLoading(true);
    setHistoryError("");
    api
      .get("/admin/settings/history?limit=50")
      .then((res) => setRecentHistory(res ?? []))
      .catch((err) => setHistoryError(err.message || "Không tải được lịch sử thay đổi"))
      .finally(() => setHistoryLoading(false));
  }

  useEffect(() => {
    let ignore = false;
    setSettings(null);
    setError("");
    api
      .get("/admin/settings")
      .then((res) => {
        if (ignore) return;
        const list = res ?? [];
        setSettings(list);
        const initialDrafts = {};
        for (const item of list) initialDrafts[item.code] = String(item.value);
        setDrafts(initialDrafts);
      })
      .catch((err) => {
        if (!ignore) setError(err.message || "Không tải được cài đặt");
      });
    loadRecentHistory();
    return () => {
      ignore = true;
    };
  }, [retryKey]);

  async function saveRow(item) {
    const raw = drafts[item.code] ?? "";
    const num = Number(raw);
    if (!Number.isInteger(num)) return;

    setSavingCode(item.code);
    setRowErrors((prev) => ({ ...prev, [item.code]: "" }));
    try {
      const updated = await api.put(`/admin/settings/${item.code}`, { value: num });
      setSettings((prev) => prev.map((s) => (s.code === item.code ? updated : s)));
      setDrafts((prev) => ({ ...prev, [item.code]: String(updated.value) }));
      loadRecentHistory();
    } catch (err) {
      setRowErrors((prev) => ({ ...prev, [item.code]: err.message || "Không thể lưu" }));
    } finally {
      setSavingCode("");
    }
  }

  function openHistoryModal(item) {
    setModalSetting(item);
    setModalHistory(null);
    setModalError("");
    setModalLoading(true);
    api
      .get(`/admin/settings/history?code=${encodeURIComponent(item.code)}&limit=50`)
      .then((res) => setModalHistory(res ?? []))
      .catch((err) => setModalError(err.message || "Không tải được lịch sử"))
      .finally(() => setModalLoading(false));
  }

  if (error) {
    return (
      <div className="set-page">
        <h1>Cài đặt</h1>
        <div className="state" role="alert">
          <p>{error}</p>
          <button type="button" className="btn" onClick={() => setRetryKey((k) => k + 1)}>
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  if (!settings) {
    return (
      <div className="set-page">
        <h1>Cài đặt</h1>
        <div className="state" role="status">Đang tải...</div>
      </div>
    );
  }

  const sections = groupSettings(settings);

  return (
    <div className="set-page">
      <h1>Cài đặt</h1>

      {sections.length === 0 ? (
        <div className="state">Chưa có cài đặt nào</div>
      ) : (
        sections.map((section) => (
          <section key={section.title} className="card set-group">
            <div className="card__body set-list">
              <h2>{section.title}</h2>
              {section.items.map((item) => {
                const raw = drafts[item.code] ?? "";
                const trimmed = raw.trim();
                const parsed = trimmed !== "" ? Number(trimmed) : NaN;
                const min = item.minValue ?? 0;
                const max = item.maxValue ?? Number.MAX_SAFE_INTEGER;
                const isInt = Number.isInteger(parsed);
                const inRange = isInt && parsed >= min && parsed <= max;
                const changed = isInt && parsed !== item.value;
                const canSave = changed && inRange && savingCode !== item.code;
                const showRangeError = trimmed === "" || !isInt || !inRange;

                return (
                  <div key={item.code} className="set-item">
                    <div className="set-info">
                      <h3>{item.name}</h3>
                      {item.description && <p className="set-desc">{item.description}</p>}
                      <p className="set-meta">
                        Từ {min} đến {max}
                      </p>
                      {item.updatedByName && item.updatedAt && (
                        <p className="set-meta">
                          Sửa lần cuối bởi {item.updatedByName} lúc{" "}
                          {formatDateTime(item.updatedAt)}
                        </p>
                      )}
                    </div>

                    <div className="set-ctrl">
                      <div className="set-ctrl-row">
                        <input
                          type="number"
                          step={1}
                          className="inp set-num"
                          aria-label={item.name}
                          value={raw}
                          onChange={(e) => {
                            const val = e.target.value;
                            setDrafts((prev) => ({ ...prev, [item.code]: val }));
                            setRowErrors((prev) => ({ ...prev, [item.code]: "" }));
                          }}
                        />
                        <span className="set-unit">{UNIT_SHORT[item.unit] ?? item.unit}</span>
                        <button
                          type="button"
                          className="btn pri"
                          disabled={!canSave}
                          onClick={() => void saveRow(item)}
                        >
                          {savingCode === item.code ? "Đang lưu..." : "Lưu"}
                        </button>
                        <button
                          type="button"
                          className="btn"
                          onClick={() => openHistoryModal(item)}
                        >
                          Lịch sử
                        </button>
                      </div>
                      {showRangeError && (
                        <p className="set-err">
                          Giá trị từ {min} đến {max}
                        </p>
                      )}
                      {rowErrors[item.code] && <p className="set-err">{rowErrors[item.code]}</p>}
                    </div>
                  </div>
                );
              })}
            </div>
          </section>
        ))
      )}

      <section className="card set-group">
        <div className="card__body set-list">
          <h2>Thay đổi gần đây</h2>
          {historyLoading ? (
            <p className="set-desc">Đang tải...</p>
          ) : historyError ? (
            <p className="set-err">{historyError}</p>
          ) : recentHistory.length === 0 ? (
            <p className="set-desc">Chưa có thay đổi</p>
          ) : (
            <div className="set-scroll">
              <table className="t set-history-table">
                <thead>
                  <tr>
                    <th>Cài đặt</th>
                    <th>Cũ → Mới</th>
                    <th>Người sửa</th>
                    <th>Thời điểm</th>
                  </tr>
                </thead>
                <tbody>
                  {recentHistory.map((row, idx) => {
                    const setting = settings.find((s) => s.code === row.code);
                    const unit = setting?.unit ?? "";
                    const oldText = unit
                      ? formatPolicyValue({ value: row.oldValue, unit })
                      : String(row.oldValue);
                    const newText = unit
                      ? formatPolicyValue({ value: row.newValue, unit })
                      : String(row.newValue);
                    return (
                      <tr key={`${row.code}-${row.changedAt}-${idx}`}>
                        <td>{row.name || row.code}</td>
                        <td>
                          {oldText} → <b>{newText}</b>
                        </td>
                        <td>{row.changedByName || "—"}</td>
                        <td>{formatDateTime(row.changedAt)}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </section>

      <Modal
        open={Boolean(modalSetting)}
        title={modalSetting ? `Lịch sử: ${modalSetting.name}` : "Lịch sử"}
        onClose={() => setModalSetting(null)}
        footer={
          <button
            type="button"
            className="rental-btn rental-btn--primary"
            onClick={() => setModalSetting(null)}
          >
            Đóng
          </button>
        }
      >
        {modalLoading ? (
          <p style={{ margin: 0 }}>Đang tải...</p>
        ) : modalError ? (
          <p className="acc-err">{modalError}</p>
        ) : !modalHistory?.length ? (
          <p style={{ margin: 0 }}>Chưa có thay đổi</p>
        ) : (
          <div className="set-scroll">
            <table className="t">
              <thead>
                <tr>
                  <th>Cũ → Mới</th>
                  <th>Người sửa</th>
                  <th>Thời điểm</th>
                </tr>
              </thead>
              <tbody>
                {modalHistory.map((row, idx) => (
                  <tr key={`${row.changedAt}-${idx}`}>
                    <td>
                      {formatPolicyValue({ value: row.oldValue, unit: modalSetting.unit })} →{" "}
                      <b>{formatPolicyValue({ value: row.newValue, unit: modalSetting.unit })}</b>
                    </td>
                    <td>{row.changedByName || "—"}</td>
                    <td>{formatDateTime(row.changedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Modal>
    </div>
  );
}
