// Nhãn tiếng Việt và màu (tone → class .status-badge--<tone> trong styles/rental.css), contract mục 4.
// Mọi map cùng dạng { KEY: { label, tone? } }; đọc bằng MAP[key]?.label.

export const ORDER_STATUS = {
  PENDING_PAYMENT: { label: "Chờ thanh toán", tone: "warning" },
  CONFIRMED: { label: "Đã xác nhận", tone: "info" },
  PICKED_UP: { label: "Đang thuê", tone: "primary" },
  RETURNED: { label: "Đã trả đồ", tone: "success" },
  COMPLETED: { label: "Hoàn tất", tone: "success" },
  CANCELLED: { label: "Đã hủy", tone: "danger" },
  EXPIRED: { label: "Hết hạn thanh toán", tone: "neutral" },
};

// Nhãn phụ cạnh trạng thái đơn, chỉ hiện khi isAwaitingPickupPayment(order)
export const PAY_ON_PICKUP = { label: "Trả khi nhận đồ", tone: "warning" };

// Đơn khách chọn trả khi nhận đồ mà cửa hàng chưa thu tiền (payOnPickup vẫn true sau khi đã thu).
// Dùng được với OrderDto, OrderSummaryDto, StaffOrderRow, StaffOrderDetail
export function isAwaitingPickupPayment(order) {
  return order.status === "CONFIRMED" && order.payOnPickup && !order.paidAt;
}

export const ORDER_CHANNEL = {
  ONLINE: { label: "Đặt online" },
  WALK_IN: { label: "Tại quầy" },
};

export const PAYMENT_TYPE = {
  CHARGE: { label: "Thu" },
  REFUND: { label: "Hoàn tiền" },
};

export const PAYMENT_METHOD = {
  PAYOS: { label: "QR PayOS" },
  VNPAY: { label: "VNPay" },
  CASH: { label: "Tiền mặt" },
  BANK_TRANSFER: { label: "Chuyển khoản" },
};

export const PAYMENT_STATUS = {
  PENDING: { label: "Chờ xử lý", tone: "warning" },
  PAID: { label: "Đã thanh toán", tone: "success" },
  CANCELLED: { label: "Đã hủy", tone: "danger" },
  EXPIRED: { label: "Hết hạn", tone: "neutral" },
};

// Tab "Đơn thuê của tôi" (contract 7.2). Gửi API: status=tab.statuses.join(","); [] = tất cả
export const CUSTOMER_TABS = [
  { key: "all", label: "Tất cả", statuses: [] },
  { key: "pending", label: "Chờ thanh toán", statuses: ["PENDING_PAYMENT"] },
  { key: "confirmed", label: "Sắp nhận", statuses: ["CONFIRMED"] },
  { key: "renting", label: "Đang thuê", statuses: ["PICKED_UP"] },
  { key: "done", label: "Đã xong", statuses: ["RETURNED", "COMPLETED"] },
  { key: "cancelled", label: "Đã hủy", statuses: ["CANCELLED", "EXPIRED"] },
];

// Giống CUSTOMER_TABS, cùng key, chỉ đổi nhãn "Sắp nhận" → "Đã xác nhận"
export const STAFF_TABS = CUSTOMER_TABS.map((tab) =>
  tab.key === "confirmed" ? { ...tab, label: "Đã xác nhận" } : tab
);

// CartItemDto.problem (contract mục 4). NOT_ENOUGH_ITEMS cần số bộ: dùng cartProblemLabel(item)
export const CART_PROBLEM = {
  PRODUCT_HIDDEN: { label: "Sản phẩm tạm ngừng cho thuê" },
  DATES_EXPIRED: { label: "Ngày thuê không còn hợp lệ, hãy chọn lại" },
  NOT_ENOUGH_ITEMS: { label: "Không đủ bộ trống" },
};

// Nhãn lỗi của một dòng giỏ; null nếu dòng đặt được
export function cartProblemLabel(item) {
  if (!item.problem) return null;
  if (item.problem === "NOT_ENOUGH_ITEMS") return `Chỉ còn ${item.freeCount} bộ trống`;
  return CART_PROBLEM[item.problem]?.label ?? item.problem;
}
