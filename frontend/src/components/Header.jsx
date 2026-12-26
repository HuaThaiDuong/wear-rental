import { useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../api/client.js";
import { useAuth } from "../auth/AuthContext.jsx";
import { homePathFor } from "../auth/redirect.js";
import { useCart } from "../cart/CartContext.jsx";
import { toQuery } from "../utils/query.js";
import Icon from "./Icon.jsx";
import usthLogo from "../assets/usth-logo.png";

// Đóng popup (setOpen(false)) khi bấm ra ngoài ref hoặc nhấn phím Escape
function useDismiss(open, ref, setOpen) {
  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event) => {
      if (ref.current && !ref.current.contains(event.target)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event) => {
      if (event.key === "Escape") {
        setOpen(false);
      }
    };

    document.addEventListener("mousedown", handleMouseDown);
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("mousedown", handleMouseDown);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [open, ref, setOpen]);
}

// Ô tìm ở giữa Header (ẩn dưới 1024px). key: URL đổi từ khóa thì ô hiện đúng từ khóa đó
function HeaderSearch() {
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [searchParams] = useSearchParams();
  const onList = pathname === "/products";
  const q = onList ? searchParams.get("q") ?? "" : "";

  const handleSubmit = (event) => {
    event.preventDefault();
    const text = new FormData(event.currentTarget).get("q").trim();
    // Đang ở /products: đổi từ khóa vẫn giữ ngày đã chọn
    const dates = onList && { start: searchParams.get("start"), end: searchParams.get("end") };
    navigate(`/products${toQuery({ q: text, ...dates })}`);
  };

  return (
    <form className="header__search" role="search" onSubmit={handleSubmit}>
      <Icon name="i-search" size={17} />
      <input
        key={q}
        name="q"
        type="search"
        defaultValue={q}
        maxLength={100}
        aria-label="Tìm trang phục"
        placeholder="Tìm váy cưới, vest, áo dài..."
        autoComplete="off"
      />
    </form>
  );
}

export default function Header() {
  const [showPartnerLogo, setShowPartnerLogo] = useState(false);
  const [open, setOpen] = useState(false);
  const menuRef = useRef(null);
  const { user, loading, logout } = useAuth();
  const { count } = useCart();

  // Dropdown cửa hàng: chỉ gọi API khi mở lần đầu (lỗi thì lần mở sau gọi lại)
  const [storeOpen, setStoreOpen] = useState(false);
  const [stores, setStores] = useState(null); // null = chưa tải xong
  const [storeError, setStoreError] = useState("");
  const storeRef = useRef(null);
  const storesRequested = useRef(false);

  useDismiss(open, menuRef, setOpen);
  useDismiss(storeOpen, storeRef, setStoreOpen);

  const toggleStore = () => {
    setStoreOpen(!storeOpen);
    if (storeOpen || storesRequested.current) return;
    storesRequested.current = true;
    setStoreError("");
    api
      .get("/stores")
      .then(setStores)
      .catch((err) => {
        storesRequested.current = false;
        setStoreError(err?.message || "Lỗi không xác định");
      });
  };

  const canManage = user && (user.role === "STAFF" || user.role === "ADMIN");

  return (
    <header className="header">
      <div className="header__inner">
        <Link to="/" className="logo" aria-label="RentWear - trang chủ">
          rent<b>wear</b>
        </Link>
        <HeaderSearch />
        <div className="header__actions">
          <div className="store-menu" ref={storeRef}>
            <button
              type="button"
              className="btn-ghost"
              title="Thông tin cửa hàng"
              aria-expanded={storeOpen}
              aria-controls="store-menu-panel"
              onClick={toggleStore}
            >
              <Icon name="i-pin" size={16} />
              <span className="header__store-label">{stores?.[0]?.name ?? "Cửa hàng"}</span>
              <Icon name="i-chevron-down" size={14} />
            </button>
            {storeOpen && (
              <div className="store-menu__panel" id="store-menu-panel">
                {storeError ? (
                  <p className="store-menu__error" role="alert">
                    Không tải được thông tin cửa hàng: {storeError}
                  </p>
                ) : stores === null ? (
                  <p className="store-menu__muted">Đang tải...</p>
                ) : stores.length === 0 ? (
                  <p className="store-menu__muted">Chưa có thông tin cửa hàng</p>
                ) : (
                  stores.map((s) => (
                    <div className="store-menu__store" key={s.id}>
                      <strong className="store-menu__name">{s.name}</strong>
                      <p>{[s.address, s.city].filter(Boolean).join(", ")}</p>
                      {s.openingHours && <p className="store-menu__muted">Giờ mở cửa: {s.openingHours}</p>}
                      {s.phone && (
                        <p className="store-menu__muted">
                          Điện thoại: <a className="store-menu__link" href={`tel:${s.phone}`}>{s.phone}</a>
                        </p>
                      )}
                      {s.mapUrl && (
                        <a className="store-menu__link" href={s.mapUrl} target="_blank" rel="noreferrer">
                          Xem bản đồ
                        </a>
                      )}
                    </div>
                  ))
                )}
                <Link className="store-menu__link store-menu__about" to="/about" onClick={() => setStoreOpen(false)}>
                  Xem trang Giới thiệu
                </Link>
              </div>
            )}
          </div>
          {!canManage && (
            <Link to="/cart" className="btn-ghost btn-ghost--icon cart-icon" aria-label="Giỏ thuê">
              <Icon name="i-cart" size={18} />
              {count > 0 && <span className="cart-icon__count">{count}</span>}
            </Link>
          )}
          {!loading && (
            user ? (
              <div className="user-menu" ref={menuRef}>
                <button
                  type="button"
                  className="btn-white user-menu__trigger"
                  aria-haspopup="menu"
                  aria-expanded={open}
                  onClick={() => setOpen((prev) => !prev)}
                >
                  <span className="user-menu__name">{user.fullName}</span>
                  <Icon name="i-chevron-down" size={14} />
                </button>
                {open && (
                  <div className="user-menu__panel" role="menu">
                    <Link
                      className="user-menu__item"
                      role="menuitem"
                      to="/account/profile"
                      onClick={() => setOpen(false)}
                    >
                      Hồ sơ
                    </Link>
                    <Link
                      className="user-menu__item"
                      role="menuitem"
                      to="/account/password"
                      onClick={() => setOpen(false)}
                    >
                      Đổi mật khẩu
                    </Link>
                    {user.role === "CUSTOMER" && (
                      <Link
                        className="user-menu__item"
                        role="menuitem"
                        to="/account/rentals"
                        onClick={() => setOpen(false)}
                      >
                        Đơn thuê của tôi
                      </Link>
                    )}
                    {user.role === "STAFF" && (
                      <Link
                        className="user-menu__item"
                        role="menuitem"
                        to="/account/messages"
                        onClick={() => setOpen(false)}
                      >
                        Tin nhắn
                      </Link>
                    )}
                    {canManage && (
                      <Link
                        className="user-menu__item"
                        role="menuitem"
                        to={homePathFor(user.role)}
                        onClick={() => setOpen(false)}
                      >
                        Trang quản lý
                      </Link>
                    )}
                    <button
                      type="button"
                      className="user-menu__item user-menu__item--danger"
                      role="menuitem"
                      onClick={() => {
                        setOpen(false);
                        logout();
                      }}
                    >
                      Đăng xuất
                    </button>
                  </div>
                )}
              </div>
            ) : (
              <Link className="btn-white btn-white--solid" to="/login">Đăng nhập</Link>
            )
          )}
          <button type="button" className="header__partner-logo-button" aria-label="Phóng to logo USTH" onClick={() => setShowPartnerLogo(true)}>
            <img className="header__partner-logo" src={usthLogo} alt="USTH Vietnam France University" />
          </button>
        </div>
      </div>
      {showPartnerLogo && <div className="logo-viewer" role="presentation" onClick={() => setShowPartnerLogo(false)}>
        <div className="logo-viewer__content" role="dialog" aria-modal="true" aria-label="Logo USTH" onClick={(event) => event.stopPropagation()}>
          <button type="button" className="logo-viewer__close" aria-label="Đóng ảnh" onClick={() => setShowPartnerLogo(false)}>×</button>
          <img src={usthLogo} alt="USTH Vietnam France University" />
        </div>
      </div>}
    </header>
  );
}
