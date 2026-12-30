export const EMPTY_PAYMENT = { method: "CASH", reference: "" };

// Phần thân gửi API; mã giao dịch trống thì gửi null
export const paymentBody = ({ method, reference }) => ({ method, reference: reference.trim() || null });

// Hình thức thu/hoàn tại quầy + mã giao dịch. value: { method, reference }, id: tiền tố id, không trùng trên trang
export default function PaymentFields({ id, label = "Hình thức thanh toán", value, onChange }) {
  return (
    <>
      <div className="rental-modal-field" role="radiogroup" aria-label={label}>
        <span>{label}</span>
        <div className="ops-radios">
          {[["CASH", "Tiền mặt"], ["BANK_TRANSFER", "Chuyển khoản"]].map(([method, text]) => (
            <label key={method}>
              <input
                type="radio"
                name={`${id}-method`}
                checked={value.method === method}
                onChange={() => onChange({ ...value, method })}
              />
              {text}
            </label>
          ))}
        </div>
      </div>
      <div className="rental-modal-field">
        <label htmlFor={`${id}-reference`}>Mã giao dịch (không bắt buộc)</label>
        <input
          id={`${id}-reference`}
          className="ops-input"
          type="text"
          maxLength={100}
          value={value.reference}
          onChange={(e) => onChange({ ...value, reference: e.target.value })}
        />
      </div>
    </>
  );
}
