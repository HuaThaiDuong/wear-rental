import { ORDER_STATUS, PAY_ON_PICKUP } from "../utils/orders.js";
import "../styles/rental.css";

// <OrderStatusBadge status="CONFIRMED" />; trạng thái lạ thì hiện nguyên mã, màu xám
// awaitingPickup={isAwaitingPickupPayment(order)}: thêm nhãn phụ "Trả khi nhận đồ"
export default function OrderStatusBadge({ status, awaitingPickup = false }) {
  const s = ORDER_STATUS[status] ?? { label: status, tone: "neutral" };
  const badge = <span className={`status-badge status-badge--${s.tone}`}>{s.label}</span>;
  if (!awaitingPickup) return badge;
  return (
    <span className="status-badges">
      {badge}
      <span className={`status-badge status-badge--${PAY_ON_PICKUP.tone}`}>{PAY_ON_PICKUP.label}</span>
    </span>
  );
}
