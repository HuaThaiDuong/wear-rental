import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import { readDate } from "../../utils/dates.js";
import Modal from "../Modal.jsx";
import "../../styles/my-rentals.css";

const CODE_RE = /^[A-Z0-9]{3,20}$/;
const INT_RE = /^-?\d+$/;

function parseIntStrict(raw) {
  const s = String(raw ?? "").trim();
  if (!s || !INT_RE.test(s)) return null;
  const n = Number(s);
  return Number.isSafeInteger(n) ? n : null;
}

function isMoney(n) {
  return n != null && n >= 1000 && n <= 10_000_000 && n % 1000 === 0;
}

export default function VoucherModal({ open, voucher, onClose, onSaved }) {
  const isEdit = Boolean(voucher);

  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [type, setType] = useState("PERCENT");
  const [value, setValue] = useState("");
  const [maxDiscount, setMaxDiscount] = useState("");
  const [minRentalFee, setMinRentalFee] = useState("0");
  const [usageLimit, setUsageLimit] = useState("");
  const [perUserLimit, setPerUserLimit] = useState("1");
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");
  const [isPublic, setIsPublic] = useState(true);
  const [active, setActive] = useState(true);

  const [errors, setErrors] = useState({});
  const [apiError, setApiError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!open) return;
    if (voucher) {
      setCode(voucher.code ?? "");
      setName(voucher.name ?? "");
      setType(voucher.type ?? "PERCENT");
      setValue(voucher.value != null ? String(voucher.value) : "");
      setMaxDiscount(
        voucher.type === "PERCENT" && voucher.maxDiscount != null
          ? String(voucher.maxDiscount)
          : "",
      );
      setMinRentalFee(
        voucher.minRentalFee != null ? String(voucher.minRentalFee) : "0",
      );
      setUsageLimit(
        voucher.usageLimit != null ? String(voucher.usageLimit) : "",
      );
      setPerUserLimit(
        voucher.perUserLimit != null ? String(voucher.perUserLimit) : "1",
      );
      setStartDate(voucher.startDate ?? "");
      setEndDate(voucher.endDate ?? "");
      setIsPublic(Boolean(voucher.isPublic));
      setActive(Boolean(voucher.active));
    } else {
      setCode("");
      setName("");
      setType("PERCENT");
      setValue("");
      setMaxDiscount("");
      setMinRentalFee("0");
      setUsageLimit("");
      setPerUserLimit("1");
      setStartDate("");
      setEndDate("");
      setIsPublic(true);
      setActive(true);
    }
    setErrors({});
    setApiError("");
  }, [open, voucher]);

  function validate() {
    const next = {};
    const cleanCode = code.trim().toUpperCase();
    const cleanName = name.trim();

    if (!isEdit && !CODE_RE.test(cleanCode)) {
      next.code = "Mã gồm 3–20 chữ cái không dấu và số";
    }
    if (cleanName.length < 3 || cleanName.length > 100) {
      next.name = "Tên mã từ 3 đến 100 ký tự";
    }
    if (type !== "PERCENT" && type !== "FIXED") {
      next.type = "Loại mã không hợp lệ";
    }

    const parsedValue = parseIntStrict(value);
    if (parsedValue == null) {
      next.value = "Vui lòng nhập mức giảm";
    } else if (type === "PERCENT") {
      if (parsedValue < 1 || parsedValue > 100) {
        next.value = "Phần trăm từ 1 đến 100";
      }
    } else if (!isMoney(parsedValue)) {
      next.value = "Số tiền giảm từ 1.000đ đến 10.000.000đ, làm tròn nghìn";
    }

    const rawMax = maxDiscount.trim();
    const parsedMax = rawMax === "" ? null : parseIntStrict(rawMax);
    if (type === "PERCENT") {
      if (rawMax !== "" && !isMoney(parsedMax)) {
        next.maxDiscount = "Giảm tối đa không hợp lệ";
      }
    }

    const parsedMinFee = parseIntStrict(minRentalFee);
    if (parsedMinFee == null || parsedMinFee < 0 || parsedMinFee > 100_000_000) {
      next.minRentalFee = "Tiền thuê tối thiểu không hợp lệ";
    }

    const rawUsage = usageLimit.trim();
    const parsedUsage = rawUsage === "" ? null : parseIntStrict(rawUsage);
    if (rawUsage !== "") {
      if (parsedUsage == null || parsedUsage < 1 || parsedUsage > 100_000) {
        next.usageLimit = "Giới hạn lượt dùng từ 1 đến 100.000";
      } else if (isEdit && parsedUsage < (voucher.usedCount ?? 0)) {
        next.usageLimit = `Mã đã dùng ${voucher.usedCount} lượt, giới hạn không được nhỏ hơn`;
      }
    }

    const parsedPerUser = parseIntStrict(perUserLimit);
    if (parsedPerUser == null || parsedPerUser < 1 || parsedPerUser > 100) {
      next.perUserLimit = "Số lượt mỗi khách từ 1 đến 100";
    }

    const validStart = readDate(startDate);
    const validEnd = readDate(endDate);
    if (!validStart || !validEnd || validStart > validEnd) {
      next.dates = "Khoảng ngày không hợp lệ";
    }

    return {
      next,
      payload: {
        ...(isEdit ? {} : { code: cleanCode }),
        name: cleanName,
        type,
        value: parsedValue,
        maxDiscount: type === "PERCENT" ? parsedMax : null,
        minRentalFee: parsedMinFee,
        usageLimit: parsedUsage,
        perUserLimit: parsedPerUser,
        startDate: validStart,
        endDate: validEnd,
        isPublic,
        active,
      },
    };
  }

  async function handleSubmit(e) {
    e.preventDefault();
    if (submitting) return;
    const { next, payload } = validate();
    setErrors(next);
    setApiError("");
    if (Object.keys(next).length > 0) return;

    setSubmitting(true);
    try {
      const saved = isEdit
        ? await api.put(`/admin/vouchers/${voucher.id}`, payload)
        : await api.post("/admin/vouchers", payload);
      onSaved(saved, isEdit);
    } catch (err) {
      setApiError(err?.message || "Không lưu được mã giảm giá");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={open}
      title={isEdit ? `Sửa mã ${voucher.code}` : "Tạo mã giảm giá"}
      onClose={() => {
        if (!submitting) onClose();
      }}
      footer={
        <>
          <button
            type="button"
            className="rental-btn"
            disabled={submitting}
            onClick={() => {
              if (!submitting) onClose();
            }}
          >
            Hủy
          </button>
          <button
            type="submit"
            form="voucher-modal-form"
            className="rental-btn rental-btn--primary"
            disabled={submitting}
          >
            {submitting ? "Đang lưu..." : isEdit ? "Lưu thay đổi" : "Tạo mã"}
          </button>
        </>
      }
    >
      {apiError && (
        <div className="vc-modal-alert" role="alert">
          {apiError}
        </div>
      )}

      <form
        id="voucher-modal-form"
        className="vc-form-grid"
        noValidate
        onSubmit={handleSubmit}
      >
        <label className="vc-field">
          Mã giảm giá
          <input
            type="text"
            className="inp"
            value={code}
            disabled={isEdit || submitting}
            placeholder="VD: CHAOBAN"
            onChange={(e) => setCode(e.target.value)}
          />
          {errors.code && <span className="vc-field-err">{errors.code}</span>}
        </label>

        <label className="vc-field">
          Tên mã
          <input
            type="text"
            className="inp"
            value={name}
            disabled={submitting}
            placeholder="VD: Giảm 10% cho đơn đầu"
            onChange={(e) => setName(e.target.value)}
          />
          {errors.name && <span className="vc-field-err">{errors.name}</span>}
        </label>

        <label className="vc-field">
          Loại giảm giá
          <select
            className="inp"
            value={type}
            disabled={submitting}
            onChange={(e) => {
              const nextType = e.target.value;
              setType(nextType);
              if (nextType === "FIXED") {
                setMaxDiscount("");
                setErrors((prev) => ({ ...prev, maxDiscount: "" }));
              }
            }}
          >
            <option value="PERCENT">Phần trăm (%)</option>
            <option value="FIXED">Số tiền cố định (đ)</option>
          </select>
          {errors.type && <span className="vc-field-err">{errors.type}</span>}
        </label>

        <label className="vc-field">
          {type === "PERCENT" ? "Mức giảm (%)" : "Số tiền giảm (đ)"}
          <input
            type="number"
            className="inp"
            value={value}
            disabled={submitting}
            placeholder={type === "PERCENT" ? "1–100" : "VD: 50000"}
            onChange={(e) => setValue(e.target.value)}
          />
          {errors.value && <span className="vc-field-err">{errors.value}</span>}
        </label>

        {type === "PERCENT" && (
          <label className="vc-field">
            Giảm tối đa (đ, trống = không giới hạn)
            <input
              type="number"
              className="inp"
              value={maxDiscount}
              disabled={submitting}
              placeholder="VD: 100000"
              onChange={(e) => setMaxDiscount(e.target.value)}
            />
            {errors.maxDiscount && (
              <span className="vc-field-err">{errors.maxDiscount}</span>
            )}
          </label>
        )}

        <label className="vc-field">
          Tiền thuê tối thiểu (đ)
          <input
            type="number"
            className="inp"
            value={minRentalFee}
            disabled={submitting}
            onChange={(e) => setMinRentalFee(e.target.value)}
          />
          {errors.minRentalFee && (
            <span className="vc-field-err">{errors.minRentalFee}</span>
          )}
        </label>

        <label className="vc-field">
          Giới hạn tổng lượt (trống = không giới hạn)
          <input
            type="number"
            className="inp"
            value={usageLimit}
            disabled={submitting}
            placeholder="VD: 200"
            onChange={(e) => setUsageLimit(e.target.value)}
          />
          {errors.usageLimit && (
            <span className="vc-field-err">{errors.usageLimit}</span>
          )}
        </label>

        <label className="vc-field">
          Lượt mỗi khách
          <input
            type="number"
            className="inp"
            value={perUserLimit}
            disabled={submitting}
            onChange={(e) => setPerUserLimit(e.target.value)}
          />
          {errors.perUserLimit && (
            <span className="vc-field-err">{errors.perUserLimit}</span>
          )}
        </label>

        <label className="vc-field">
          Từ ngày
          <input
            type="date"
            className="inp"
            value={startDate}
            disabled={submitting}
            onChange={(e) => setStartDate(e.target.value)}
          />
        </label>

        <label className="vc-field">
          Đến ngày
          <input
            type="date"
            className="inp"
            value={endDate}
            disabled={submitting}
            onChange={(e) => setEndDate(e.target.value)}
          />
          {errors.dates && (
            <span className="vc-field-err">{errors.dates}</span>
          )}
        </label>

        <div className="vc-check-row">
          <label className="vc-check">
            <input
              type="checkbox"
              checked={isPublic}
              disabled={submitting}
              onChange={(e) => setIsPublic(e.target.checked)}
            />
            <span>Công khai (gợi ý ở trang đặt thuê)</span>
          </label>
          <label className="vc-check">
            <input
              type="checkbox"
              checked={active}
              disabled={submitting}
              onChange={(e) => setActive(e.target.checked)}
            />
            <span>Đang bật</span>
          </label>
        </div>
      </form>
    </Modal>
  );
}
