import { Link } from "react-router-dom";

export default function ForbiddenPage() {
  return (
    <main className="container flow-page">
      <div className="flow-empty">
        <h2>Bạn không có quyền truy cập trang này</h2>
        <Link className="btn-primary" to="/">Về trang chủ</Link>
      </div>
    </main>
  );
}
