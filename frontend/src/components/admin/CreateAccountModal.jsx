import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../Modal.jsx";
import TemporaryPasswordBox from "./TemporaryPasswordBox.jsx";
import "../../styles/my-rentals.css";

// Quy tắc giống CreateAccountRequest.java ở backend
const EMAIL_RE = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const PHONE_RE = /^0[35789]\d{8}$/;
const PASSWORD_RE = /^(?=.*[A-Za-z])(?=.*\d)[\x21-\x7E]{8,64}$/;

export default function CreateAccountModal({ open, onClose, onCreated }) {
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [fullName, setFullName] = useState("");
  const [phone, setPhone] = useState("");
  const [role, setRole] = useState("STAFF");
  const [customPassword, setCustomPassword] = useState(false);
  const [password, setPassword] = useState("");

  const [submitting, setSubmitting] = useState(false);
  const [errors, setErrors] = useState({});
  const [apiError, setApiError] = useState("");
  const [createdResult, setCreatedResult] = useState(null);

  function resetAndClose() {
    setEmail("");
    setFullName("");
    setPhone("");
    setRole("STAFF");
    setCustomPassword(false);
    setPassword("");
    setErrors({});
    setApiError("");
    setCreatedResult(null);
    onClose();
  }

  function validate() {
    const next = {};
    const cleanEmail = email.trim();
    const cleanName = fullName.trim();
    const cleanPhone = phone.trim();

    if (!cleanEmail || cleanEmail.length > 255 || !EMAIL_RE.test(cleanEmail)) {
      next.email = "Email không hợp lệ";
    }
    if (cleanName.length < 2 || cleanName.length > 100) {
      next.fullName = "Họ tên từ 2 đến 100 ký tự";
    }
    if (cleanPhone && !PHONE_RE.test(cleanPhone)) {
      next.phone = "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)";
    }
    if (customPassword && !PASSWORD_RE.test(password)) {
      next.password = "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng";
    }
    return next;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    const nextErrors = validate();
    setErrors(nextErrors);
    setApiError("");
    if (Object.keys(nextErrors).length > 0) return;

    setSubmitting(true);
    try {
      const res = await api.post("/admin/accounts", {
        email: email.trim(),
        fullName: fullName.trim(),
        phone: phone.trim() || null,
        role,
        password: customPassword ? password : null,
      });
      if (res.temporaryPassword) {
        setCreatedResult(res);
        onCreated?.(res.account, "");
      } else {
        onCreated?.(res.account, "Đã tạo tài khoản");
        resetAndClose();
      }
    } catch (err) {
      if (err.code === "EMAIL_EXISTS") {
        setErrors((prev) => ({ ...prev, email: err.message }));
      } else {
        setApiError(err.message || "Không thể tạo tài khoản");
      }
    } finally {
      setSubmitting(false);
    }
  }

  const footer = createdResult ? (
    <>
      <button
        type="button"
        className="rental-btn"
        onClick={() => {
          const id = createdResult.account.id;
          resetAndClose();
          navigate(`/admin/accounts/${id}`);
        }}
      >
        Xem tài khoản
      </button>
      <button type="button" className="rental-btn rental-btn--primary" onClick={resetAndClose}>
        Đóng
      </button>
    </>
  ) : (
    <>
      <button type="button" className="rental-btn" onClick={resetAndClose} disabled={submitting}>
        Hủy
      </button>
      <button
        type="submit"
        form="create-account-form"
        className="rental-btn rental-btn--primary"
        disabled={submitting}
      >
        {submitting ? "Đang tạo..." : "Tạo tài khoản"}
      </button>
    </>
  );

  return (
    <Modal
      open={open}
      title={createdResult ? "Tạo tài khoản thành công" : "Tạo tài khoản"}
      onClose={() => {
        if (!submitting) resetAndClose();
      }}
      footer={footer}
    >
      {createdResult ? (
        <div className="acc-form">
          <p style={{ margin: 0 }}>
            Tài khoản <b>{createdResult.account.email}</b> đã được tạo
          </p>
          <TemporaryPasswordBox password={createdResult.temporaryPassword} />
        </div>
      ) : (
        <form id="create-account-form" className="acc-form" onSubmit={handleSubmit} noValidate>
          <div className="acc-form-field">
            <label htmlFor="acc-email">Email *</label>
            <input
              id="acc-email"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="nhanvien@rentwear.vn"
            />
            {errors.email && <p className="acc-err">{errors.email}</p>}
          </div>

          <div className="acc-form-field">
            <label htmlFor="acc-name">Họ tên *</label>
            <input
              id="acc-name"
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Nguyễn Văn A"
            />
            {errors.fullName && <p className="acc-err">{errors.fullName}</p>}
          </div>

          <div className="acc-form-field">
            <label htmlFor="acc-phone">Số điện thoại</label>
            <input
              id="acc-phone"
              type="tel"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              placeholder="0901234567"
            />
            {errors.phone && <p className="acc-err">{errors.phone}</p>}
          </div>

          <div className="acc-form-field">
            <label>Vai trò</label>
            <div className="acc-radios">
              <label>
                <input
                  type="radio"
                  name="acc-role"
                  value="STAFF"
                  checked={role === "STAFF"}
                  onChange={() => setRole("STAFF")}
                />
                Nhân viên
              </label>
              <label>
                <input
                  type="radio"
                  name="acc-role"
                  value="ADMIN"
                  checked={role === "ADMIN"}
                  onChange={() => setRole("ADMIN")}
                />
                Quản trị
              </label>
            </div>
          </div>

          <label className="acc-check">
            <input
              type="checkbox"
              checked={customPassword}
              onChange={(e) => {
                setCustomPassword(e.target.checked);
                if (!e.target.checked) setPassword("");
              }}
            />
            Tự đặt mật khẩu
          </label>

          {customPassword && (
            <div className="acc-form-field">
              <label htmlFor="acc-password">Mật khẩu *</label>
              <input
                id="acc-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
              {errors.password && <p className="acc-err">{errors.password}</p>}
            </div>
          )}

          {apiError && <p className="acc-err">{apiError}</p>}
        </form>
      )}
    </Modal>
  );
}
