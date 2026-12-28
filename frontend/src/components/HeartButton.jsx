import { useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import { useWishlist } from "../wishlist/WishlistContext.jsx";
import Icon from "./Icon.jsx";
import "../styles/heart-button.css";

// Nút tim. Nằm trong thẻ <Link> của ProductCard nên phải chặn click lan ra link.
export default function HeartButton({ productId, productName }) {
  const { user } = useAuth();
  const { ids, toggle } = useWishlist();
  const navigate = useNavigate();
  const location = useLocation();

  if (user && user.role !== "CUSTOMER") return null; // nhân viên, admin không có yêu thích
  const liked = ids.has(productId);

  const handleClick = (event) => {
    event.preventDefault();
    event.stopPropagation();
    if (!user) {
      navigate(`/login?redirect=${encodeURIComponent(location.pathname + location.search)}`);
      return;
    }
    toggle(productId).catch(console.warn);
  };

  return (
    <button
      type="button"
      className={`heart${liked ? " is-on" : ""}`}
      aria-pressed={liked}
      aria-label={`${liked ? "Bỏ thích" : "Yêu thích"} ${productName}`}
      onClick={handleClick}
    >
      <Icon name="i-heart" size={18} />
    </button>
  );
}
