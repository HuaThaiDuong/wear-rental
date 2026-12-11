// Nội dung FAQ – Thế Anh phụ trách. // TODO: nội dung Thế Anh
// answer(v): v(code) trả giá trị chính sách đã định dạng hoặc "theo chính sách thuê"
export const FAQ_ITEMS = [
  {
    question: "Thuê tối thiểu mấy ngày?",
    answer: (v) =>
      `Mỗi đơn thuê tối thiểu ${v("MIN_RENTAL_DAYS")} và tối đa ${v("MAX_RENTAL_DAYS")}, tính từ ngày nhận đến ngày trả. Muốn thuê dài hơn, bạn vui lòng liên hệ cửa hàng.`,
  },
  {
    question: "Đặt cọc bao nhiêu?",
    answer: (v) =>
      `Mức cọc theo từng sản phẩm, xem trên trang sản phẩm. Tiền cọc được hoàn trong ${v("DEPOSIT_REFUND_DAYS")} sau khi cửa hàng kiểm tra đồ trả.`,
  },
  {
    question: "Trả trễ thì sao?",
    answer: (v) => `Mỗi ngày trả trễ tính thêm ${v("LATE_FEE_PERCENT_PER_DAY")} trên giá thuê một ngày.`,
  },
  {
    question: "Hủy đơn được không?",
    answer: (v) =>
      `Được. Hủy trước giờ nhận đồ ít nhất ${v("FREE_CANCEL_HOURS")} thì được hoàn toàn bộ tiền thuê và tiền cọc. Hủy muộn hơn sẽ thu phí ${v("CANCEL_FEE_PERCENT")} trên tiền thuê.`,
  },
  {
    question: "Đồ bị bẩn/hư thì sao?",
    answer: () =>
      "Bạn không cần giặt đồ trước khi trả. Vết bẩn khó tẩy hoặc hư hỏng sẽ tính phí và trừ vào tiền cọc, mất đồ đền theo giá trị. Chi tiết xem Chính sách thuê.",
  },
  {
    question: "Có thử đồ trước không?",
    answer: () => "Có. Bạn có thể đến cửa hàng để thử trực tiếp trước khi đặt thuê.",
  },
];
