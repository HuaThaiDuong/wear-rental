import { subBanners } from "../data/banners.js";
import Banner from "./home/Banner.jsx";

// Hàng banner phụ ở trang chủ
export default function PromoCards() {
  return (
    <section className="sub-banners" aria-label="Bộ sưu tập và chính sách">
      {subBanners.map((banner) => <Banner key={banner.title} banner={banner} small />)}
    </section>
  );
}
