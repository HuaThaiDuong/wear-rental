import { Link } from "react-router-dom";

export default function Footer() {
  return (
    <footer className="footer">
      <div className="container">
        <div className="footer__top">
          <div>
            <Link to="/" className="logo">rent<b>wear</b></Link>
            <p className="footer__desc">
              Cho thuê trang phục cưới, dạ hội, áo dài và cosplay. Giặt sạch trước mỗi lần thuê.
            </p>
          </div>
          <nav className="footer__links">
            <Link to="/about">Giới thiệu</Link>
            <Link to="/faq">Câu hỏi thường gặp</Link>
            <Link to="/policy" className="is-solid">Chính sách thuê &amp; cọc</Link>
          </nav>
        </div>
        <div className="footer__bottom">
          <span>© 2026 RentWear · Đồ án Group Project – USTH</span>
          {/* TODO: điền địa chỉ / SĐT / email thật */}
          <span>[Địa chỉ] · [Số điện thoại] · [Email]</span>
        </div>
      </div>
    </footer>
  );
}
