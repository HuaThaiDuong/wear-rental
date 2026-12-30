import { formatDateTime } from "../../utils/format.js";
import { ORDER_EVENT } from "../../utils/orders.js";

// Lịch sử đơn, cũ trước. events: OrderEventDto[]; actorName null = hệ thống, khách hoặc VNPay
export default function OrderEventsTimeline({ events }) {
  if (!events?.length) return <p className="so-head__sub">Chưa có lịch sử</p>;
  return (
    <ol className="ops-timeline">
      {events.map((e) => {
        const { label, tone } = ORDER_EVENT[e.type] ?? { label: e.type, tone: "neutral" };
        return (
          <li key={e.id} className={`ops-timeline__item ops-timeline__item--${tone}`}>
            <b>{label}</b>
            {e.message && <p>{e.message}</p>}
            <small>
              {formatDateTime(e.createdAt)}
              {e.actorName && ` · ${e.actorName}`}
            </small>
          </li>
        );
      })}
    </ol>
  );
}
