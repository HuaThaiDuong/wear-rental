import { Link } from "react-router-dom";

export default function StatCard({ label, value, tone = "default", sub, to }) {
  const toneClass =
    tone === "danger"
      ? "dh-stat--danger"
      : tone === "success"
        ? "dh-stat--success"
        : "";

  const body = (
    <div className={`kpi dh-stat ${toneClass}`}>
      <small>{label}</small>
      <b className="num">{value}</b>
      {sub && <span className="dh-stat-sub">{sub}</span>}
    </div>
  );

  if (to) {
    return (
      <Link className="dh-stat-link" to={to}>
        {body}
      </Link>
    );
  }
  return body;
}
