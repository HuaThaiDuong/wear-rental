import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Icon from "../../components/Icon.jsx";
import Modal from "../../components/Modal.jsx";
import Pagination from "../../components/Pagination.jsx";
import CompleteTicketModal from "../../components/staff/CompleteTicketModal.jsx";
import CreateTicketModal, { itemText, sizeColor } from "../../components/staff/CreateTicketModal.jsx";
import ReassignReportBox from "../../components/staff/ReassignReportBox.jsx";
import { formatDateShort } from "../../utils/dates.js";
import { formatDateTime, formatVND } from "../../utils/format.js";
import { MAINTENANCE_STATUS, MAINTENANCE_TYPE, orderIdFromCode } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";
import "../../styles/staff-orders.css";
import "../../styles/staff-order-ops.css";
import "../../styles/maintenance.css";

const LIMIT = 20;
const TYPES = Object.keys(MAINTENANCE_TYPE);
const STATUSES = Object.keys(MAINTENANCE_STATUS);
const ALL = "ALL";

const validEnum = (value, allowed) => (allowed.includes(value) ? value : "");

function Badge({ map, value }) {
  const s = map[value] ?? { label: value, tone: "neutral" };
  return <span className={`status-badge status-badge--${s.tone}`}>{s.label}</span>;
}

// Phiếu chỉ có mã đơn, không có id: mã sai dạng thì hiện chữ thường
function OrderCode({ code }) {
  const id = orderIdFromCode(code);
  return id ? <Link to={`/staff/orders/${id}`}>{code}</Link> : code;
}

// "Ngừng dùng" (phiếu đang làm) và "Hủy phiếu" (phiếu chờ, tạo tay). onSubmit(body) ném lỗi thì hiện ngay trong hộp
function ConfirmTicketModal({ ticket, retire, onClose, onSubmit }) {
  const [note, setNote] = useState("");
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  const submit = async () => {
    if (sending) return;
    setError("");
    setSending(true);
    try {
      await onSubmit(retire ? { note: note.trim() || null } : undefined);
    } catch (err) {
      setError(err.message);
      setSending(false);
    }
  };

  return (
    <Modal
      open
      title={`${retire ? "Ngừng dùng bộ" : "Hủy phiếu của bộ"} ${ticket.itemCode}`}
      onClose={() => !sending && onClose()}
      footer={
        <>
          <button type="button" className="rental-btn" disabled={sending} onClick={onClose}>Không</button>
          <button type="button" className="rental-btn rental-btn--danger" disabled={sending} onClick={submit}>
            {sending ? "Đang lưu..." : retire ? "Ngừng dùng" : "Hủy phiếu"}
          </button>
        </>
      }
    >
      <fieldset className="ops-fieldset" disabled={sending}>
        <p>{itemText(ticket)}</p>
        {retire ? (
          <>
            <div className="ops-warning">
              Bộ này sẽ không cho thuê nữa. Các đơn sắp tới đang giữ nó sẽ tự đổi sang bộ khác cùng loại; đơn nào không
              còn bộ để đổi sẽ hiện trong báo cáo sau khi lưu.
            </div>
            <div className="rental-modal-field">
              <label htmlFor="ticket-retire-note">Ghi chú (không bắt buộc)</label>
              <textarea id="ticket-retire-note" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
            </div>
          </>
        ) : (
          <p>Phiếu sẽ đóng và bộ về Sẵn sàng, cho thuê được ngay.</p>
        )}
      </fieldset>
      {error && <div className="form-alert" role="alert">{error}</div>}
    </Modal>
  );
}

function TicketRow({ t, startDisabled, onStart, onDialog }) {
  const open = t.status === "OPEN" || t.status === "IN_PROGRESS";
  return (
    <tr>
      <td>
        <div className="mt-item">
          {t.thumbnailUrl
            ? <img src={t.thumbnailUrl} alt="" loading="lazy" />
            : <span className="mt-item__empty"><Icon name="i-hanger" size={21} /></span>}
          <div>
            <strong>{t.productName}</strong>
            <Link className="num" to={"/staff/inventory" + toQuery({ q: t.itemCode })}>{t.itemCode}</Link>
            <span className="sub">{sizeColor(t) || "—"}</span>
          </div>
        </div>
      </td>
      <td><Badge map={MAINTENANCE_TYPE} value={t.type} /></td>
      <td>
        <Badge map={MAINTENANCE_STATUS} value={t.status} />
        {t.completedAt && (
          <span className="sub mt-nowrap">
            {formatDateTime(t.completedAt)}{t.completedByName && <><br />{t.completedByName}</>}
          </span>
        )}
      </td>
      <td className={t.overdue ? "mt-due mt-due--late" : "mt-due"}>
        {t.dueDate ? (
          <>
            {open && "Cần xong trước "}{formatDateShort(t.dueDate)}
            {t.dueOrderCode && <> (<OrderCode code={t.dueOrderCode} />)</>}
            {t.overdue && <b>Quá hạn</b>}
          </>
        ) : "—"}
      </td>
      <td>
        {t.sourceOrderCode && <div>Từ đơn <OrderCode code={t.sourceOrderCode} /></div>}
        {t.createdByName ?? "Hệ thống"}
        <span className="sub mt-nowrap">{formatDateTime(t.createdAt)}</span>
      </td>
      <td className="mt-note">
        {t.note}
        {t.cost != null && <span className="sub">Chi phí {formatVND(t.cost)}</span>}
        {!t.note && t.cost == null && "—"}
      </td>
      <td>
        <div className="mt-actions">
          {t.status === "OPEN" && (
            <>
              <button type="button" className="btn sm pri" disabled={startDisabled} onClick={() => onStart(t)}>Bắt đầu</button>
              {!t.sourceOrderCode && (
                <button type="button" className="btn sm" onClick={() => onDialog("cancel", t)}>Hủy</button>
              )}
            </>
          )}
          {t.status === "IN_PROGRESS" && (
            <>
              <button type="button" className="btn sm pri" onClick={() => onDialog("complete", t)}>Xong</button>
              <button type="button" className="btn sm" onClick={() => onDialog("retire", t)}>Ngừng dùng</button>
            </>
          )}
        </div>
      </td>
    </tr>
  );
}

export default function MaintenancePage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("q") ?? "";
  const type = validEnum(params.get("type"), TYPES);
  const status = validEnum(params.get("status"), [...STATUSES, ALL]); // "": backend trả phiếu đang mở
  const overdue = params.get("overdue") === "true";
  const page = Math.max(1, Number.parseInt(params.get("page") ?? "", 10) || 1);
  const filtering = Boolean(q || type || status || overdue);

  const [draft, setDraft] = useState(q);
  // loaded.query khác query hiện tại thì bảng coi như chưa tải; thẻ đếm không theo bộ lọc nên vẫn hiện số cũ
  const query = toQuery({ type, status: status === ALL ? STATUSES : status, q, overdue, page, limit: LIMIT });
  const [loaded, setLoaded] = useState(null);
  const data = loaded?.query === query ? loaded : null;
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  const [dialog, setDialog] = useState(null); // { kind: "create" | "complete" | "retire" | "cancel", ticket }
  const [starting, setStarting] = useState(false);
  const [notice, setNotice] = useState(null); // { ok, text }
  const [reports, setReports] = useState([]); // mỗi lần Sửa/Ngừng dùng một báo cáo, giữ tới khi nhân viên đóng

  useEffect(() => setDraft(q), [q]);

  function update(patch, options) {
    const next = { type, status, q, overdue, page: 1, ...patch };
    setParams(toQuery({ ...next, page: next.page > 1 ? next.page : null }), options);
  }

  useEffect(() => {
    let ignore = false;
    setError("");
    api
      .get("/staff/maintenance" + query)
      .then((res) => {
        if (ignore) return;
        setLoaded({ ...res, query });
        // Vừa xử lý xong dòng cuối của trang (hoặc page trên URL quá lớn): lùi về trang còn phiếu
        if (!res.items.length && page > 1) {
          update({ page: Math.max(1, Math.min(page - 1, res.totalPages)) }, { replace: true });
        }
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      });
    return () => {
      ignore = true;
    };
  }, [query, reloadKey]);

  const reload = () => setReloadKey((key) => key + 1);

  // Thao tác trên một phiếu. Người khác vừa thao tác trước: báo trên trang và tải lại; lỗi khác thì ném cho hộp đang mở
  async function act(ticket, action, body, text) {
    setNotice(null);
    try {
      const res = await api.post(`/staff/maintenance/${ticket.id}/${action}`, body);
      const updated = res.ticket ?? res;
      // Sửa dòng ngay để không bấm lại được nút cũ trong lúc tải lại
      setLoaded((cur) => cur && { ...cur, items: cur.items.map((t) => (t.id === updated.id ? updated : t)) });
      setNotice({ ok: true, text: `${ticket.itemCode}: ${text}` });
      if (res.reassignment) addReport(updated, "đã ngừng dùng", res.reassignment);
    } catch (err) {
      if (err.code !== "INVALID_TICKET_STATUS") throw err;
      setNotice({ ok: false, text: `${ticket.itemCode}: ${err.message}` });
    }
    setDialog(null);
    reload();
  }

  const addReport = (ticket, text, report) =>
    setReports((cur) => [{ key: `${ticket.id}-${ticket.status}`, title: `Đổi đơn: bộ ${ticket.itemCode} ${text}`, report }, ...cur]);

  async function start(ticket) {
    if (starting) return;
    setStarting(true);
    try {
      await act(ticket, "start", undefined, "đã bắt đầu");
    } catch (err) {
      setNotice({ ok: false, text: `${ticket.itemCode}: ${err.message}` });
    } finally {
      setStarting(false);
    }
  }

  async function create(body) {
    setNotice(null);
    const { ticket, reassignment } = await api.post("/staff/maintenance", body);
    setNotice({ ok: true, text: `${ticket.itemCode}: đã tạo phiếu ${MAINTENANCE_TYPE[ticket.type].label.toLowerCase()}` });
    if (ticket.type === "REPAIR") addReport(ticket, "đưa đi sửa", reassignment);
    setDialog(null);
    reload();
  }

  const clearFilters = filtering && (
    <button
      type="button"
      className="btn"
      onClick={() => {
        setDraft("");
        setParams("");
      }}
    >
      Xóa bộ lọc
    </button>
  );

  let body;
  if (error) {
    body = (
      <div className="state mt-state" role="alert">
        <b>{error}</b>
        <button type="button" className="btn" onClick={reload}>Thử lại</button>
        {clearFilters}
      </div>
    );
  } else if (!data) {
    body = <div className="state" role="status">Đang tải...</div>;
  } else if (!data.items.length) {
    body = (
      <div className="state mt-state">
        <b>{filtering ? "Không có phiếu phù hợp" : "Không có phiếu nào đang mở"}</b>
        {clearFilters}
      </div>
    );
  } else {
    body = (
      <div className="so-table-wrap">
        <table className="t mt-table">
          <thead>
            <tr>
              <th>Bộ đồ</th>
              <th>Loại</th>
              <th>Trạng thái</th>
              <th>Hạn</th>
              <th>Nguồn, người tạo</th>
              <th>Ghi chú</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((t) => (
              <TicketRow
                key={t.id}
                t={t}
                startDisabled={starting}
                onStart={start}
                onDialog={(kind, ticket) => setDialog({ kind, ticket })}
              />
            ))}
          </tbody>
        </table>
      </div>
    );
  }

  const counts = loaded?.counts;
  const closeDialog = () => setDialog(null);

  return (
    <div className="so-page">
      <div className="so-head">
        <div>
          <div className="so-head__title"><h1>Bảo trì</h1></div>
          <p className="so-head__sub">Phiếu giặt và sửa. Bộ có phiếu đang mở thì chưa giao cho khách được.</p>
        </div>
        <button type="button" className="btn pri" onClick={() => setDialog({ kind: "create" })}>Tạo phiếu</button>
      </div>

      {reports.map(({ key, title, report }) => (
        <ReassignReportBox
          key={key}
          title={title}
          report={report}
          onClose={() => setReports((cur) => cur.filter((r) => r.key !== key))}
        />
      ))}
      {notice && (
        <div className={`mt-notice ${notice.ok ? "form-info" : "form-alert"}`} role={notice.ok ? "status" : "alert"}>
          <span>{notice.text}</span>
          <button type="button" aria-label="Đóng thông báo" onClick={() => setNotice(null)}>×</button>
        </div>
      )}

      <div className="kpis mt-kpis" role="group" aria-label="Mọi phiếu đang mở">
        <div className="kpi"><small>Chờ giặt</small><b>{counts?.cleaningOpen ?? "–"}</b></div>
        <div className="kpi"><small>Chờ sửa</small><b>{counts?.repairOpen ?? "–"}</b></div>
        <div className={counts?.overdue > 0 ? "kpi mt-kpi--late" : "kpi"}><small>Quá hạn</small><b>{counts?.overdue ?? "–"}</b></div>
      </div>

      <div className="so-list-tabs" role="tablist" aria-label="Loại phiếu">
        {[["", "Tất cả"], ...TYPES.map((key) => [key, MAINTENANCE_TYPE[key].label])].map(([key, label]) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={type === key}
            className="so-list-tab"
            onClick={() => update({ type: key })}
          >
            {label}
          </button>
        ))}
      </div>

      <div className="so-list-toolbar mt-toolbar">
        <form
          className="so-list-search"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            update({ q: draft.trim() });
          }}
        >
          <input
            className="inp"
            type="search"
            aria-label="Tìm phiếu"
            placeholder="Mã tem hoặc tên sản phẩm"
            maxLength={100}
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
          />
          <button type="submit" className="btn">Tìm</button>
        </form>
        <select
          className="inp"
          aria-label="Trạng thái phiếu"
          value={status}
          onChange={(event) => update({ status: event.target.value })}
        >
          <option value="">Chờ xử lý + Đang làm</option>
          {STATUSES.map((value) => (
            <option key={value} value={value}>{MAINTENANCE_STATUS[value].label}</option>
          ))}
          <option value={ALL}>Tất cả trạng thái</option>
        </select>
        <label className="mt-check">
          <input type="checkbox" checked={overdue} onChange={(event) => update({ overdue: event.target.checked })} />
          Chỉ quá hạn
        </label>
      </div>

      <section className="card so-list-card" aria-label="Danh sách phiếu bảo trì">{body}</section>

      {data && !error && (
        <>
          <p className="so-list-count">{data.totalItems} phiếu</p>
          <Pagination page={page} totalPages={data.totalPages} onChange={(nextPage) => update({ page: nextPage })} />
        </>
      )}

      {dialog?.kind === "create" && <CreateTicketModal onClose={closeDialog} onSubmit={create} />}
      {dialog?.kind === "complete" && (
        <CompleteTicketModal
          ticket={dialog.ticket}
          onClose={closeDialog}
          onSubmit={(b) => act(dialog.ticket, "complete", b, "đã xong, bộ về Sẵn sàng")}
        />
      )}
      {(dialog?.kind === "retire" || dialog?.kind === "cancel") && (
        <ConfirmTicketModal
          ticket={dialog.ticket}
          retire={dialog.kind === "retire"}
          onClose={closeDialog}
          onSubmit={(b) => act(dialog.ticket, dialog.kind, b, dialog.kind === "retire" ? "đã ngừng dùng" : "đã hủy phiếu, bộ về Sẵn sàng")}
        />
      )}
    </div>
  );
}
