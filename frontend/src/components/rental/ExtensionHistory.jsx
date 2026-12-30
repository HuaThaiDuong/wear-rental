import { formatDate } from "../../utils/dates.js";
import { formatDateTime, formatVND } from "../../utils/format.js";
import { EXTENSION_STATUS } from "../../utils/orders.js";
import "../../styles/extension.css";

export default function ExtensionHistory({ extensions, variant = "customer" }) {
  if (!extensions?.length) return null;

  const hasPending = extensions.some((e) => e.status === "PENDING");

  const content = (
    <>
      {hasPending && (
        <p className="ext-pending-note">Gia hạn lại sẽ thay yêu cầu này</p>
      )}
      <ul className="ext-history">
        {extensions.map((ext) => {
          const st = EXTENSION_STATUS[ext.status] ?? { label: ext.status, tone: "neutral" };
          return (
            <li key={ext.id} className="ext-history__item">
              <div className="ext-history__top">
                <span className="ext-history__dates">
                  {formatDate(ext.oldEndDate)} → {formatDate(ext.newEndDate)} (+{ext.extraDays} ngày)
                </span>
                <span className="ext-history__right">
                  <span className="ext-history__fee">{formatVND(ext.fee)}</span>
                  <span className={`status-badge status-badge--${st.tone}`}>{st.label}</span>
                </span>
              </div>
              <div className="ext-history__meta">
                Tạo lúc {formatDateTime(ext.createdAt)}
                {ext.appliedAt ? ` · Áp dụng ${formatDateTime(ext.appliedAt)}` : ""}
              </div>
              {ext.status === "FAILED" && ext.failReason && (
                <p className="ext-history__fail">{ext.failReason}</p>
              )}
            </li>
          );
        })}
      </ul>
    </>
  );

  if (variant === "staff") {
    return (
      <section className="card">
        <div className="cardh">
          <h2>Lịch sử gia hạn</h2>
        </div>
        <div className="card__body">{content}</div>
      </section>
    );
  }

  return (
    <section className="flow-card rental-card">
      <h2 className="rental-card__title">Lịch sử gia hạn</h2>
      {content}
    </section>
  );
}
