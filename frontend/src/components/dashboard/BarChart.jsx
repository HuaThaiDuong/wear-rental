import { useState } from "react";
import { formatDate, formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";

export default function BarChart({ data = [] }) {
  const [hoveredIdx, setHoveredIdx] = useState(null);

  const hasActivity = data.some((d) => (d.in || 0) > 0 || (d.out || 0) > 0);
  if (!data.length || !hasActivity) {
    return <div className="state">Không có giao dịch trong khoảng này</div>;
  }

  const maxVal = Math.max(1, ...data.flatMap((d) => [d.in || 0, d.out || 0]));
  const activeItem = hoveredIdx !== null ? data[hoveredIdx] : null;

  // <= 31 ngày hiện mọi ngày; > 31 ngày chỉ hiện ~8 nhãn cách đều
  const step = data.length <= 31 ? 1 : Math.ceil(data.length / 8);

  return (
    <div>
      <div className="dh-chart-legend">
        <div className="dh-legend-dots">
          <span>
            <i className="dh-dot dh-dot--in" />
            Thu vào
          </span>
          <span>
            <i className="dh-dot dh-dot--out" />
            Chi / hoàn ra
          </span>
        </div>
        <span className="dh-chart-tip">
          {activeItem
            ? `${formatDate(activeItem.date)}: Thu ${formatVND(activeItem.in || 0)} · Chi ${formatVND(activeItem.out || 0)}`
            : "Rê chuột vào cột để xem chi tiết ngày"}
        </span>
      </div>

      <div className="dh-chart-scroll">
        <div style={{ minWidth: data.length > 31 ? Math.max(540, data.length * 11) : data.length * 30 }}>
          <div className="dh-bars" role="img" aria-label="Biểu đồ dòng tiền thu chi theo ngày">
            {data.map((d, idx) => {
              const inH = d.in > 0 ? Math.max(3, Math.round((d.in / maxVal) * 100)) : 0;
              const outH = d.out > 0 ? Math.max(3, Math.round((d.out / maxVal) * 100)) : 0;
              const tip = `${formatDate(d.date)}\nThu: ${formatVND(d.in || 0)}\nChi: ${formatVND(d.out || 0)}`;
              return (
                <div
                  key={d.date}
                  className="dh-bar-group"
                  title={tip}
                  onMouseEnter={() => setHoveredIdx(idx)}
                  onMouseLeave={() => setHoveredIdx(null)}
                >
                  <div className="dh-bar dh-bar--in" style={{ height: `${inH}%` }} />
                  <div className="dh-bar dh-bar--out" style={{ height: `${outH}%` }} />
                </div>
              );
            })}
          </div>
          <div className="dh-xlabels">
            {data.map((d, idx) => {
              const show = idx % step === 0 || idx === data.length - 1;
              return (
                <span key={d.date} className="dh-xlabel">
                  {show ? formatDateShort(d.date) : ""}
                </span>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}
