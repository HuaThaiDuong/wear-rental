import { ORDER_STATUS } from "../utils/orders.js";
import "../styles/rental.css";

// <OrderStatusBadge status="CONFIRMED" />; trạng thái lạ thì hiện nguyên mã, màu xám
export default function OrderStatusBadge({ status }) {
  const s = ORDER_STATUS[status] ?? { label: status, tone: "neutral" };
  return <span className={`status-badge status-badge--${s.tone}`}>{s.label}</span>;
}
