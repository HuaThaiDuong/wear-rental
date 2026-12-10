// File tạm: Việt Anh viết nội dung, Tuấn gắn vào form sửa sản phẩm.
// <ProductItemsTable productId={id} items={detail.items} onItemsChange={(newItems) => ...} />
// items: ItemDto[] từ GET /api/staff/products/{id}. Component tự gọi API thêm bộ đồ / đổi trạng thái
// (POST /staff/products/{id}/items, PATCH /staff/products/{id}/items/{itemId}) rồi gọi onItemsChange(danh sách mới).
export default function ProductItemsTable({ productId, items, onItemsChange }) {
  return (
    <section className="card">
      <div className="cardh">
        <h2>Bộ đồ trong kho</h2>
      </div>
      <p>Đang làm</p>
    </section>
  );
}
