// Thông tin tĩnh ở Footer. Hotline, địa chỉ, giờ mở cửa lấy từ GET /api/stores, không để ở đây
export const site = {
  tagline: "Thuê trang phục cho mọi dịp",
  github: "https://github.com/HuaThaiDuong/wear-rental",
  email: "contact@rentwear.vn",
  columns: [
    {
      title: "Về chúng tôi",
      links: [
        { label: "Giới thiệu", to: "/about" },
        { label: "Câu hỏi thường gặp", to: "/faq" },
        { label: "Chính sách thuê & cọc", to: "/policy" },
      ],
    },
    {
      title: "Hỗ trợ",
      links: [
        { label: "Hướng dẫn đặt thuê", to: "/faq" },
        { label: "Chính sách hủy đơn", to: "/policy" },
        { label: "Thanh toán VNPay & khi nhận đồ", to: "/policy" },
      ],
    },
    {
      title: "Tài khoản",
      links: [
        { label: "Đơn thuê của tôi", to: "/account/rentals" },
        { label: "Giỏ thuê", to: "/cart" },
        { label: "Hồ sơ", to: "/account/profile" },
      ],
    },
  ],
  copyright: "© 2026 RentWear. Bảo lưu mọi quyền.",
  project: "Đồ án môn Group Project – USTH (University of Science and Technology of Hanoi)",
  notice: "Đồ án sinh viên – không kinh doanh",
};
