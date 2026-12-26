import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../api/client.js";
import { site } from "../data/site.js";

export default function Footer() {
  const [store, setStore] = useState(null);

  // Lỗi thì giữ null → ẩn khối Liên hệ
  useEffect(() => {
    let cancelled = false;
    api.get("/stores")
      .then((data) => { if (!cancelled) setStore(data?.[0] ?? null); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, []);

  return (
    <footer className="footer">
      <div className="container">
        <div className="footer__top">
          <div>
            <Link to="/" className="logo" aria-label="RentWear - trang chủ">rent<b>wear</b></Link>
            <p className="footer__text">{site.tagline}</p>
            <a className="footer__pill" href={site.github} target="_blank" rel="noreferrer">GitHub</a>
          </div>

          {store && (
            <div>
              <h2 className="footer__title">Liên hệ</h2>
              <ul className="footer__list">
                {store.phone && <li>Hotline: <a href={`tel:${store.phone}`}>{store.phone}</a></li>}
                <li>Email: <a href={`mailto:${site.email}`}>{site.email}</a></li>
                <li>Địa chỉ: {[store.address, store.city].filter(Boolean).join(", ")}</li>
                {store.openingHours && <li>Giờ mở cửa: {store.openingHours}</li>}
              </ul>
            </div>
          )}

          {site.columns.map(({ title, links }) => (
            <nav key={title} aria-label={title}>
              <h2 className="footer__title">{title}</h2>
              <ul className="footer__list">
                {links.map(({ label, to }) => (
                  <li key={label}><Link to={to}>{label}</Link></li>
                ))}
              </ul>
            </nav>
          ))}
        </div>

        <div className="footer__bottom">
          <div>
            <p>{site.copyright}</p>
            <small>{site.project}</small>
          </div>
          <span className="footer__notice">{site.notice}</span>
        </div>
      </div>
    </footer>
  );
}
