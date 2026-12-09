import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import { homePathFor } from "../auth/redirect.js";
import Icon from "./Icon.jsx";
import usthLogo from "../assets/usth-logo.png";

export default function Header() {
  const [showPartnerLogo, setShowPartnerLogo] = useState(false);
  const [open, setOpen] = useState(false);
  const menuRef = useRef(null);
  const { user, loading, logout } = useAuth();

  // Đóng menu khi bấm ra ngoài hoặc nhấn phím Escape
  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event) => {
      if (menuRef.current && !menuRef.current.contains(event.target)) {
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
  }, [open]);

  const canManage = user && (user.role === "STAFF" || user.role === "ADMIN");

  return (
    <header className="header">
      <div className="container header__inner">
        <Link to="/" className="logo" aria-label="RentWear - trang chủ">
          rent<b>wear</b>
        </Link>
        <div className="header__actions">
          {/* TODO: mở dropdown danh sách cửa hàng khi có API */}
          <button type="button" className="btn-ghost" aria-haspopup="listbox">
            <Icon name="i-pin" size={16} />
            <span className="header__store-label">Chọn cửa hàng</span>
            <Icon name="i-chevron-down" size={14} />
          </button>
          <Link to="/orders" className="btn-ghost btn-ghost--icon" aria-label="Đơn thuê">
            <Icon name="i-cart" size={18} />
          </Link>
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
              <Link className="btn-white" to="/login">Đăng nhập</Link>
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
