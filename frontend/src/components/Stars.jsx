import "../styles/stars.css";

// Hiện điểm: <Stars value={4.6} />. Cho chọn: <Stars value={rating} onChange={setRating} />
export default function Stars({ value, onChange }) {
  if (!onChange) {
    return (
      <span className="stars" role="img" aria-label={`${value} trên 5 sao`}>
        {[1, 2, 3, 4, 5].map((n) => (
          <span key={n} aria-hidden="true" className={n <= Math.round(value) ? "is-on" : ""}>★</span>
        ))}
      </span>
    );
  }
  return (
    <span className="stars stars--input" role="radiogroup" aria-label="Số sao">
      {[1, 2, 3, 4, 5].map((n) => (
        <button
          type="button"
          key={n}
          role="radio"
          aria-checked={n === value}
          aria-label={`${n} sao`}
          className={n <= value ? "is-on" : ""}
          onClick={() => onChange(n)}
        >
          ★
        </button>
      ))}
    </span>
  );
}
