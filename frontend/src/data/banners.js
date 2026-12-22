// Banner trang chủ. link: slug lấy từ GET /api/categories và /api/occasions.
// image: để trống thì hiện khung giữ chỗ; có ảnh thì đặt file ở public/banners/ và ghi "/banners/ten-file.webp"

export const heroBanners = [
  {
    title: "Mùa cưới 2026",
    description: "Váy cưới, vest chú rể, đồ phù dâu. Đặt sớm để giữ đúng size.",
    cta: "Xem ngay",
    link: "/products?occasion=dam-cuoi",
    gradient: "linear-gradient(110deg, #093e06 30%, #4f9a4b)",
    image: "/banners/cuoi.webp",
    credit: "Ảnh: sản phẩm RentWear",
  },
  {
    title: "Áo dài Tết",
    description: "Áo dài truyền thống, cách tân cho cả nhà. Chọn mẫu trước Tết.",
    cta: "Xem ngay",
    link: "/products?category=ao-dai",
    gradient: "linear-gradient(110deg, #0a4a45 30%, #3f9c8c)",
    image: "/banners/ao-dai.webp",
    credit: "Ảnh: sản phẩm RentWear",
  },
  {
    title: "Thuê từ hôm nay – nhận ngay tại cửa hàng",
    description: "Đặt online, nhận đồ trong ngày. Trả qua VNPay hoặc khi nhận đồ.",
    cta: "Xem ngay",
    link: "/products",
    gradient: "linear-gradient(110deg, #3c5209 30%, #93ad3a)",
    image: "/banners/nhan-ngay.webp",
    credit: "Ảnh: Pexels / Ksenia Chernaya",
  },
];

export const subBanners = [
  {
    title: "Tiệc & dạ hội",
    description: "Đầm đuôi cá, ren, kim sa cho prom, gala, tiệc công ty.",
    cta: "Xem ngay",
    link: "/products?occasion=tiec-da-hoi",
    gradient: "linear-gradient(110deg, #16382f 30%, #4c8672)",
    image: "/banners/da-hoi.webp",
    credit: "Ảnh: sản phẩm RentWear",
  },
  {
    title: "Cosplay & hóa trang",
    description: "Cổ trang, anime, Halloween và lễ hội.",
    cta: "Xem ngay",
    link: "/products?occasion=hoa-trang",
    gradient: "linear-gradient(110deg, #2b4a0c 30%, #7a9c3f)",
    image: "/banners/cosplay.webp",
    credit: "Ảnh: sản phẩm RentWear",
  },
  {
    title: "Hủy đơn miễn phí",
    description: "Hủy trước hạn, hoàn đủ tiền thuê và tiền cọc.",
    cta: "Xem chính sách",
    link: "/policy",
    gradient: "linear-gradient(110deg, #0f4a1f 30%, #4c9a5f)",
    image: "/banners/huy-mien-phi.webp",
    credit: "Hình minh họa: RentWear",
  },
];
