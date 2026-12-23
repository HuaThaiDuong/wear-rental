import { CUSTOMER_RISK } from "../utils/orders.js";
import "../styles/rental.css";

// Nhãn mức rủi ro của khách; khi showReasons=true liệt kê các chỉ số > 0 từ flags
export default function RiskBadge({ risk, flags, showReasons = false }) {
  const info = CUSTOMER_RISK[risk] ?? { label: risk ?? "—", tone: "neutral" };
  const reasons = [];

  if (showReasons && flags) {
    if (flags.noShowCount > 0) reasons.push(`${flags.noShowCount} lần không tới nhận`);
    if (flags.lateReturnCount > 0) reasons.push(`${flags.lateReturnCount} lần trả trễ`);
    if (flags.damageCount > 0) reasons.push(`${flags.damageCount} lần hư hỏng/mất`);
    if (flags.overdueNow) reasons.push("Đang có đơn quá hạn");
  }

  return (
    <span className="cust-risk-wrap">
      <span className={`status-badge status-badge--${info.tone}`}>{info.label}</span>
      {reasons.length > 0 && (
        <span className="cust-risk-reasons">{reasons.join(" · ")}</span>
      )}
    </span>
  );
}
