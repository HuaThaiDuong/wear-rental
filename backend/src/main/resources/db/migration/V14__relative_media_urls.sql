-- V14: link ảnh/icon do dữ liệu demo (V4, V9) lưu cứng 'http://localhost:8080/images/...'
-- → đổi thành đường dẫn tương đối '/images/...'. API ghép lại với app.public-base-url (MediaUrls).
-- Chỉ đụng các dòng bắt đầu bằng 'http://localhost:8080/'; link ngoài giữ nguyên.
-- KHÔNG sửa file này sau khi đã chạy.

UPDATE product_media
SET url = substr(url, length('http://localhost:8080/'))
WHERE url LIKE 'http://localhost:8080/%';

UPDATE categories
SET icon_url = substr(icon_url, length('http://localhost:8080/'))
WHERE icon_url LIKE 'http://localhost:8080/%';
