import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import TemporaryPasswordBox from "../../components/admin/TemporaryPasswordBox.jsx";
import Modal from "../../components/Modal.jsx";
import { formatDateTime } from "../../utils/format.js";
import { ACCOUNT_STATUS, ROLE_LABEL } from "../../utils/orders.js";
import "../../styles/admin-accounts.css";
import "../../styles/my-rentals.css";
import "../../styles/rental.css";

const ROLES = ["CUSTOMER", "STAFF", "ADMIN"];

export default function AccountDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();

  const [account, setAccount] = useState(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);

  const [nextRole, setNextRole] = useState("");
  const [modalKind, setModalKind] = useState(null); // "role" | "lock" | "unlock" | "reset"
  const [lockReason, setLockReason] = useState("");
  const [modalError, setModalError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [resetTempPass, setResetTempPass] = useState("");

  useEffect(() => {
    let ignore = false;
    setLoading(true);
    setNotFound(false);
    setError("");
    api
      .get(`/admin/accounts/${id}`)
      .then((res) => {
        if (!ignore) {
          setAccount(res);
          setNextRole(res.role);
        }
      })
      .catch((err) => {
        if (ignore) return;
        if (err.status === 404) setNotFound(true);
        else setError(err.message || "Không tải được thông tin tài khoản");
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [id, retryKey]);

  function openModal(kind) {
    setModalKind(kind);
    setModalError("");
    setLockReason("");
    setResetTempPass("");
  }

  function closeModal() {
    if (submitting) return;
    setModalKind(null);
    setModalError("");
    setResetTempPass("");
  }

  async function confirmChangeRole() {
    setSubmitting(true);
    setModalError("");
    try {
      const updated = await api.patch(`/admin/accounts/${id}/role`, { role: nextRole });
      setAccount(updated);
      setNextRole(updated.role);
      setModalKind(null);
    } catch (err) {
      setModalError(err.message || "Không thể đổi vai trò");
    } finally {
      setSubmitting(false);
    }
  }

  async function confirmLock() {
    const clean = lockReason.trim();
    if (clean.length < 3 || clean.length > 255) {
      setModalError("Vui lòng ghi lý do khóa (3–255 ký tự)");
      return;
    }
    setSubmitting(true);
    setModalError("");
    try {
      const updated = await api.post(`/admin/accounts/${id}/lock`, { reason: clean });
      setAccount(updated);
      setModalKind(null);
    } catch (err) {
      setModalError(err.message || "Không thể khóa tài khoản");
    } finally {
      setSubmitting(false);
    }
  }

  async function confirmUnlock() {
    setSubmitting(true);
    setModalError("");
    try {
      const updated = await api.post(`/admin/accounts/${id}/unlock`, {});
      setAccount(updated);
      setModalKind(null);
    } catch (err) {
      setModalError(err.message || "Không thể mở khóa tài khoản");
    } finally {
      setSubmitting(false);
    }
  }

  async function confirmResetPassword() {
    setSubmitting(true);
    setModalError("");
    try {
      const res = await api.post(`/admin/accounts/${id}/reset-password`, {});
      setResetTempPass(res.temporaryPassword);
      setAccount((a) => ({ ...a, mustChangePassword: true }));
    } catch (err) {
      setModalError(err.message || "Không thể cấp mật khẩu tạm");
    } finally {
      setSubmitting(false);
    }
  }

  if (loading && !account) {
    return (
      <div className="acc-page">
        <Link className="acc-back" to="/admin/accounts">
          ← Tài khoản
        </Link>
        <div className="state" role="status">Đang tải...</div>
      </div>
    );
  }

  if (notFound) {
    return (
      <div className="acc-page">
        <Link className="acc-back" to="/admin/accounts">
          ← Tài khoản
        </Link>
        <div className="state">Không tìm thấy tài khoản</div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="acc-page">
        <Link className="acc-back" to="/admin/accounts">
          ← Tài khoản
        </Link>
        <div className="state" role="alert">
          <p>{error}</p>
          <button type="button" className="btn" onClick={() => setRetryKey((k) => k + 1)}>
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  const st = ACCOUNT_STATUS[account.status];
  const isSelf = user?.id === account.id;

  return (
    <div className="acc-page">
      <Link className="acc-back" to="/admin/accounts">
        ← Tài khoản
      </Link>

      <div className="acc-head">
        <h1>
          {account.fullName}
          {account.mustChangePassword && (
            <span className="acc-temp-tag">Mật khẩu tạm – chưa đổi</span>
          )}
        </h1>
        <span className={`status-badge status-badge--${st?.tone ?? "neutral"}`}>
          {st?.label ?? account.status}
        </span>
      </div>

      <div className="card">
        <div className="card__body acc-detail-grid">
          <div className="acc-field">
            <span>Email</span>
            <b>{account.email}</b>
          </div>
          <div className="acc-field">
            <span>Số điện thoại</span>
            <b>{account.phone || "—"}</b>
          </div>
          <div className="acc-field">
            <span>Địa chỉ</span>
            <b>{account.address || "—"}</b>
          </div>
          <div className="acc-field">
            <span>Vai trò</span>
            <b>{ROLE_LABEL[account.role] ?? account.role}</b>
          </div>
          <div className="acc-field">
            <span>Ngày tạo</span>
            <b>{formatDateTime(account.createdAt)}</b>
          </div>
          <div className="acc-field">
            <span>Cập nhật lần cuối</span>
            <b>{formatDateTime(account.updatedAt)}</b>
          </div>
          {account.role === "CUSTOMER" && (
            <div className="acc-field">
              <span>Số đơn đã đặt</span>
              <b>{account.orderCount}</b>
            </div>
          )}
          {account.status === "LOCKED" && (
            <>
              <div className="acc-field">
                <span>Lý do khóa</span>
                <b>{account.lockedReason || "—"}</b>
              </div>
              <div className="acc-field">
                <span>Thời điểm khóa</span>
                <b>{formatDateTime(account.lockedAt)}</b>
              </div>
            </>
          )}
        </div>
      </div>

      <div className="card">
        <div className="card__body acc-actions">
          {isSelf ? (
            <p className="acc-self-note">Đây là tài khoản của bạn</p>
          ) : (
            <>
              <div className="acc-role-box">
                <select
                  className="inp"
                  aria-label="Vai trò"
                  value={nextRole}
                  onChange={(e) => setNextRole(e.target.value)}
                >
                  {ROLES.map((r) => (
                    <option key={r} value={r}>
                      {ROLE_LABEL[r]}
                    </option>
                  ))}
                </select>
                <button
                  type="button"
                  className="btn"
                  disabled={nextRole === account.role}
                  onClick={() => openModal("role")}
                >
                  Đổi
                </button>
              </div>

              {account.status === "ACTIVE" ? (
                <button type="button" className="btn bad" onClick={() => openModal("lock")}>
                  Khóa tài khoản
                </button>
              ) : (
                <button type="button" className="btn" onClick={() => openModal("unlock")}>
                  Mở khóa
                </button>
              )}

              <button type="button" className="btn" onClick={() => openModal("reset")}>
                Cấp mật khẩu tạm
              </button>
            </>
          )}
        </div>
      </div>

      <Modal
        open={modalKind === "role"}
        title="Đổi vai trò"
        onClose={closeModal}
        footer={
          <>
            <button type="button" className="rental-btn" onClick={closeModal} disabled={submitting}>
              Hủy
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              onClick={confirmChangeRole}
              disabled={submitting}
            >
              {submitting ? "Đang lưu..." : "Xác nhận"}
            </button>
          </>
        }
      >
        <div className="acc-form">
          <p style={{ margin: 0 }}>
            Đổi <b>{account.fullName}</b> sang <b>{ROLE_LABEL[nextRole] ?? nextRole}</b>? Người này
            sẽ bị đăng xuất khỏi mọi thiết bị.
          </p>
          {modalError && <p className="acc-err">{modalError}</p>}
        </div>
      </Modal>

      <Modal
        open={modalKind === "lock"}
        title="Khóa tài khoản"
        onClose={closeModal}
        footer={
          <>
            <button type="button" className="rental-btn" onClick={closeModal} disabled={submitting}>
              Hủy
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--danger"
              onClick={confirmLock}
              disabled={submitting}
            >
              {submitting ? "Đang khóa..." : "Khóa tài khoản"}
            </button>
          </>
        }
      >
        <div className="acc-form">
          <p style={{ margin: 0 }}>Người này sẽ bị đăng xuất ngay.</p>
          <div className="acc-form-field">
            <label htmlFor="lock-reason">Lý do khóa *</label>
            <textarea
              id="lock-reason"
              rows={3}
              value={lockReason}
              onChange={(e) => setLockReason(e.target.value)}
              placeholder="Nhập lý do (3–255 ký tự)"
            />
          </div>
          {modalError && <p className="acc-err">{modalError}</p>}
        </div>
      </Modal>

      <Modal
        open={modalKind === "unlock"}
        title="Mở khóa tài khoản"
        onClose={closeModal}
        footer={
          <>
            <button type="button" className="rental-btn" onClick={closeModal} disabled={submitting}>
              Hủy
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              onClick={confirmUnlock}
              disabled={submitting}
            >
              {submitting ? "Đang mở..." : "Mở khóa"}
            </button>
          </>
        }
      >
        <div className="acc-form">
          <p style={{ margin: 0 }}>
            Mở khóa tài khoản <b>{account.fullName}</b>?
          </p>
          {modalError && <p className="acc-err">{modalError}</p>}
        </div>
      </Modal>

      <Modal
        open={modalKind === "reset"}
        title={resetTempPass ? "Mật khẩu tạm mới" : "Cấp mật khẩu tạm"}
        onClose={closeModal}
        footer={
          resetTempPass ? (
            <button type="button" className="rental-btn rental-btn--primary" onClick={closeModal}>
              Đóng
            </button>
          ) : (
            <>
              <button type="button" className="rental-btn" onClick={closeModal} disabled={submitting}>
                Hủy
              </button>
              <button
                type="button"
                className="rental-btn rental-btn--primary"
                onClick={confirmResetPassword}
                disabled={submitting}
              >
                {submitting ? "Đang cấp..." : "Cấp mật khẩu tạm"}
              </button>
            </>
          )
        }
      >
        {resetTempPass ? (
          <TemporaryPasswordBox password={resetTempPass} />
        ) : (
          <div className="acc-form">
            <p style={{ margin: 0 }}>
              Mật khẩu cũ sẽ không dùng được, người này phải đổi mật khẩu khi đăng nhập
            </p>
            {modalError && <p className="acc-err">{modalError}</p>}
          </div>
        )}
      </Modal>
    </div>
  );
}
