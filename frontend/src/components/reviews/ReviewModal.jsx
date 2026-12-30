import "../../styles/my-rentals.css";
import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import Modal from "../Modal.jsx";
import Stars from "../Stars.jsx";

export default function ReviewModal({ open, onClose, orderId, productId, productName, onSubmitted }) {
  const [rating, setRating] = useState(0);
  const [content, setContent] = useState("");
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (open) {
      setRating(0);
      setContent("");
      setError("");
    }
  }, [open, productId]);

  async function submit() {
    if (!rating || saving) return;
    setSaving(true);
    setError("");
    try {
      const line = await api.post(`/me/orders/${orderId}/reviews`, {
        productId, rating, content: content.trim() || null,
      });
      onSubmitted(line);
      onClose();
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <Modal open={open} title={`Đánh giá ${productName}`} onClose={() => { if (!saving) onClose(); }}
      footer={<button type="button" className="rental-btn rental-btn--primary" disabled={!rating || saving} onClick={submit}>{saving ? "Đang gửi..." : "Gửi"}</button>}>
      <div className="review-modal">
        <p>Chọn số sao</p>
        <Stars value={rating} onChange={setRating} />
        <label htmlFor="review-content">Nội dung (không bắt buộc)</label>
        <textarea id="review-content" value={content} maxLength={1000} rows={4}
          onChange={(event) => setContent(event.target.value)} />
        <small>{content.length}/1000 ký tự</small>
        <small>Đánh giá gửi rồi không sửa được</small>
        {error && <p role="alert" className="review-error">{error}</p>}
      </div>
    </Modal>
  );
}
