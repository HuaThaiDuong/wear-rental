export default function StatusBreakdown({ title, data = {}, labels = {} }) {
  const entries = Object.entries(data);
  const total = entries.reduce((sum, [, count]) => sum + (Number(count) || 0), 0);

  return (
    <section className="card dh-card">
      <div className="cardh">
        <h2>{title}</h2>
      </div>
      <div className="card__body">
        {total === 0 ? (
          <div className="state">Chưa có đơn nào</div>
        ) : (
          <div className="dh-break-list">
            {entries.map(([key, count]) => {
              const n = Number(count) || 0;
              const pct = Math.round((n / total) * 100);
              const label = labels[key]?.label ?? key;
              return (
                <div key={key} className="dh-break-row">
                  <div className="dh-break-top">
                    <span>{label}</span>
                    <b className="num">
                      {n} ({pct}%)
                    </b>
                  </div>
                  <div className="dh-break-track">
                    <div className="dh-break-fill" style={{ width: `${pct}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </section>
  );
}
