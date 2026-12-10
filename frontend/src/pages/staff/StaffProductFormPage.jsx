import { useParams } from "react-router-dom";

// File tạm: Tuấn viết nội dung. Dùng chung cho /staff/products/new và /staff/products/:id/edit
export default function StaffProductFormPage() {
  const { id } = useParams();
  return (
    <>
      <div className="ph">
        <h1>{id ? "Sửa sản phẩm" : "Thêm sản phẩm"}</h1>
      </div>
      <p>Đang làm</p>
    </>
  );
}
