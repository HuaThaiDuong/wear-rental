# Skill: xử lý ảnh sản phẩm (process_images.py)

Script này biến ảnh gốc thành ảnh sản phẩm thống nhất để backend phục vụ dưới `/images/products/`.

## Input
- `manual-images/`: ảnh gốc (.webp/.png/.jpg). Thư mục này không commit (đã có trong .gitignore).
- `skills/images.json`: danh sách ảnh cần tạo. Mỗi phần tử có một trong các dạng sau:
  - `{"out": "<slug>-<n>.webp", "src": "1.webp"}`: dùng 1 ảnh.
  - thêm `"crop": [x0, y0, x1, y1]` để cắt một vùng trước khi xử lý (dùng cho ảnh ghép).
  - thêm `"trim": true` để cắt khoảng trắng thừa (dùng cho `size-vest.png`).
  - `{"out": ..., "compose": [{"src": ...}, {"src": ..., "crop": [...]}]}`: ghép nhiều ảnh cạnh nhau (dùng cho ảnh combo).

## Output
- `backend/src/main/resources/static/images/products/<slug>-<n>.webp`, trong đó n = 1 là ảnh chính.
- Mỗi ảnh được pad về tỉ lệ 1:1 bằng nền trắng (không crop mất người), resize 800x800 và lưu WebP quality 85. Nếu file vẫn ≥ 150KB thì giảm dần quality, thấp nhất 60. Ảnh động chỉ lấy khung đầu.
- Mỗi ảnh xử lý xong được ghi một dòng vào `state/run.log`.

## Cách chạy (từ thư mục gốc repo)
```bash
pip install pillow
timeout 300 python skills/process_images.py           # bỏ qua ảnh đã có (chạy lại được khi bị ngắt giữa chừng)
timeout 300 python skills/process_images.py --force   # xử lý lại toàn bộ
```
- Bộ nhớ: `Image.MAX_IMAGE_PIXELS = 40M` chặn ảnh quá lớn. Trên Linux/macOS script tự đặt thêm giới hạn cứng 2GB.
- Sau khi chạy, script kiểm tra mọi ảnh trong manifest có đúng 800x800 và < 150KB không. Nếu sai sẽ dừng với AssertionError.

## Bổ sung ảnh cho sản phẩm chưa có ảnh
Danh sách sản phẩm và tên file cần lưu nằm trong `state/missing_images.md`.
1. Lưu ảnh vào `manual-images/<slug>-1.webp`.
2. Thêm vào `skills/images.json` dòng `{"out": "<slug>-1.webp", "src": "<slug>-1.webp"}`, rồi chạy script.
3. Tạo file seed mới `db/seed/V<n>__add_product_images.sql` để INSERT `product_media`, với `is_primary = true` và `sort_order = 0`.
   Không sửa `V4__seed_products.sql`: Flyway sẽ báo lỗi checksum với các DB đã chạy file này.
