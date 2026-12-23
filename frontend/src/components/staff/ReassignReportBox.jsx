import { useEffect, useRef } from "react";
import { Link } from "react-router-dom";
import { formatDate } from "../../utils/dates.js";

// Mở tab mới: rời trang là mất báo cáo, mà nhân viên còn phải xem từng đơn trong danh sách
const OrderLink = ({ row }) => <Link to={`/staff/orders/${row.orderId}`} target="_blank">{row.orderCode}</Link>;

// Kết quả tự đổi bộ cho các đơn sắp tới (ReassignReport, contract 4.6). Chỉ đóng khi nhân viên bấm:
// các đơn "Không đổi được" phải gọi khách, mất khối này là phải tìm lại từng đơn
export default function ReassignReportBox({ title, report, onClose }) {
  const boxRef = useRef(null);
  const { moved, failed } = report;

  // Thao tác có thể ở cuối bảng, khối này nằm trên đầu trang
  useEffect(() => {
    boxRef.current.focus({ preventScroll: true });
    boxRef.current.scrollIntoView({ block: "nearest" });
  }, []);

  return (
    <section className="mt-report" aria-label={title} tabIndex={-1} ref={boxRef}>
      <div className="mt-report__head">
        <h2>{title}</h2>
        <button type="button" className="btn sm" onClick={onClose}>Đóng báo cáo</button>
      </div>
      {moved.length === 0 && failed.length === 0 && <p>Không có đơn nào bị ảnh hưởng</p>}
      {moved.length > 0 && (
        <div className="mt-report__group">
          <h3>Đã đổi ({moved.length})</h3>
          <ul>
            {moved.map((row) => (
              <li key={row.orderId}>
                <OrderLink row={row} />, nhận {formatDate(row.startDate)}: {row.fromItemCode} → <b>{row.toItemCode}</b>
              </li>
            ))}
          </ul>
        </div>
      )}
      {failed.length > 0 && (
        <div className="mt-report__group mt-report__group--failed">
          <h3>Không đổi được ({failed.length})</h3>
          <p>Gọi khách để đổi ngày hoặc hủy đơn.</p>
          <ul>
            {failed.map((row) => (
              <li key={row.orderId}>
                <OrderLink row={row} />, nhận {formatDate(row.startDate)}, đang giữ {row.itemCode}: {row.reason}
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}
