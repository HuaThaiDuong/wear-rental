import { Link } from "react-router-dom";
import Icon from "../Icon.jsx";

// Khung chung cho slide của HeroCarousel và banner phụ. banner là một phần tử trong data/banners.js
export default function Banner({ banner, small = false, lazy = true }) {
  const { title, description, cta, link, gradient, image, position } = banner;
  return (
    <div className={small ? "banner banner--small" : "banner"} style={{ background: gradient }}>
      <div className="banner__text">
        <h2>{title}</h2>
        <p>{description}</p>
        <Link className="banner__cta" to={link} aria-label={`${cta}: ${title}`}>{cta} →</Link>
      </div>
      <div className="banner__media">
        {image ? (
          <img src={image} alt={title} style={{ objectPosition: position }} loading={lazy ? "lazy" : "eager"} />
        ) : (
          <Icon name="i-hanger" size={small ? 36 : 72} />
        )}
      </div>
    </div>
  );
}
