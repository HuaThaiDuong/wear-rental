import { Link, useParams } from "react-router-dom";

// Trang tạm: chi tiết sản phẩm làm thật ở Iter2
export default function ProductDetailPage() {
  const { slug } = useParams();
  return (
    <main className="container flow-page">
      <Link className="flow-link" to="/products">← Quay lại danh sách</Link>
      <h1>{slug}</h1>
      <p>Trang chi tiết sản phẩm đang được làm (Iter2)</p>
    </main>
  );
}
