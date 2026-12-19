// Nội dung trang Câu hỏi thường gặp (/faq) – Thế Anh phụ trách.
// answer(v): v(code) trả giá trị chính sách đã định dạng (vd "50%", "48 giờ"),
// hoặc "theo chính sách thuê" nếu chưa tải được. KHÔNG viết cứng số ngày/phần trăm.
export const FAQ_ITEMS = [
  {
    question: "Thuê tối thiểu và tối đa bao nhiêu ngày?",
    answer: (v) =>
      `Mỗi đơn thuê tối thiểu ${v("MIN_RENTAL_DAYS")}, tối đa ${v("MAX_RENTAL_DAYS")}, tính từ ngày nhận đến ngày trả. ` +
      `Nếu cần thuê dài hơn, bạn vui lòng liên hệ cửa hàng để được hỗ trợ.`,
  },
  {
    question: "Tiền cọc là bao nhiêu và khi nào được hoàn?",
    answer: (v) =>
      `Mức cọc khác nhau theo từng trang phục và được ghi rõ trên thẻ sản phẩm. ` +
      `Tiền cọc được hoàn trong ${v("DEPOSIT_REFUND_DAYS")} sau khi cửa hàng kiểm tra đồ bạn trả.`,
  },
  {
    question: "Sau khi đặt, đồ được giữ cho tôi bao lâu?",
    answer: (v) =>
      `Sau khi bấm đặt, trang phục được giữ cho bạn trong ${v("CHECKOUT_HOLD_MINUTES")} để thanh toán hoặc chọn trả khi nhận đồ. ` +
      `Quá thời gian này, đồ sẽ được mở lại cho khách khác.`,
  },
  {
    question: "Trả đồ trễ thì sao?",
    answer: (v) =>
      `Mỗi ngày trả trễ tính thêm ${v("LATE_FEE_PERCENT_PER_DAY")} giá thuê một ngày của trang phục đó. ` +
      `Nếu biết trước sẽ trễ, bạn nên báo cửa hàng sớm để được sắp xếp.`,
  },
  {
    question: "Tôi có hủy đơn được không?",
    answer: (v) =>
      `Có. Hủy trước giờ nhận đồ ít nhất ${v("FREE_CANCEL_HOURS")} thì được hoàn toàn bộ tiền thuê và tiền cọc. ` +
      `Hủy muộn hơn thời hạn đó sẽ thu phí ${v("CANCEL_FEE_PERCENT")} trên tiền thuê.`,
  },
  {
    question: "Đồ có được giặt sạch không? Tôi có phải giặt trước khi trả?",
    answer: () =>
      `Mọi trang phục đều được giặt và kiểm tra trước mỗi lần cho thuê. ` +
      `Bạn không cần giặt trước khi trả, chỉ cần trả đúng hẹn và giữ đồ không bị hư hỏng.`,
  },
  {
    question: "Nếu đồ bị bẩn nặng, rách hoặc mất thì sao?",
    answer: () =>
      `Cửa hàng kiểm tra đồ khi nhận lại. Vết bẩn thông thường không tính phí. ` +
      `Vết bẩn khó tẩy hoặc hư hỏng cần sửa sẽ trừ chi phí xử lý vào tiền cọc; mất đồ sẽ đền theo giá trị trang phục.`,
  },
  {
    question: "Tôi có được thử đồ trước khi thuê không?",
    answer: () =>
      `Bạn có thể đến cửa hàng để xem và thử trực tiếp trước khi đặt. ` +
      `Khi nhận đồ, bạn nên mặc thử ngay tại quầy; nếu chưa vừa, cửa hàng sẽ đổi size khi còn bộ phù hợp.`,
  },
  {
    question: "Làm sao chọn đúng size?",
    answer: () =>
      `Mỗi sản phẩm ghi rõ các size đang có. Bạn có thể lưu số đo (chiều cao, cân nặng, vòng ngực, eo, hông) ` +
      `trong trang Hồ sơ để tiện tham khảo khi chọn đồ.`,
  },
  {
    question: "Tôi nhận và trả đồ ở đâu?",
    answer: () =>
      `Bạn nhận và trả đồ tại cửa hàng RentWear. ` +
      `Địa chỉ, giờ mở cửa và số điện thoại có ở nút cửa hàng đầu trang và trang Giới thiệu.`,
  },
  {
    question: "Tôi có cần tài khoản để thuê đồ không?",
    answer: () =>
      `Bạn có thể xem trang phục mà không cần đăng nhập. ` +
      `Để đặt thuê, bạn cần tạo tài khoản và đăng nhập.`,
  },
  {
    question: "RentWear cho thuê những loại trang phục nào?",
    answer: () =>
      `Chúng tôi cho thuê váy cưới, vest, áo dài, dạ hội, cosplay, đồ trẻ em, phụ kiện và combo. ` +
      `Bạn có thể lọc theo danh mục để xem nhanh từng loại.`,
  },
  {
    question: "Tôi có thể tìm đồ theo dịp không?",
    answer: () =>
      `Có. Mỗi trang phục được gắn với các dịp phù hợp như cưới hỏi, tốt nghiệp, lễ hội. ` +
      `Bạn chọn dịp để xem các bộ phù hợp.`,
  },
  {
    question: "Tiền thuê được tính như thế nào?",
    answer: () =>
      `Tiền thuê tính theo giá thuê mỗi ngày của trang phục và số ngày bạn thuê. ` +
      `Tiền cọc được tính riêng và hoàn lại sau khi trả đồ.`,
  },
  {
    question: "Tôi có thể thuê nhiều bộ trong một đơn không?",
    answer: () =>
      `Có. Bạn thêm các trang phục muốn thuê vào giỏ hàng rồi đặt cùng lúc.`,
  },
  {
    question: "Khi nào tôi phải thanh toán?",
    answer: (v) =>
      `Có 2 cách trả tiền thuê và tiền cọc: thanh toán qua VNPay khi đặt, hoặc trả tại cửa hàng khi nhận đồ. ` +
      `Sau khi đặt, bạn có ${v("CHECKOUT_HOLD_MINUTES")} để chọn một trong hai cách; quá thời gian này đơn sẽ hết hạn.`,
  },
  {
    question: "Tôi có thể nhận đồ ngay trong ngày không?",
    // Chính sách là số giờ ("18 giờ"), câu này cần giờ đồng hồ ("18:00")
    answer: (v) =>
      `Có thể nhận đồ ngay trong ngày nếu đặt trước ${v("SAME_DAY_CUTOFF_HOUR").replace(" giờ", ":00")} ` +
      `và trang phục đang có sẵn ở cửa hàng. Đặt muộn hơn thì ngày nhận sớm nhất là ngày mai.`,
  },
  {
    question: "Tôi muốn thuê thêm ngày thì làm sao?",
    answer: (v) =>
      `Bạn vui lòng liên hệ cửa hàng trước ngày trả để được kiểm tra lịch và hỗ trợ. ` +
      `Tổng thời gian thuê không vượt quá ${v("MAX_RENTAL_DAYS")}.`,
  },
  {
    question: "Vì sao tôi không chọn được size hoặc ngày mình muốn?",
    answer: () =>
      `Có thể size đó đã được đặt hết trong khoảng ngày bạn chọn. ` +
      `Bạn thử đổi ngày thuê hoặc chọn size khác.`,
  },
  {
    question: "Tôi cần hỏi thêm thì liên hệ ở đâu?",
    answer: () =>
      `Bạn có thể đến trực tiếp cửa hàng để được tư vấn. ` +
      `Địa chỉ cửa hàng có ở trang Giới thiệu, chi tiết điều khoản thuê có ở trang Chính sách thuê.`,
  },
];
