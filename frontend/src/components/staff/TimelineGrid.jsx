import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Link } from "react-router-dom";
import { ITEM_STATUS } from "../../utils/catalog.js";
import { addDays, diffDays, formatDate, formatDateShort } from "../../utils/dates.js";
import { MAINTENANCE_STATUS, MAINTENANCE_TYPE, ORDER_STATUS } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import { sizeColor } from "./CreateTicketModal.jsx";

const WEEKDAYS = ["T2", "T3", "T4", "T5", "T6", "T7", "CN"];
const MONDAY = "2024-01-01";
const weekday = (iso) => ((diffDays(MONDAY, iso) % 7) + 7) % 7;

const ORDER_COLOR = { PENDING_PAYMENT: "pending", CONFIRMED: "confirmed", PICKED_UP: "renting" };

// Màu thanh. Chỉ đơn quá hạn mới tô đỏ sọc; phiếu quá hạn giữ màu giặt/sửa, thêm viền đỏ
function barClass(s) {
  if (s.kind === "ORDER") return `tl-bar--${s.overdue ? "overdue" : ORDER_COLOR[s.orderStatus]}`;
  return `tl-bar--${s.type.toLowerCase()}${s.overdue ? " tl-bar--late" : ""}`;
}

export const LEGEND = [
  ["tl-bar--pending", ORDER_STATUS.PENDING_PAYMENT.label],
  ["tl-bar--confirmed", ORDER_STATUS.CONFIRMED.label],
  ["tl-bar--renting", ORDER_STATUS.PICKED_UP.label],
  ["tl-bar--overdue", "Quá hạn trả"],
  ["tl-bar--cleaning", MAINTENANCE_TYPE.CLEANING.label],
  ["tl-bar--repair", MAINTENANCE_TYPE.REPAIR.label],
  ["tl-bar--repair tl-bar--late", "Phiếu quá hạn"],
];

// Các thanh của một bộ có thể chồng ngày (đơn quá hạn kéo tới hôm nay, phiếu đè lên đơn): xếp mỗi thanh vào làn đầu
// tiên còn trống. segments đã xếp theo ngày bắt đầu (backend); cả hai đầu đều tính nên phải < chứ không phải <=
function stack(segments) {
  const laneEnds = [];
  return segments.map((s) => {
    let lane = laneEnds.findIndex((end) => end < s.start);
    if (lane < 0) lane = laneEnds.length;
    laneEnds[lane] = s.end;
    return { ...s, lane };
  });
}

// start, end đã bị cắt theo khoảng đang xem
const rangeText = (s) =>
  `${s.clippedStart ? "trước " : ""}${formatDate(s.start)} – ${s.clippedEnd ? "sau " : ""}${formatDate(s.end)}`;

function describe(s) {
  if (s.kind === "ORDER") {
    const customer = s.customerName || "Khách tại quầy";
    return {
      to: `/staff/orders/${s.orderId}`,
      label: `${s.orderCode} · ${customer}`,
      title: s.orderCode,
      lines: [customer, rangeText(s), ORDER_STATUS[s.orderStatus]?.label ?? s.orderStatus],
      late: s.overdue && "Quá hạn, khách chưa trả",
    };
  }
  const type = MAINTENANCE_TYPE[s.type]?.label ?? s.type;
  const status = MAINTENANCE_STATUS[s.status]?.label ?? s.status;
  return { label: `${type} · ${status}`, title: `Phiếu ${type.toLowerCase()}`, lines: [rangeText(s), status], late: s.overdue && "Phiếu quá hạn" };
}

// Khung chi tiết nằm ngoài khung cuộn (portal, position: fixed) nên không bị cắt; tự lật lên trên khi hết chỗ phía dưới
function Tip({ tip }) {
  const ref = useRef(null);

  useLayoutEffect(() => {
    const place = () => {
      const box = ref.current;
      const bar = tip.el.getBoundingClientRect();
      const view = tip.el.closest(".tl-scroll").getBoundingClientRect();
      // Rê chuột: theo con trỏ. Bàn phím: mép trái phần thanh không bị cột tên che
      const x = tip.x ?? Math.max(bar.left, tip.el.closest(".tl-row").firstChild.getBoundingClientRect().right);
      const below = bar.bottom + 6;
      const top = below + box.offsetHeight + 8 <= window.innerHeight ? below : bar.top - box.offsetHeight - 6;
      box.style.left = `${Math.max(8, Math.min(x, window.innerWidth - box.offsetWidth - 8))}px`;
      box.style.top = `${Math.max(8, top)}px`;
      box.style.visibility = bar.bottom <= view.top || bar.top >= view.bottom ? "hidden" : "visible";
    };
    place();
    window.addEventListener("scroll", place, true);
    window.addEventListener("resize", place);
    return () => {
      window.removeEventListener("scroll", place, true);
      window.removeEventListener("resize", place);
    };
  }, [tip]);

  const { title, lines, late } = tip.info;
  return createPortal(
    <div className="tl-tip" ref={ref} aria-hidden="true">
      <b>{title}</b>
      {lines.map((line) => <span key={line}>{line}</span>)}
      {late && <strong>{late}</strong>}
      <small>{tip.item.code} · {tip.item.productName}</small>
    </div>,
    document.body,
  );
}

// data: TimelineDto (contract 6.6). Hàng = bộ đồ, cột = ngày; cột tên và hàng ngày dính khi cuộn trong khung
export default function TimelineGrid({ data }) {
  const { from, to, today, items } = data;
  const days = Array.from({ length: diffDays(from, to) + 1 }, (_, i) => addDays(from, i));
  const dayClass = (d) => `tl-day${weekday(d) > 4 ? " tl-day--weekend" : ""}${d === today ? " tl-day--today" : ""}`;
  const [tip, setTip] = useState(null); // { item, info, el, x }: x null khi mở bằng bàn phím
  const scrollRef = useRef(null);

  useEffect(() => setTip(null), [data]);
  useEffect(() => { scrollRef.current.scrollLeft = 0; }, [from]);

  const background = (
    <div className="tl-bg tl-days" aria-hidden="true">
      {days.map((d) => <i key={d} className={dayClass(d)} />)}
    </div>
  );

  return (
    <div className="tl-scroll" ref={scrollRef}>
      <div className="tl-grid" role="table" aria-label="Lịch tồn kho" style={{ "--tl-n": days.length }}>
        <div className="tl-row tl-head" role="row">
          <div className="tl-item" role="columnheader">Bộ đồ</div>
          <div className="tl-cells tl-days">
            {days.map((d) => (
              <div key={d} role="columnheader" className={dayClass(d)} aria-current={d === today ? "date" : undefined}>
                <small>{WEEKDAYS[weekday(d)]}</small>
                <b>{formatDateShort(d)}</b>
              </div>
            ))}
          </div>
        </div>
        {items.map((item) => (
          <div className="tl-row" role="row" key={item.itemId}>
            <div className="tl-item" role="rowheader">
              <b>{item.code}</b>
              <span title={item.productName}>{item.productName}</span>
              <small>{[sizeColor(item), ITEM_STATUS[item.status] ?? item.status].filter(Boolean).join(" · ")}</small>
            </div>
            <div className="tl-cells" role="cell" aria-colspan={days.length}>
              {background}
              <div className="tl-bars tl-days">
                {stack(item.segments).map((s) => {
                  const info = describe(s);
                  const show = (el, x) => setTip({ item, info, el, x });
                  return (
                    <Link
                      key={s.kind + (s.orderId ?? s.ticketId)}
                      to={info.to ?? "/staff/maintenance" + toQuery({ q: item.code })}
                      className={`tl-bar ${barClass(s)}${s.clippedStart ? " tl-bar--cut-l" : ""}${s.clippedEnd ? " tl-bar--cut-r" : ""}`}
                      style={{ gridRow: s.lane + 1, gridColumn: `${diffDays(from, s.start) + 1} / ${diffDays(from, s.end) + 2}` }}
                      aria-label={[info.title, ...info.lines, info.late].filter(Boolean).join(", ")}
                      onMouseEnter={(e) => show(e.currentTarget, e.clientX)}
                      onMouseLeave={() => setTip(null)}
                      onFocus={(e) => e.currentTarget.matches(":focus-visible") && show(e.currentTarget)}
                      onBlur={() => setTip(null)}
                      onKeyDown={(e) => e.key === "Escape" && setTip(null)}
                    >
                      <span>{info.label}</span>
                    </Link>
                  );
                })}
              </div>
            </div>
          </div>
        ))}
      </div>
      {tip && <Tip tip={tip} />}
    </div>
  );
}
