import { Link } from "react-router-dom";

export default function NotFoundPage() {
  return (
    <main className="container flow-page">
      <div className="flow-empty">
        <h2>Không tìm thấy trang</h2>
        <Link className="btn-primary" to="/">Về trang chủ</Link>
      </div>
    </main>
  );
}
